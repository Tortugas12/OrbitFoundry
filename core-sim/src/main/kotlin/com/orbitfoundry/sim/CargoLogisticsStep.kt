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
        var dyson = state.dyson

        val remainingShuttles = mutableListOf<ShuttleInFlight>()
        for (shuttle in state.shuttles) {
            val updatedRemaining = (shuttle.remainingSec - deltaSec).coerceAtLeast(0.0)
            if (updatedRemaining > 0.0) {
                remainingShuttles.add(shuttle.copy(remainingSec = updatedRemaining))
            } else {
                val arrival = resolveShuttleArrival(shuttle, bodies, dyson, events)
                dyson = arrival.dyson
                if (arrival.keptHolding != null) {
                    remainingShuttles.add(arrival.keptHolding)
                    holdingRouteIds.add(shuttle.routeId)
                }
            }
        }

        val launchState =
            launchScheduledRoutes(
                state = state.copy(bodies = bodies, dyson = dyson, shuttles = remainingShuttles),
                deltaSec = deltaSec,
                holdingRouteIds = holdingRouteIds,
                events = events
            )
        return launchState to events
    }

    private data class ArrivalOutcome(
        val dyson: DysonState,
        val keptHolding: ShuttleInFlight?
    )

    private fun resolveShuttleArrival(
        shuttle: ShuttleInFlight,
        bodies: MutableMap<BodyId, BodyState>,
        dyson: DysonState,
        events: MutableList<SimEmittedEvent>
    ): ArrivalOutcome =
        when (val dest = shuttle.destination) {
            RouteDestination.DysonEscrow -> {
                val nextDyson = deliverToDyson(dyson, shuttle.resource, shuttle.amount, events)
                events.add(SimEmittedEvent.ShuttleDelivered(shuttle.id, shuttle.resource, shuttle.amount))
                ArrivalOutcome(dyson = nextDyson, keptHolding = null)
            }
            is RouteDestination.BodyTarget -> {
                val targetBody = bodies[dest.bodyId]
                if (targetBody == null || !targetBody.unlocked) {
                    ArrivalOutcome(dyson = dyson, keptHolding = shuttle.copy(remainingSec = 0.0))
                } else {
                    val cap = computeStorageCap(targetBody)
                    val current = targetBody.stockpiles[shuttle.resource] ?: 0.0
                    if (current + shuttle.amount > cap) {
                        ArrivalOutcome(dyson = dyson, keptHolding = shuttle.copy(remainingSec = 0.0))
                    } else {
                        val updatedStock = targetBody.stockpiles.toMutableMap()
                        updatedStock[shuttle.resource] = current + shuttle.amount
                        bodies[dest.bodyId] = targetBody.copy(stockpiles = updatedStock)
                        events.add(SimEmittedEvent.ShuttleDelivered(shuttle.id, shuttle.resource, shuttle.amount))
                        ArrivalOutcome(dyson = dyson, keptHolding = null)
                    }
                }
            }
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
        val fuelCost = launchFuelCost(route.sourceBody, state)
        val transitSec = Catalog.transitDurationSec(route.sourceBody, route.destination)

        while (cooldown <= 0.0 && launches < MAX_LAUNCHES_PER_TICK) {
            val launched = tryLaunchOne(currentSource, route, fuelCost, state.dyson)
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
        dyson: DysonState
    ): Pair<BodyState, Double>? {
        val haveFuel = source.stockpiles[ResourceType.FUEL] ?: 0.0
        val havePayload = source.stockpiles[route.resource] ?: 0.0
        val sameFuel = route.resource == ResourceType.FUEL
        val reservedFuel = if (sameFuel) fuelCost else 0.0
        val spareCargo = havePayload - reservedFuel

        if (haveFuel < fuelCost || spareCargo < route.batchSize) {
            return null
        }
        val payloadNeeded = min(spareCargo, payloadCapacity(source, route.batchSize, dyson))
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
        state: GameState
    ): Double {
        val bodyMult = Catalog.bodyDef(sourceBody).launchFuelMultiplier
        val techMult = if (TechChoiceId.MASS_DRIVER_NETWORK in state.selectedTechs) MASS_DRIVER_FUEL_MULT else 1.0
        return Catalog.BASE_LAUNCH_FUEL * bodyMult * techMult
    }

    /** Cargo one shuttle can lift: the scheduled batch, scaled by the best Launch Pad level and local gravity. */
    fun payloadCapacity(
        source: BodyState,
        batchSize: Double,
        dyson: DysonState = DysonState()
    ): Double {
        val padLevel = source.slots.filter { it.moduleType == ModuleType.LAUNCH_PAD }.maxOfOrNull { it.level } ?: 1
        return batchSize * Catalog.productionLevelScale(padLevel) *
            Catalog.bodyDef(source.id).payloadMultiplier * DysonMilestones.payloadMultiplier(dyson)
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

    private fun computeStorageCap(body: BodyState): Double {
        var cap = Catalog.BASE_STORAGE_CAP
        for (slot in body.slots) {
            val moduleType = slot.moduleType
            if (moduleType != null && slot.level > 0) {
                cap += Catalog.moduleDef(moduleType).storageBonus * slot.level
            }
        }
        return cap
    }
}
