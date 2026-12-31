package com.orbitfoundry.sim

import kotlin.math.min

object CargoLogisticsStep {
    private const val MASS_DRIVER_FUEL_MULT = 0.50
    private const val MAX_LAUNCHES_PER_TICK = 10

    fun advanceLogistics(
        state: GameState,
        deltaSec: Double
    ): Pair<GameState, List<SimEmittedEvent>> {
        if (deltaSec <= 0.0) return state to emptyList()
        val events = mutableListOf<SimEmittedEvent>()
        val bodies = state.bodies.toMutableMap()
        val holdingRouteIds = mutableSetOf<String>()
        val arrivalCtx =
            ArrivalContext(
                bodies = bodies,
                dyson = state.dyson,
                retroUnlocked = state.retroUpgradesUnlocked,
                retroEscrow = state.retroEscrow,
                state = state,
                events = events
            )
        val remainingShuttles = mutableListOf<ShuttleInFlight>()
        for (shuttle in state.shuttles) {
            val updatedRemaining = (shuttle.remainingSec - deltaSec).coerceAtLeast(0.0)
            if (updatedRemaining > 0.0) {
                remainingShuttles.add(shuttle.copy(remainingSec = updatedRemaining))
            } else {
                val keptHolding = resolveShuttleArrival(shuttle, arrivalCtx)
                if (keptHolding != null) {
                    remainingShuttles.add(keptHolding)
                    holdingRouteIds.add(shuttle.routeId)
                }
            }
        }

        val launchState =
            launchScheduledRoutes(
                state =
                    state.copy(
                        bodies = bodies,
                        dyson = arrivalCtx.dyson,
                        shuttles = remainingShuttles,
                        retroUpgradesUnlocked = arrivalCtx.retroUnlocked,
                        retroEscrow = arrivalCtx.retroEscrow
                    ),
                deltaSec = deltaSec,
                holdingRouteIds = holdingRouteIds,
                events = events
            )
        return launchState to events
    }

    private class ArrivalContext(
        val bodies: MutableMap<BodyId, BodyState>,
        var dyson: DysonState,
        var retroUnlocked: Set<RetroUpgradeId>,
        var retroEscrow: Map<RetroUpgradeId, Double>,
        val state: GameState,
        val events: MutableList<SimEmittedEvent>
    )

    private fun resolveShuttleArrival(
        shuttle: ShuttleInFlight,
        ctx: ArrivalContext
    ): ShuttleInFlight? =
        when (val dest = shuttle.destination) {
            RouteDestination.DysonEscrow -> {
                val effectiveAmount = shuttle.amount * FtlPrestige.dysonContributionMultiplier(ctx.state)
                ctx.dyson = deliverToDyson(ctx.dyson, shuttle.resource, effectiveAmount, ctx.events)
                ctx.events.add(SimEmittedEvent.ShuttleDelivered(shuttle.id, shuttle.resource, shuttle.amount))
                null
            }
            is RouteDestination.BodyTarget -> resolveBodyArrival(shuttle, dest.bodyId, ctx)
        }

    private fun resolveBodyArrival(
        shuttle: ShuttleInFlight,
        targetBodyId: BodyId,
        ctx: ArrivalContext
    ): ShuttleInFlight? {
        val targetBody = ctx.bodies[targetBodyId]
        val cap = targetBody?.let { ThrottleCalculator.effectiveStorageCap(it, ctx.state) } ?: 0.0
        val current = targetBody?.stockpiles?.get(shuttle.resource) ?: 0.0
        if (targetBody == null || !targetBody.unlocked || current + shuttle.amount > cap) {
            return shuttle.copy(remainingSec = 0.0)
        }
        val updatedStock = targetBody.stockpiles.toMutableMap()
        updatedStock[shuttle.resource] = current + shuttle.amount
        ctx.bodies[targetBodyId] = targetBody.copy(stockpiles = updatedStock)
        ctx.events.add(SimEmittedEvent.ShuttleDelivered(shuttle.id, shuttle.resource, shuttle.amount))
        val retroUpdate =
            RetroRingSupport.recordDelivery(
                input =
                    RetroDeliveryInput(
                        sourceBody = shuttle.sourceBody,
                        targetBody = targetBodyId,
                        resource = shuttle.resource,
                        amount = shuttle.amount,
                        unlocked = ctx.retroUnlocked,
                        escrow = ctx.retroEscrow
                    ),
                bodies = ctx.bodies,
                events = ctx.events
            )
        ctx.retroUnlocked = retroUpdate.retroUpgradesUnlocked
        ctx.retroEscrow = retroUpdate.retroEscrow
        return null
    }

    private fun deliverToDyson(
        dyson: DysonState,
        resource: ResourceType,
        amount: Double,
        events: MutableList<SimEmittedEvent>
    ): DysonState {
        val updatedEscrow = dyson.escrow.toMutableMap()
        updatedEscrow[resource] = (updatedEscrow[resource] ?: 0.0) + amount
        var completed = dyson.segmentsCompleted
        val cost = Catalog.dysonSegmentCost()

        var canBuild = canAffordMap(updatedEscrow, cost)
        while (completed < dyson.totalSegments && canBuild) {
            subtractMap(updatedEscrow, cost)
            completed += 1
            events.add(SimEmittedEvent.DysonSegmentCompleted(completed, dyson.totalSegments))
            canBuild = canAffordMap(updatedEscrow, cost)
        }
        val updated = dyson.copy(segmentsCompleted = completed, escrow = updatedEscrow)
        for (milestone in DysonMilestones.reachedBetween(dyson, updated)) {
            events.add(SimEmittedEvent.DysonMilestoneReached(milestone))
        }
        return updated
    }

    private fun launchScheduledRoutes(
        state: GameState,
        deltaSec: Double,
        holdingRouteIds: Set<String>,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val bodies = state.bodies.toMutableMap()
        val shuttles = state.shuttles.toMutableList()
        var nextShuttleSeq = state.nextShuttleSeq
        val updatedRoutes = mutableListOf<CargoRoute>()

        for (route in state.routes) {
            val isHolding = route.id in holdingRouteIds
            val source = bodies[route.sourceBody]
            val canLaunch = route.enabled && !isHolding && acceptsCargo(route.destination, state.dyson)
            if (!canLaunch || source == null || !hasActiveLaunchPad(source)) {
                updatedRoutes.add(route.copy(holding = isHolding))
            } else {
                val launchResult =
                    processSingleRoute(
                        route = route,
                        source = source,
                        state = state,
                        deltaSec = deltaSec,
                        nextShuttleSeq = nextShuttleSeq,
                        shuttles = shuttles,
                        events = events
                    )
                bodies[route.sourceBody] = launchResult.source
                nextShuttleSeq = launchResult.nextSeq
                updatedRoutes.add(launchResult.route)
            }
        }

        return state.copy(
            bodies = bodies,
            routes = updatedRoutes,
            shuttles = shuttles,
            nextShuttleSeq = nextShuttleSeq
        )
    }

    private data class RouteProcessResult(
        val route: CargoRoute,
        val source: BodyState,
        val nextSeq: Long
    )

    private fun processSingleRoute(
        route: CargoRoute,
        source: BodyState,
        state: GameState,
        deltaSec: Double,
        nextShuttleSeq: Long,
        shuttles: MutableList<ShuttleInFlight>,
        events: MutableList<SimEmittedEvent>
    ): RouteProcessResult {
        var cooldown = route.cooldownRemainingSec - deltaSec
        var currentSource = source
        var seq = nextShuttleSeq
        var launches = 0
        val fuelCost = launchFuelCost(route.sourceBody, state, route.destination)
        val transitSec = effectiveTransitDurationSec(route.sourceBody, route.destination, state)

        while (cooldown <= 0.0 && launches < MAX_LAUNCHES_PER_TICK) {
            val launched = tryLaunchOne(currentSource, route, fuelCost, state)
            if (launched == null) {
                cooldown = 0.0
                break
            }
            val (updatedSource, cargoAmount) = launched
            currentSource = updatedSource
            val shuttleId = "shuttle_$seq"
            seq += 1
            shuttles.add(
                ShuttleInFlight(
                    id = shuttleId,
                    routeId = route.id,
                    sourceBody = route.sourceBody,
                    destination = route.destination,
                    resource = route.resource,
                    amount = cargoAmount,
                    totalDurationSec = transitSec,
                    remainingSec = transitSec
                )
            )
            events.add(SimEmittedEvent.ShuttleLaunched(shuttleId, route.resource, cargoAmount))
            cooldown += Catalog.ROUTE_COOLDOWN_SEC
            launches += 1
        }
        return RouteProcessResult(
            route = route.copy(cooldownRemainingSec = cooldown.coerceAtLeast(0.0), holding = false),
            source = currentSource,
            nextSeq = seq
        )
    }

    private fun tryLaunchOne(
        source: BodyState,
        route: CargoRoute,
        fuelCost: Double,
        state: GameState
    ): Pair<BodyState, Double>? {
        val haveFuel = source.stockpiles[ResourceType.FUEL] ?: 0.0
        val havePayload = source.stockpiles[route.resource] ?: 0.0
        val sameFuel = route.resource == ResourceType.FUEL
        val reservedFuel = if (sameFuel) fuelCost else 0.0
        val spareCargo = havePayload - reservedFuel

        if (haveFuel < fuelCost || spareCargo < route.batchSize) {
            return null
        }
        val payloadNeeded = min(spareCargo, payloadCapacity(source, route.batchSize, state.dyson, state))
        val totalFuelNeeded = if (sameFuel) fuelCost + payloadNeeded else fuelCost
        val updatedStock = source.stockpiles.toMutableMap()
        if (sameFuel) {
            updatedStock[ResourceType.FUEL] = (haveFuel - totalFuelNeeded).coerceAtLeast(0.0)
        } else {
            updatedStock[ResourceType.FUEL] = (haveFuel - fuelCost).coerceAtLeast(0.0)
            updatedStock[route.resource] = (havePayload - payloadNeeded).coerceAtLeast(0.0)
        }
        return source.copy(stockpiles = updatedStock) to payloadNeeded
    }

    fun launchFuelCost(
        sourceBody: BodyId,
        state: GameState,
        destination: RouteDestination? = null
    ): Double {
        val bodyMult = Catalog.bodyDef(sourceBody).launchFuelMultiplier
        val techMult = if (TechChoiceId.MASS_DRIVER_NETWORK in state.selectedTechs) MASS_DRIVER_FUEL_MULT else 1.0
        val retroMult = RetroUpgrades.launchFuelMultiplier(sourceBody, destination, state)
        return Catalog.BASE_LAUNCH_FUEL * bodyMult * techMult * retroMult
    }

    fun effectiveTransitDurationSec(
        source: BodyId,
        destination: RouteDestination,
        state: GameState
    ): Double {
        val base = Catalog.transitDurationSec(source, destination)
        val retroMult = RetroUpgrades.transitDurationMultiplier(source, destination, state)
        val speedMult = FtlPrestige.transitSpeedMultiplier(state)
        return (base * retroMult / speedMult).coerceAtLeast(1.0)
    }

    /** Cargo one shuttle can lift: the scheduled batch, scaled by the best Launch Pad level and local gravity. */
    fun payloadCapacity(
        source: BodyState,
        batchSize: Double,
        dyson: DysonState = DysonState(),
        state: GameState? = null
    ): Double {
        val padLevel = source.slots.filter { it.moduleType == ModuleType.LAUNCH_PAD }.maxOfOrNull { it.level } ?: 1
        val retroMult = if (state != null) RetroUpgrades.payloadMultiplier(state) else 1.0
        return batchSize * Catalog.productionLevelScale(padLevel) *
            Catalog.bodyDef(source.id).payloadMultiplier *
            DysonMilestones.payloadMultiplier(dyson) *
            retroMult
    }

    /** A finished Dyson Sphere needs nothing more, so its routes stand by instead of burning fuel and cargo. */
    private fun acceptsCargo(
        destination: RouteDestination,
        dyson: DysonState
    ): Boolean = destination != RouteDestination.DysonEscrow || !dyson.isComplete

    private fun hasActiveLaunchPad(body: BodyState): Boolean =
        body.unlocked && body.slots.any { it.moduleType == ModuleType.LAUNCH_PAD && it.level > 0 }

    private fun canAffordMap(
        pool: Map<ResourceType, Double>,
        cost: Map<ResourceType, Double>
    ): Boolean = cost.all { (res, needed) -> (pool[res] ?: 0.0) >= needed }

    private fun subtractMap(
        pool: MutableMap<ResourceType, Double>,
        cost: Map<ResourceType, Double>
    ) {
        for ((res, needed) in cost) {
            pool[res] = ((pool[res] ?: 0.0) - needed).coerceAtLeast(0.0)
        }
    }
}
