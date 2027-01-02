package com.orbitfoundry.sim

/** Different ways to play. Every one of them has to get through the game. */
enum class PlayStyle {
    /** Follows the goal and does what the hints say. */
    GUIDED,

    /** Builds everything it can and only looks at power and heat when output has halved. */
    CARELESS,

    /** Never raises a building past level 6, spreads out instead. */
    WIDE
}

/** Plays every world like a person who checks in for [sessionsPerDay] sittings, [minutesPerDay] a day in all. */
class CasualPlayer(
    private val style: PlayStyle,
    private val sessionsPerDay: Int = 2,
    seed: Long = 42L,
    private val minutesPerDay: Int = PLAY_MINUTES_PER_DAY
) {
    var state: GameState = SimulationEngine.createInitialState(seed = seed)
        private set

    /** Minutes of actual play, not counting time away, at which each thing first happened. */
    val playMinuteOf = linkedMapOf<String, Int>()
    val dayOf = linkedMapOf<String, Double>()

    /** Minutes with a record level, one more building than ever, one more building past a milestone or a bigger silo. */
    val growthMinutes = mutableListOf<Int>()

    /** Minutes in which anything at all was built, raised or delivered. */
    val stepMinutes = mutableListOf<Int>()

    private var best = listOf(0, 0, 0, 0, 0)
    private var steps = 0
    private var clockSec = 0.0
    private var minutesPlayed = 0

    fun play(days: Int) {
        val sitting = minutesPerDay / sessionsPerDay
        val awaySec = DAY_SEC / sessionsPerDay - sitting * MINUTE_SEC
        repeat(days * sessionsPerDay) {
            repeat(sitting) {
                act()
                state = SimulationEngine.step(state, MINUTE_SEC).state
                clockSec += MINUTE_SEC
                minutesPlayed += 1
                record()
            }
            state = OfflineCatchUpEngine.simulateOffline(state, awaySec.toLong()).state
            clockSec += awaySec
        }
    }

    private fun record() {
        val earth = state.body(BodyId.EARTH)
        val top = earth.pads.maxOf { it.level }
        val built = earth.builtPads()
        val milestones = built.sumOf { pad -> Catalog.milestoneLevels.count { pad.level >= it } }
        val delivered = state.journey.projects.values.sumOf { it.delivered }
        val now = listOf(top, built.size, milestones, delivered, earth.silo.level)
        if (now.indices.any { now[it] > best[it] }) growthMinutes.add(minutesPlayed)
        best = now.indices.map { maxOf(now[it], best[it]) }
        val stepsNow = built.sumOf { it.level } + delivered + earth.silo.level
        if (stepsNow > steps) stepMinutes.add(minutesPlayed)
        steps = stepsNow
        val settled = BodyId.entries.filter { it != BodyId.EARTH && state.body(it).unlocked }.map { state.body(it) }
        val events =
            settled.flatMap { world ->
                world.openDistricts.map { it.name } + world.builtPads().map { "${world.id}_${it.activeType}" }
            } + earth.openDistricts.map { it.name } +
                earth.builtPads().mapNotNull { it.activeType?.name } +
                Catalog.milestoneLevels.filter { top >= it }.map { "LEVEL_$it" } +
                ProjectId.entries.filter { state.journey.isKnown(it) }.map { "IDEA_$it" } +
                ProjectId.entries.filter { state.journey.isDone(it) }.map { "DONE_$it" }
        for (event in events) {
            playMinuteOf.getOrPut(event) { minutesPlayed }
            dayOf.getOrPut(event) { clockSec / DAY_SEC }
        }
    }

    private fun send(event: SimInputEvent): Boolean {
        val result = TestStates.send(state, event)
        state = result.state
        return TestStates.rejection(result) == null
    }

    private fun act() {
        if (state.supply.flight != null) send(SimInputEvent.CatchSupplyShuttle)
        for (id in ProjectId.entries) {
            if (Projects.isReadyToLaunch(state, id)) send(SimInputEvent.LaunchProject(id))
            if (Projects.nextDelivery(state, id) != null) send(SimInputEvent.DeliverToProject(id))
        }
        for (world in BodyId.entries.filter { state.body(it).unlocked }) {
            Districts.nextToOpen(state.body(world))?.let { send(SimInputEvent.OpenDistrict(it.id)) }
            choose(world)
            manageShipping(world)
            var left = ACTIONS_PER_MINUTE
            while (left > 0 && actOnce(world)) left -= 1
        }
    }

    /** Configures Launch Pads on [world] to send project goods, Launch Pad fuel, and colony supplies. */
    private fun manageShipping(world: BodyId) {
        val body = state.body(world)
        val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }
        val others = state.bodies.values.filter { it.unlocked && it.id != world }
        if (pads.isEmpty() || others.isEmpty()) return
        val ownSaved = openProjectNeeds(world)
        val claimed = mutableSetOf<Pair<BodyId, ResourceType>>()
        for (pad in pads) {
            val cap = Shipping.cargoOf(body, pad)
            if (cap >= Shipping.SMALLEST_LOAD) {
                assignPadShipment(body, pad, others, ownSaved, cap, claimed)
            }
        }
    }

    private fun assignPadShipment(
        body: BodyState,
        pad: Pad,
        others: List<BodyState>,
        ownSaved: Map<ResourceType, Double>,
        cap: Double,
        claimed: MutableSet<Pair<BodyId, ResourceType>>
    ) {
        if (MissionPlanner.activeShuttleFor(state, body.id, pad.index) != null) return
        val existing = Shipping.shipmentAt(state, body.id, pad.index)
        val desired = pickShipment(body, others, ownSaved, cap, claimed)
        if (desired == null) {
            if (existing != null) send(SimInputEvent.ClearShipment(body.id, pad.index))
            return
        }
        val (target, resource, amount) = desired
        claimed += target to resource
        val sameRoute = existing?.target == target && existing.manifest.keys == setOf(resource)
        if (sameRoute && (existing.targetTotal >= amount || existing.loadedTotal > 0.0)) return
        send(SimInputEvent.ConfigureShipment(body.id, pad.index, target, mapOf(resource to amount)))
    }

    private fun openProjectNeeds(world: BodyId): Map<ResourceType, Double> {
        val total = mutableMapOf<ResourceType, Double>()
        for (id in ProjectId.entries) {
            val next = if (Projects.def(id).district.bodyId == world) Projects.nextDelivery(state, id) else null
            for ((res, amount) in next.orEmpty()) {
                total[res] = maxOf(total[res] ?: 0.0, amount)
            }
        }
        return total
    }

    private fun pickShipment(
        source: BodyState,
        others: List<BodyState>,
        ownSaved: Map<ResourceType, Double>,
        cap: Double,
        claimed: Set<Pair<BodyId, ResourceType>>
    ): Triple<BodyId, ResourceType, Double>? {
        val spareOf = spareCalculator(source, ownSaved)
        return projectShipment(source, others, spareOf, cap, claimed)
            ?: fuelShipment(source, others, spareOf, cap, claimed)
            ?: colonyShipment(source, others, spareOf, cap, claimed)
    }

    private fun spareCalculator(
        source: BodyState,
        ownSaved: Map<ResourceType, Double>
    ): (ResourceType) -> Double {
        val waitingOnOtherWorld =
            ownSaved.keys.any { needed ->
                source.id !in Catalog.worldsOf(needed) && source.stock(needed) < (ownSaved[needed] ?: 0.0)
            }
        return { res ->
            val kept = if (waitingOnOtherWorld) 0.0 else ownSaved[res] ?: 0.0
            (source.stock(res) - kept).coerceAtLeast(0.0)
        }
    }

    private fun comingAmount(
        targetId: BodyId,
        res: ResourceType
    ): Double = state.shuttles.filter { it.target == targetId }.sumOf { it.effectiveCargo[res] ?: 0.0 }

    private fun projectShipment(
        source: BodyState,
        others: List<BodyState>,
        spareOf: (ResourceType) -> Double,
        cap: Double,
        claimed: Set<Pair<BodyId, ResourceType>>
    ): Triple<BodyId, ResourceType, Double>? =
        others
            .flatMap { target ->
                openProjectNeeds(target.id).entries.mapNotNull { (res, need) ->
                    val isHomeOnly = Catalog.worldsOf(res) == setOf(source.id)
                    val isSupplier = isHomeOnly || (source.id == BodyId.EARTH && target.id != BodyId.EARTH)
                    val have = target.stock(res) + comingAmount(target.id, res)
                    val missing = need - have
                    val valid =
                        (target.id to res) !in claimed &&
                            isSupplier &&
                            missing >= Shipping.SMALLEST_LOAD &&
                            spareOf(res) >= Shipping.SMALLEST_LOAD
                    if (valid) {
                        val amount = minOf(cap, missing).coerceAtLeast(Shipping.SMALLEST_LOAD)
                        (have / need.coerceAtLeast(1.0)) to Triple(target.id, res, amount)
                    } else {
                        null
                    }
                }
            }.minByOrNull { it.first }?.second

    private fun fuelShipment(
        source: BodyState,
        others: List<BodyState>,
        spareOf: (ResourceType) -> Double,
        cap: Double,
        claimed: Set<Pair<BodyId, ResourceType>>
    ): Triple<BodyId, ResourceType, Double>? {
        if (source.id != BodyId.EARTH || spareOf(ResourceType.FUEL) <= Shipping.SMALLEST_LOAD) return null
        val fuelTarget =
            others
                .filter { it.pads.any { p -> p.activeType == ModuleType.LAUNCH_PAD } }
                .filter { (it.id to ResourceType.FUEL) !in claimed }
                .minByOrNull { it.stock(ResourceType.FUEL) + comingAmount(it.id, ResourceType.FUEL) }
                ?: return null
        val space = CommonSilo.spaceFor(fuelTarget.silo, ResourceType.FUEL)
        val have = fuelTarget.stock(ResourceType.FUEL) + comingAmount(fuelTarget.id, ResourceType.FUEL)
        val missing = (space - have).coerceAtLeast(0.0)
        return if (have < space * HALF_SHARE && missing >= Shipping.SMALLEST_LOAD) {
            Triple(fuelTarget.id, ResourceType.FUEL, minOf(cap, missing))
        } else {
            null
        }
    }

    private fun colonyShipment(
        source: BodyState,
        others: List<BodyState>,
        spareOf: (ResourceType) -> Double,
        cap: Double,
        claimed: Set<Pair<BodyId, ResourceType>>
    ): Triple<BodyId, ResourceType, Double>? =
        others
            .flatMap { target ->
                val needs = StoragePlanner.needs(target, state)
                val firstLevels = firstLevelPrices(target)
                (needs.keys + firstLevels.keys).mapNotNull { res ->
                    val isHomeOnly = Catalog.worldsOf(res) == setOf(source.id)
                    val isEarthHelping =
                        source.id == BodyId.EARTH && target.id != BodyId.EARTH && res != ResourceType.ORE
                    val need = maxOf(needs[res] ?: 0.0, firstLevels[res] ?: 0.0)
                    val space = CommonSilo.spaceFor(target.silo, res)
                    val goal = minOf(need * 2.0, space)
                    val have = target.stock(res) + comingAmount(target.id, res)
                    val missing = goal - have
                    val valid =
                        (target.id to res) !in claimed &&
                            (isHomeOnly || isEarthHelping) &&
                            need > 0.0 &&
                            missing >= Shipping.SMALLEST_LOAD &&
                            spareOf(res) >= Shipping.SMALLEST_LOAD
                    if (valid) {
                        (have / goal.coerceAtLeast(1.0)) to Triple(target.id, res, minOf(cap, missing))
                    } else {
                        null
                    }
                }
            }.minByOrNull { it.first }?.second

    private fun firstLevelPrices(body: BodyState): Map<ResourceType, Double> {
        if (body.freePads().isEmpty()) return emptyMap()
        val prices = Catalog.availableModules(body.id, state).map { Catalog.moduleCostForLevel(it, 1) }
        return ResourceType.entries.associateWith { res -> prices.maxOfOrNull { it[res] ?: 0.0 } ?: 0.0 }
    }

    /** A guided player weighs heat against power, a careless one takes the first card, and a wide one never picks. */
    private fun choose(world: BodyId) {
        if (style == PlayStyle.WIDE) return
        val body = state.body(world)
        val pad = body.builtPads().firstOrNull { Evolutions.openChoice(state, it) != null } ?: return
        val tier = checkNotNull(Evolutions.openChoice(state, pad))
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val heat = Districts.districtOf(world, pad.index)?.let { budget.districts[it]?.thermalRatio } ?: 1.0
        val second = style == PlayStyle.GUIDED && heat < budget.powerRatio
        val option = if (second) EvolutionOption.SECOND else EvolutionOption.FIRST
        send(SimInputEvent.ChooseEvolution(world, pad.index, tier, option))
    }

    private fun actOnce(world: BodyId): Boolean {
        val body = state.body(world)
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val worst = body.openDistricts.minOf { budget.throttleFor(it) }
        val advice = BottleneckAdvisor.advise(body, state)
        // Splitting the space anew costs nothing, so even a careless player taps that away.
        val patience = patience(body)
        val listens = patience >= 1.0 || worst < patience || advice?.action is SiloInputEvent.AssignSpace
        val fix = advice?.takeIf { listens && it.affordable }?.action
        if (fix != null) return send(fix)
        nextBuilding(body)?.let { return send(it) }
        val limit = if (style == PlayStyle.WIDE) WIDE_LEVEL_LIMIT else Catalog.MAX_LEVEL
        val target =
            body.builtPads().filter { it.level < limit && isWorthRaising(body, it) }
                .minByOrNull { it.level }
        if (target != null) return send(SimInputEvent.UpgradeModule(world, target.index))
        val silo = SiloInputEvent.Upgrade(world)
        // There is only one silo, so even those who would rather build a second of everything have to raise it.
        return body.silo.level < Catalog.MAX_LEVEL && isSpare(body, silo) && isAffordable(body, silo) && send(silo)
    }

    /** Below this speed the player does what the advice says. */
    private fun patience(body: BodyState): Double =
        when (style) {
            PlayStyle.GUIDED -> 1.0
            PlayStyle.CARELESS -> CARELESS_LIMIT
            PlayStyle.WIDE -> if (hasWholeChain(body)) 1.0 else WIDE_LIMIT
        }

    private fun hasWholeChain(body: BodyState): Boolean {
        val built = body.builtPads().groupingBy { it.activeType }.eachCount()
        val wanted = (if (body.id == BodyId.EARTH) wishlist else wishlistOf(body.id)).groupingBy { it }.eachCount()
        return wanted.all { (type, count) -> (built[type] ?: 0) >= count }
    }

    /** The next building the chain is missing, on a pad that suits it. */
    private fun nextBuilding(body: BodyState): SimInputEvent? {
        val built = body.builtPads().groupingBy { it.activeType }.eachCount()
        val seen = mutableMapOf<ModuleType, Int>()
        val type =
            wishlistOf(body.id).firstOrNull { wanted ->
                val nth = (seen[wanted] ?: 0) + 1
                seen[wanted] = nth
                (built[wanted] ?: 0) < nth
            } ?: return null
        // The rest of the list can wait for a free pad, but a world without a Launch Pad gets no help.
        if (body.freePads().isEmpty() && type != ModuleType.LAUNCH_PAD) return null
        val index = GoalTracker.placeFor(body, type) ?: return null
        val build =
            if (body.pads[index].activeType == null) {
                SimInputEvent.BuildModule(body.id, index, type)
            } else {
                SimInputEvent.SwapModule(body.id, index, type)
            }
        return build.takeIf { ActionProcessor.canAfford(body.stockpiles, ActionProcessor.costOf(state, it)) }
    }

    private fun isWorthRaising(
        body: BodyState,
        pad: Pad
    ): Boolean {
        val upgrade = SimInputEvent.UpgradeModule(body.id, pad.index)
        return isSpare(body, upgrade) && isAffordable(body, upgrade)
    }

    private fun isAffordable(
        body: BodyState,
        upgrade: SimInputEvent
    ): Boolean = ActionProcessor.canAfford(body.stockpiles, ActionProcessor.costOf(state, upgrade))

    /** Saves for the next district instead of spending its price on upgrades. */
    private fun isSpare(
        body: BodyState,
        upgrade: SimInputEvent
    ): Boolean {
        val current = Projects.current(state, body.id)
        val project = current?.let { Projects.nextDelivery(state, it) }
        val goal = Districts.nextToOpen(body)?.openCost ?: project.orEmpty()
        val cost = ActionProcessor.costOf(state, upgrade)
        val isFar = state.body(BodyId.MOON).unlocked
        return cost.none { (resource, amount) ->
            // By the time they fly to other planets, people know what takes long and save for it.
            val isShort = isFar && body.stock(resource) < (goal[resource] ?: 0.0) + amount
            amount > (goal[resource] ?: Double.MAX_VALUE) * if (isShort) TIGHT_SHARE else SAVING_SHARE
        }
    }

    private fun wishlistOf(world: BodyId): List<ModuleType> =
        when (world) {
            BodyId.EARTH ->
                if (TechId.ROCKETRY in state.knowledge) listOf(ModuleType.LAUNCH_PAD) + wishlist else wishlist
            BodyId.MOON -> moonWishlist
            BodyId.MARS -> marsWishlist
            BodyId.BELT -> beltWishlist
            BodyId.EUROPA -> europaWishlist
        }

    companion object {
        private const val PLAY_MINUTES_PER_DAY = 120
        private const val MINUTE_SEC = 60.0
        private const val DAY_SEC = 86_400.0
        private const val ACTIONS_PER_MINUTE = 3
        private const val SAVING_SHARE = 0.25
        private const val HALF_SHARE = 0.5
        private const val TIGHT_SHARE = 0.1
        private const val CARELESS_LIMIT = 0.5

        /** Finishing the chain is worth a small slowdown. */
        private const val WIDE_LIMIT = 0.75
        private const val WIDE_LEVEL_LIMIT = 6

        private val marsWishlist =
            listOf(
                ModuleType.ORE_EXTRACTOR,
                ModuleType.SILICA_SIFTER,
                ModuleType.ALLOY_SMELTER,
                ModuleType.LAUNCH_PAD,
                ModuleType.COMPONENT_FAB,
                ModuleType.FUEL_REFINERY
            )

        private val beltWishlist =
            listOf(
                ModuleType.ORE_EXTRACTOR,
                ModuleType.TITANIUM_MINER,
                ModuleType.ALLOY_SMELTER,
                ModuleType.LAUNCH_PAD,
                ModuleType.COMPONENT_FAB
            )

        private val europaWishlist =
            listOf(
                ModuleType.ORE_EXTRACTOR,
                ModuleType.ICE_DRILL,
                ModuleType.ALLOY_SMELTER,
                ModuleType.LAUNCH_PAD,
                ModuleType.COMPONENT_FAB
            )

        private val moonWishlist =
            listOf(
                ModuleType.ORE_EXTRACTOR,
                ModuleType.HELIUM3_HARVESTER,
                ModuleType.ALLOY_SMELTER,
                ModuleType.LAUNCH_PAD
            )

        private val wishlist =
            listOf(
                ModuleType.ORE_EXTRACTOR,
                ModuleType.ALLOY_SMELTER,
                ModuleType.COMPONENT_FAB,
                ModuleType.HULL_SHIPYARD,
                ModuleType.ORE_EXTRACTOR,
                ModuleType.FUEL_REFINERY,
                ModuleType.ALLOY_SMELTER,
                ModuleType.COMPONENT_FAB
            )
    }
}
