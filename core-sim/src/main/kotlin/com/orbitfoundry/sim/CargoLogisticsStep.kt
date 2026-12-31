package com.orbitfoundry.sim

import kotlin.math.min

object CargoLogisticsStep {
    private const val MAX_LAUNCHES_PER_TICK = 10

    fun advanceLogistics(
        state: GameState,
        deltaSec: Double
    ): Pair<GameState, List<SimEmittedEvent>> {
        if (deltaSec <= 0.0 || (state.routes.isEmpty() && state.shuttles.isEmpty())) return state to emptyList()
        val events = mutableListOf<SimEmittedEvent>()
        val bodies = state.bodies.toMutableMap()
        val holdingRoutes = mutableSetOf<String>()
        val inFlight =
            state.shuttles.mapNotNull { shuttle ->
                val moved = shuttle.copy(remainingSec = (shuttle.remainingSec - deltaSec).coerceAtLeast(0.0))
                when {
                    moved.remainingSec > 0.0 -> moved
                    unload(moved, bodies) -> {
                        events.add(SimEmittedEvent.ShuttleDelivered(moved.id, moved.resource, moved.amount))
                        null
                    }
                    else -> moved.also { holdingRoutes.add(it.routeId) }
                }
            }
        val arrived = state.copy(bodies = bodies, shuttles = inFlight)
        return launchRoutes(arrived, deltaSec, holdingRoutes, events) to events
    }

    /** False when the target has no room. The shuttle then waits, and no cargo is lost. */
    private fun unload(
        shuttle: ShuttleInFlight,
        bodies: MutableMap<BodyId, BodyState>
    ): Boolean {
        val target = bodies.getValue((shuttle.destination as RouteDestination.BodyTarget).bodyId)
        val total = target.stock(shuttle.resource) + shuttle.amount
        val fits = target.unlocked && total <= CommonSilo.spaceFor(target.silo, shuttle.resource)
        if (fits) bodies[target.id] = target.copy(stockpiles = target.stockpiles + (shuttle.resource to total))
        return fits
    }

    private fun launchRoutes(
        state: GameState,
        deltaSec: Double,
        holdingRoutes: Set<String>,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        var current = state
        val routes =
            state.routes.map { route ->
                val holding = route.id in holdingRoutes
                val hasPad = current.body(route.sourceBody).pads.any { it.activeType == ModuleType.LAUNCH_PAD }
                if (!route.enabled || holding || !hasPad) {
                    route.copy(holding = holding)
                } else {
                    val (next, cooldown) = launchDue(current, route, deltaSec, events)
                    current = next
                    route.copy(cooldownRemainingSec = cooldown, holding = false)
                }
            }
        return current.copy(routes = routes)
    }

    private fun launchDue(
        state: GameState,
        route: CargoRoute,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): Pair<GameState, Double> {
        var current = state
        var cooldown = route.cooldownRemainingSec - deltaSec
        var launches = 0
        while (cooldown <= 0.0 && launches < MAX_LAUNCHES_PER_TICK) {
            val (source, amount) = load(current.body(route.sourceBody), route) ?: return current to 0.0
            val id = "shuttle_${current.nextShuttleSeq}"
            val shuttle =
                ShuttleInFlight(
                    id = id,
                    routeId = route.id,
                    sourceBody = route.sourceBody,
                    destination = route.destination,
                    resource = route.resource,
                    amount = amount,
                    totalDurationSec = Catalog.TRANSIT_SEC,
                    remainingSec = Catalog.TRANSIT_SEC
                )
            current =
                current.withBody(source).copy(
                    shuttles = current.shuttles + shuttle,
                    nextShuttleSeq = current.nextShuttleSeq + 1
                )
            events.add(SimEmittedEvent.ShuttleLaunched(id, route.resource, amount))
            cooldown += Catalog.ROUTE_COOLDOWN_SEC
            launches += 1
        }
        return current to cooldown.coerceAtLeast(0.0)
    }

    private fun load(
        source: BodyState,
        route: CargoRoute
    ): Pair<BodyState, Double>? {
        val fuelCost = launchFuelCost(source.id)
        val reserved = if (route.resource == ResourceType.FUEL) fuelCost else 0.0
        val spare = source.stock(route.resource) - reserved
        if (source.stock(ResourceType.FUEL) < fuelCost || spare < route.batchSize) return null
        val amount = min(spare, payloadCapacity(source, route.batchSize))
        val fueled = source.stockpiles + (ResourceType.FUEL to source.stock(ResourceType.FUEL) - fuelCost)
        val left = ((fueled[route.resource] ?: 0.0) - amount).coerceAtLeast(0.0)
        return source.copy(stockpiles = fueled + (route.resource to left)) to amount
    }

    fun launchFuelCost(source: BodyId): Double = Catalog.BASE_LAUNCH_FUEL * Catalog.bodyDef(source).launchFuelMultiplier

    /** Cargo one shuttle can lift: the scheduled batch, scaled by the best Launch Pad and local gravity. */
    fun payloadCapacity(
        source: BodyState,
        batchSize: Double
    ): Double {
        val pads = source.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }
        val best =
            pads.maxOfOrNull { Catalog.outputScale(it.level) * DistrictLinks.outputMultiplier(source, it.index) }
        return batchSize * (best ?: 1.0) * Catalog.bodyDef(source.id).payloadMultiplier
    }
}
