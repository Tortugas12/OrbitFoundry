package com.orbitfoundry.sim

private const val HALF_SHARE = 0.5

/** Launch Pad shipping planner used by [CasualPlayer] during pacing tests. */
internal object CasualShipping {
    private data class ShipPlanContext(
        val state: GameState,
        val body: BodyState,
        val others: List<BodyState>,
        val ownSaved: Map<ResourceType, Double>,
        val claimed: MutableSet<Pair<BodyId, ResourceType>>,
        val send: (SimInputEvent) -> Boolean
    )

    fun manage(
        state: GameState,
        world: BodyId,
        send: (SimInputEvent) -> Boolean
    ) {
        val body = state.body(world)
        val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }
        val others = state.bodies.values.filter { it.unlocked && it.id != world }
        if (pads.isEmpty() || others.isEmpty()) return
        val ctx = ShipPlanContext(state, body, others, openProjectNeeds(state, world), mutableSetOf(), send)
        for (pad in pads) {
            val cap = Shipping.cargoOf(body, pad)
            if (cap >= Shipping.SMALLEST_LOAD) assignPadShipment(ctx, pad, cap)
        }
    }

    private fun assignPadShipment(
        ctx: ShipPlanContext,
        pad: Pad,
        cap: Double
    ) {
        if (MissionPlanner.activeShuttleFor(ctx.state, ctx.body.id, pad.index) != null) return
        val existing = Shipping.shipmentAt(ctx.state, ctx.body.id, pad.index)
        val desired = pickShipment(ctx.state, ctx.body, ctx.others, ctx.ownSaved, cap, ctx.claimed)
        if (desired == null) {
            if (existing != null) ctx.send(SimInputEvent.ClearShipment(ctx.body.id, pad.index))
            return
        }
        val (target, resource, amount) = desired
        ctx.claimed += target to resource
        val sameRoute = existing?.target == target && existing.manifest.keys == setOf(resource)
        if (sameRoute && (existing.targetTotal >= amount || existing.loadedTotal > 0.0)) return
        ctx.send(SimInputEvent.ConfigureShipment(ctx.body.id, pad.index, target, mapOf(resource to amount)))
    }

    private fun openProjectNeeds(
        state: GameState,
        world: BodyId
    ): Map<ResourceType, Double> {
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
        state: GameState,
        source: BodyState,
        others: List<BodyState>,
        ownSaved: Map<ResourceType, Double>,
        cap: Double,
        claimed: Set<Pair<BodyId, ResourceType>>
    ): Triple<BodyId, ResourceType, Double>? {
        val spareOf = spareCalculator(source, ownSaved)
        return projectShipment(state, source, others, spareOf, cap, claimed)
            ?: fuelShipment(state, source, others, spareOf, cap, claimed)
            ?: colonyShipment(state, source, others, spareOf, cap, claimed)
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
        state: GameState,
        targetId: BodyId,
        res: ResourceType
    ): Double = state.shuttles.filter { it.target == targetId }.sumOf { it.effectiveCargo[res] ?: 0.0 }

    private fun projectShipment(
        state: GameState,
        source: BodyState,
        others: List<BodyState>,
        spareOf: (ResourceType) -> Double,
        cap: Double,
        claimed: Set<Pair<BodyId, ResourceType>>
    ): Triple<BodyId, ResourceType, Double>? =
        others
            .flatMap { target ->
                openProjectNeeds(state, target.id).entries.mapNotNull { (res, need) ->
                    val isHomeOnly = Catalog.worldsOf(res) == setOf(source.id)
                    val isSupplier = isHomeOnly || (source.id == BodyId.EARTH && target.id != BodyId.EARTH)
                    val have = target.stock(res) + comingAmount(state, target.id, res)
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
        state: GameState,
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
                .minByOrNull { it.stock(ResourceType.FUEL) + comingAmount(state, it.id, ResourceType.FUEL) }
                ?: return null
        val space = CommonSilo.spaceFor(fuelTarget.silo, ResourceType.FUEL)
        val have = fuelTarget.stock(ResourceType.FUEL) + comingAmount(state, fuelTarget.id, ResourceType.FUEL)
        val missing = (space - have).coerceAtLeast(0.0)
        return if (have < space * HALF_SHARE && missing >= Shipping.SMALLEST_LOAD) {
            Triple(fuelTarget.id, ResourceType.FUEL, minOf(cap, missing))
        } else {
            null
        }
    }

    private fun colonyShipment(
        state: GameState,
        source: BodyState,
        others: List<BodyState>,
        spareOf: (ResourceType) -> Double,
        cap: Double,
        claimed: Set<Pair<BodyId, ResourceType>>
    ): Triple<BodyId, ResourceType, Double>? =
        others
            .flatMap { target ->
                val needs = StoragePlanner.needs(target, state)
                val firstLevels = firstLevelPrices(state, target)
                (needs.keys + firstLevels.keys).mapNotNull { res ->
                    val isHomeOnly = Catalog.worldsOf(res) == setOf(source.id)
                    val isEarthHelping =
                        source.id == BodyId.EARTH && target.id != BodyId.EARTH && res != ResourceType.ORE
                    val need = maxOf(needs[res] ?: 0.0, firstLevels[res] ?: 0.0)
                    val space = CommonSilo.spaceFor(target.silo, res)
                    val goal = minOf(need * 2.0, space)
                    val have = target.stock(res) + comingAmount(state, target.id, res)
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

    private fun firstLevelPrices(
        state: GameState,
        body: BodyState
    ): Map<ResourceType, Double> {
        if (body.freePads().isEmpty()) return emptyMap()
        val prices = Catalog.availableModules(body.id, state).map { Catalog.moduleCostForLevel(it, 1) }
        return ResourceType.entries.associateWith { res -> prices.maxOfOrNull { it[res] ?: 0.0 } ?: 0.0 }
    }
}
