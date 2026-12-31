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

/** Plays Earth like a person who checks in for [sessionsPerDay] sittings, two hours a day in all. */
class CasualPlayer(
    private val style: PlayStyle,
    private val sessionsPerDay: Int = 2,
    seed: Long = 42L
) {
    var state: GameState = SimulationEngine.createInitialState(seed = seed)
        private set

    /** Minutes of actual play, not counting time away, at which each thing first happened. */
    val playMinuteOf = linkedMapOf<String, Int>()
    val dayOf = linkedMapOf<String, Double>()

    /** Minutes with a record level, one more building than ever, one more building past a milestone or a bigger silo. */
    val growthMinutes = mutableListOf<Int>()

    private var best = listOf(0, 0, 0, 0, 0)
    private var clockSec = 0.0
    private var minutesPlayed = 0

    fun play(days: Int) {
        val sitting = PLAY_MINUTES_PER_DAY / sessionsPerDay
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
        val events =
            earth.openDistricts.map { it.name } +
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
        Districts.nextToOpen(state.body(BodyId.EARTH))?.let { send(SimInputEvent.OpenDistrict(it.id)) }
        for (id in ProjectId.entries) {
            if (Projects.isReadyToLaunch(state, id)) send(SimInputEvent.LaunchProject(id))
            if (Projects.nextDelivery(state, id) != null) send(SimInputEvent.DeliverToProject(id))
        }
        choose()
        repeat(ACTIONS_PER_MINUTE) { if (!actOnce()) return }
    }

    /** A guided player weighs heat against power, a careless one takes the first card, and a wide one never picks. */
    private fun choose() {
        if (style == PlayStyle.WIDE) return
        val earth = state.body(BodyId.EARTH)
        val pad = earth.builtPads().firstOrNull { Evolutions.openChoice(state, it) != null } ?: return
        val tier = checkNotNull(Evolutions.openChoice(state, pad))
        val budget = ThrottleCalculator.computeBodyBudget(earth, state)
        val heat = Districts.districtOf(BodyId.EARTH, pad.index)?.let { budget.districts[it]?.thermalRatio } ?: 1.0
        val second = style == PlayStyle.GUIDED && heat < budget.powerRatio
        val option = if (second) EvolutionOption.SECOND else EvolutionOption.FIRST
        send(SimInputEvent.ChooseEvolution(BodyId.EARTH, pad.index, tier, option))
    }

    private fun actOnce(): Boolean {
        val earth = state.body(BodyId.EARTH)
        val budget = ThrottleCalculator.computeBodyBudget(earth, state)
        val worst = earth.openDistricts.minOf { budget.throttleFor(it) }
        val advice = BottleneckAdvisor.advise(earth, state)
        // Splitting the space anew costs nothing, so even a careless player taps that away.
        val listens =
            style != PlayStyle.CARELESS || worst < CARELESS_LIMIT || advice?.action is SiloInputEvent.AssignSpace
        val fix = advice?.takeIf { listens && it.affordable }?.action
        if (fix != null) return send(fix)
        nextBuilding(earth)?.let { return send(it) }
        val limit = if (style == PlayStyle.WIDE) WIDE_LEVEL_LIMIT else Catalog.MAX_LEVEL
        val target =
            earth.builtPads().filter { it.level < limit && isWorthRaising(earth, it) }
                .minByOrNull { it.level }
        if (target != null) return send(SimInputEvent.UpgradeModule(BodyId.EARTH, target.index))
        val silo = SiloInputEvent.Upgrade(BodyId.EARTH)
        // There is only one silo, so even those who would rather build a second of everything have to raise it.
        return earth.silo.level < Catalog.MAX_LEVEL && isSpare(earth, silo) && isAffordable(earth, silo) && send(silo)
    }

    /** The next building the chain is missing, on a pad that suits it. */
    private fun nextBuilding(earth: BodyState): SimInputEvent? {
        val built = earth.builtPads().groupingBy { it.activeType }.eachCount()
        val seen = mutableMapOf<ModuleType, Int>()
        val type =
            wishlist.firstOrNull { wanted ->
                val nth = (seen[wanted] ?: 0) + 1
                seen[wanted] = nth
                (built[wanted] ?: 0) < nth
            } ?: return null
        val pads = earth.freePads()
        val pad =
            pads.firstOrNull { pad ->
                Districts.districtOf(earth.id, pad.index)?.let { Districts.isFit(it, type) } == true
            }
        val index = (pad ?: pads.firstOrNull())?.index ?: return null
        val build = SimInputEvent.BuildModule(BodyId.EARTH, index, type)
        return build.takeIf { ActionProcessor.canAfford(earth.stockpiles, ActionProcessor.costOf(state, it)) }
    }

    private fun isWorthRaising(
        earth: BodyState,
        pad: Pad
    ): Boolean {
        val upgrade = SimInputEvent.UpgradeModule(BodyId.EARTH, pad.index)
        return isSpare(earth, upgrade) && isAffordable(earth, upgrade)
    }

    private fun isAffordable(
        earth: BodyState,
        upgrade: SimInputEvent
    ): Boolean = ActionProcessor.canAfford(earth.stockpiles, ActionProcessor.costOf(state, upgrade))

    /** Saves for the next district instead of spending its price on upgrades. */
    private fun isSpare(
        earth: BodyState,
        upgrade: SimInputEvent
    ): Boolean {
        val project = Projects.current(state)?.let { Projects.nextDelivery(state, it) }
        val goal = Districts.nextToOpen(earth)?.openCost ?: project.orEmpty()
        val cost = ActionProcessor.costOf(state, upgrade)
        return cost.none { (resource, amount) -> amount > (goal[resource] ?: Double.MAX_VALUE) * SAVING_SHARE }
    }

    companion object {
        private const val PLAY_MINUTES_PER_DAY = 120
        private const val MINUTE_SEC = 60.0
        private const val DAY_SEC = 86_400.0
        private const val ACTIONS_PER_MINUTE = 3
        private const val SAVING_SHARE = 0.25
        private const val CARELESS_LIMIT = 0.5
        private const val WIDE_LEVEL_LIMIT = 6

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
