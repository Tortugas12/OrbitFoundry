package com.orbitfoundry.sim

/** Launch Pads load mission cargo & fuel via conveyors while docked, fly round trips, and stop when done. */
object Shipping {
    const val FLIGHT_SEC = 90.0
    const val SMALLEST_LOAD = 1.0
    private const val DEFAULT_LAUNCH_SEC = 60.0
    private const val UNLOAD_DISPLAY_SEC = 6.0

    fun shipmentAt(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int
    ): PadShipment? = state.shipping.shipments.firstOrNull { it.bodyId == bodyId && it.padIndex == padIndex }

    /** What one ship from this pad carries. Weak gravity lets it lift more. */
    fun cargoOf(
        body: BodyState,
        pad: Pad
    ): Double {
        val def = Evolutions.workingDef(pad) ?: return 0.0
        val boost = DistrictLinks.outputMultiplier(body, pad.index) * Catalog.bodyDef(body.id).payloadMultiplier
        return def.cargo * Catalog.outputScale(pad.level, body.id) * boost
    }

    fun fuelFor(
        body: BodyState,
        pad: Pad
    ): Double {
        val def = Evolutions.workingDef(pad) ?: return 0.0
        return def.launchFuel * Catalog.useScale(pad.level, body.id) * Catalog.bodyDef(body.id).launchFuelMultiplier
    }

    fun launchSecOf(pad: Pad): Double = Evolutions.workingDef(pad)?.launchSec ?: DEFAULT_LAUNCH_SEC

    /** Total cargo units per second conveyors can load onto this Launch Pad's docked ship. */
    fun cargoRatePerSec(
        body: BodyState,
        pad: Pad,
        state: GameState
    ): Double {
        val throttle = padThrottle(body, pad, state)
        return (cargoOf(body, pad) / launchSecOf(pad)) * throttle
    }

    /** Launch fuel units per second conveyors can load onto this Launch Pad's docked ship. */
    fun fuelRatePerSec(
        body: BodyState,
        pad: Pad,
        state: GameState
    ): Double {
        val throttle = padThrottle(body, pad, state)
        return (fuelFor(body, pad) / launchSecOf(pad)) * throttle
    }

    /** Exact per-second conveyor intake rates currently flowing into this Launch Pad (empty while ship is away). */
    fun activeLoadRates(
        body: BodyState,
        pad: Pad,
        state: GameState
    ): Map<ResourceType, Double> {
        val shipment = activeLoadingShipment(body, pad, state) ?: return emptyMap()
        val trip = currentTripOf(shipment, cargoOf(body, pad))
        if (trip.isEmpty()) return emptyMap()
        return computeLoadRates(body, pad, state, shipment, trip)
    }

    /** Conveyor outflow rates for outbound ships landing or waiting to unload on this world's Launch Pads. */
    fun activeUnloadRates(
        body: BodyState,
        state: GameState
    ): Map<Int, Map<ResourceType, Double>> {
        val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }
        if (pads.isEmpty() || Weather.isStorm(body, state)) return emptyMap()
        val result = mutableMapOf<Int, MutableMap<ResourceType, Double>>()
        val arriving =
            state.shuttles.filter { !it.isReturning && it.target == body.id && it.remainingSec <= UNLOAD_DISPLAY_SEC }
        for (shuttle in arriving) {
            val pad = pads[shuttleNumber(shuttle.id) % pads.size]
            val rate = cargoRatePerSec(body, pad, state)
            addUnloadFlows(body, shuttle, rate, result.getOrPut(pad.index) { mutableMapOf() })
        }
        return result.filterValues { it.isNotEmpty() }
    }

    fun advance(
        state: GameState,
        deltaSec: Double
    ): Pair<GameState, List<SimEmittedEvent>> {
        val events = mutableListOf<SimEmittedEvent>()
        val afterFlights = advanceShippingFlights(state, deltaSec, events)
        return loadAndLaunch(afterFlights, deltaSec, events) to events
    }

    private fun activeLoadingShipment(
        body: BodyState,
        pad: Pad,
        state: GameState
    ): PadShipment? {
        val canLoad =
            pad.activeType == ModuleType.LAUNCH_PAD &&
                !Weather.isStorm(body, state) &&
                MissionPlanner.activeShuttleFor(state, body.id, pad.index) == null
        val shipment = if (canLoad) shipmentAt(state, body.id, pad.index) else null
        return shipment?.takeIf { !it.isPaused && !it.isCancelling }
    }

    private fun computeLoadRates(
        body: BodyState,
        pad: Pad,
        state: GameState,
        shipment: PadShipment,
        trip: Map<ResourceType, Double>
    ): Map<ResourceType, Double> {
        val rates = mutableMapOf<ResourceType, Double>()
        val fuelNeeded = (fuelFor(body, pad) - shipment.fuelLoaded).coerceAtLeast(0.0)
        if (fuelNeeded > SHIPPING_EPS && body.stock(ResourceType.FUEL) > SHIPPING_EPS) {
            rates[ResourceType.FUEL] = fuelRatePerSec(body, pad, state)
        }
        val missing =
            trip.mapNotNull { (resource, target) ->
                val need = (target - (shipment.loaded[resource] ?: 0.0)).coerceAtLeast(0.0)
                if (need > SHIPPING_EPS && body.stock(resource) > SHIPPING_EPS) resource to need else null
            }
        val missingTotal = missing.sumOf { it.second }
        if (missingTotal > SHIPPING_EPS) {
            val totalRate = cargoRatePerSec(body, pad, state)
            for ((resource, need) in missing) {
                rates[resource] = (rates[resource] ?: 0.0) + totalRate * (need / missingTotal)
            }
        }
        return rates
    }

    private fun loadAndLaunch(
        state: GameState,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (state.shipping.shipments.isEmpty()) return state
        var current = state
        for (initial in state.shipping.shipments) {
            val pad = activePadFor(current, initial) ?: continue
            current = advanceDockedPad(current, pad, initial, deltaSec, events)
        }
        return current
    }

    private fun advanceDockedPad(
        state: GameState,
        pad: Pad,
        initial: PadShipment,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = state.body(initial.bodyId)
        val capacity = cargoOf(body, pad)
        val trip = currentTripOf(initial, capacity)
        if (trip.isEmpty()) {
            return state.copy(
                shipping = ShipmentActions.removeShipment(state.shipping, initial.bodyId, initial.padIndex)
            )
        }
        val prepared = if (initial.tripTarget.isEmpty()) initial.copy(tripTarget = trip) else initial
        val fuelTarget = fuelFor(body, pad)
        val cargoRate = cargoRatePerSec(body, pad, state)
        val fuelRate = fuelRatePerSec(body, pad, state)
        val (afterStock, loadedShip) = loadStep(body, prepared, trip, fuelTarget, cargoRate, fuelRate, deltaSec)
        val updated = state.withBody(afterStock)
        return if (isReadyToLaunch(loadedShip, trip, fuelTarget)) {
            val (launched, reset) = spawnShuttle(updated, pad, loadedShip, events)
            launched.copy(shipping = ShipmentActions.replaceShipment(launched.shipping, reset))
        } else {
            updated.copy(shipping = ShipmentActions.replaceShipment(updated.shipping, loadedShip))
        }
    }
}
