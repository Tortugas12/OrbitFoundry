package com.orbitfoundry.sim

import kotlin.math.min

/** Launch Pads load mission cargo & fuel via conveyors while docked, fly round trips, and stop when done. */
object Shipping {
    const val SMALLEST_LOAD = 1.0
    private const val DEFAULT_LAUNCH_SEC = 60.0
    private const val EPS = 1e-6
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
        if (pad.activeType != ModuleType.LAUNCH_PAD || Weather.isStorm(body, state)) return emptyMap()
        if (MissionPlanner.activeShuttleFor(state, body.id, pad.index) != null) return emptyMap()
        val shipment = shipmentAt(state, body.id, pad.index) ?: return emptyMap()
        if (shipment.isPaused || shipment.isCancelling) return emptyMap()
        val trip = currentTripOf(shipment, cargoOf(body, pad))
        if (trip.isEmpty()) return emptyMap()
        val rates = mutableMapOf<ResourceType, Double>()
        val fuelNeeded = (fuelFor(body, pad) - shipment.fuelLoaded).coerceAtLeast(0.0)
        if (fuelNeeded > EPS && body.stock(ResourceType.FUEL) > EPS) {
            rates[ResourceType.FUEL] = fuelRatePerSec(body, pad, state)
        }
        val missing =
            trip.mapNotNull { (resource, target) ->
                val need = (target - (shipment.loaded[resource] ?: 0.0)).coerceAtLeast(0.0)
                if (need > EPS && body.stock(resource) > EPS) resource to need else null
            }
        val missingTotal = missing.sumOf { it.second }
        if (missingTotal > EPS) {
            val totalRate = cargoRatePerSec(body, pad, state)
            for ((resource, need) in missing) {
                rates[resource] = (rates[resource] ?: 0.0) + totalRate * (need / missingTotal)
            }
        }
        return rates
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
        val afterFlights = advanceFlights(state, deltaSec, events)
        return loadAndLaunch(afterFlights, deltaSec, events) to events
    }

    /** Advances outbound & returning ships. Outbound ships unload then return home; returning ships dock at home. */
    private fun advanceFlights(
        state: GameState,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (state.shuttles.isEmpty()) return state
        var current = state
        val remaining = mutableListOf<ShuttleInFlight>()
        for (shuttle in state.shuttles) {
            val moved = shuttle.copy(remainingSec = (shuttle.remainingSec - deltaSec).coerceAtLeast(0.0))
            if (moved.remainingSec > 0.0) {
                remaining += moved
            } else if (moved.isReturning) {
                current = finishReturn(current, moved, remaining)
            } else {
                current = finishOutbound(current, moved, events, remaining)
            }
        }
        return current.copy(shuttles = remaining)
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

private const val SHIPPING_EPS = 1e-6

private fun currentTripOf(
    shipment: PadShipment,
    capacity: Double
): Map<ResourceType, Double> =
    if (shipment.tripTarget.isNotEmpty()) {
        shipment.tripTarget
    } else {
        MissionPlanner.nextTripTarget(shipment.manifest, shipment.delivered, capacity)
    }

private fun finishOutbound(
    state: GameState,
    moved: ShuttleInFlight,
    events: MutableList<SimEmittedEvent>,
    remaining: MutableList<ShuttleInFlight>
): GameState {
    val target = state.body(moved.target)
    if (Weather.isStorm(target, state)) {
        remaining += moved
        return state
    }
    val (updatedBody, deliveredNow, leftover) = unloadInto(target, moved.effectiveCargo)
    var current = state.withBody(updatedBody)
    val padIndex = moved.padIndex
    if (padIndex != null && deliveredNow.isNotEmpty()) {
        val mission = Shipping.shipmentAt(current, moved.source, padIndex)
        if (mission != null) {
            val updatedMission = mission.copy(delivered = ActionProcessor.addMaps(mission.delivered, deliveredNow))
            current = current.copy(shipping = ShipmentActions.replaceShipment(current.shipping, updatedMission))
        }
    }
    if (leftover.isEmpty()) {
        events.add(SimEmittedEvent.ShuttleDelivered(moved))
        if (padIndex != null) {
            remaining +=
                moved.copy(
                    cargo = emptyMap(),
                    remainingSec = moved.totalSec,
                    isReturning = true,
                    resource = null,
                    amount = 0.0
                )
        }
    } else {
        remaining += moved.copy(cargo = leftover, resource = null, amount = 0.0)
    }
    return current
}

private fun finishReturn(
    state: GameState,
    moved: ShuttleInFlight,
    remaining: MutableList<ShuttleInFlight>
): GameState {
    val home = state.body(moved.source)
    if (Weather.isStorm(home, state)) {
        remaining += moved
        return state
    }
    val padIndex = moved.padIndex ?: return state
    val mission = Shipping.shipmentAt(state, moved.source, padIndex) ?: return state
    val pad = home.pads.getOrNull(padIndex)
    val nextTrip =
        if (mission.isCancelling || pad == null || pad.activeType != ModuleType.LAUNCH_PAD) {
            emptyMap()
        } else {
            MissionPlanner.nextTripTarget(mission.manifest, mission.delivered, Shipping.cargoOf(home, pad))
        }
    val updatedShipping =
        if (nextTrip.isEmpty()) {
            ShipmentActions.removeShipment(state.shipping, moved.source, padIndex)
        } else {
            ShipmentActions.replaceShipment(state.shipping, mission.copy(tripTarget = nextTrip))
        }
    return state.copy(shipping = updatedShipping)
}

private fun activePadFor(
    state: GameState,
    shipment: PadShipment
): Pad? {
    if (MissionPlanner.activeShuttleFor(state, shipment.bodyId, shipment.padIndex) != null) return null
    val body = state.bodies[shipment.bodyId] ?: return null
    val pad = body.pads.getOrNull(shipment.padIndex) ?: return null
    val target = state.bodies[shipment.target] ?: return null
    val ready =
        body.unlocked &&
            target.unlocked &&
            pad.activeType == ModuleType.LAUNCH_PAD &&
            !shipment.isPaused &&
            !shipment.isCancelling &&
            shipment.manifest.isNotEmpty() &&
            !Weather.isStorm(body, state)
    return pad.takeIf { ready }
}

private fun unloadInto(
    target: BodyState,
    cargo: Map<ResourceType, Double>
): Triple<BodyState, Map<ResourceType, Double>, Map<ResourceType, Double>> {
    val stock = target.stockpiles.toMutableMap()
    val delivered = mutableMapOf<ResourceType, Double>()
    val leftover = mutableMapOf<ResourceType, Double>()
    for ((resource, amount) in cargo) {
        if (amount <= SHIPPING_EPS) continue
        val have = stock[resource] ?: 0.0
        val room = (CommonSilo.spaceFor(target.silo, resource) - have).coerceAtLeast(0.0)
        val unloaded = min(room, amount)
        stock[resource] = have + unloaded
        if (unloaded > SHIPPING_EPS) delivered[resource] = unloaded
        val remain = amount - unloaded
        if (remain > SHIPPING_EPS) leftover[resource] = remain
    }
    return Triple(target.copy(stockpiles = stock), delivered, leftover)
}

private fun loadStep(
    body: BodyState,
    shipment: PadShipment,
    trip: Map<ResourceType, Double>,
    fuelTarget: Double,
    cargoRate: Double,
    fuelRate: Double,
    deltaSec: Double
): Pair<BodyState, PadShipment> {
    val stock = body.stockpiles.toMutableMap()
    val fuelNeed = (fuelTarget - shipment.fuelLoaded).coerceAtLeast(0.0)
    val fuelAvail = stock[ResourceType.FUEL] ?: 0.0
    val fuelTake = minOf(fuelNeed, fuelRate * deltaSec, fuelAvail)
    if (fuelTake > SHIPPING_EPS) stock[ResourceType.FUEL] = (fuelAvail - fuelTake).coerceAtLeast(0.0)

    val loaded = shipment.loaded.toMutableMap()
    val missing =
        trip.mapNotNull { (resource, target) ->
            val need = (target - (loaded[resource] ?: 0.0)).coerceAtLeast(0.0)
            if (need > SHIPPING_EPS) resource to need else null
        }
    val missingTotal = missing.sumOf { it.second }
    val maxCargo = cargoRate * deltaSec
    if (missingTotal > SHIPPING_EPS && maxCargo > SHIPPING_EPS) {
        for ((resource, need) in missing) {
            val avail = stock[resource] ?: 0.0
            val allowance = maxCargo * (need / missingTotal)
            val take = minOf(need, allowance, avail)
            if (take > SHIPPING_EPS) {
                stock[resource] = (avail - take).coerceAtLeast(0.0)
                loaded[resource] = (loaded[resource] ?: 0.0) + take
            }
        }
    }
    val updated = shipment.copy(loaded = loaded, fuelLoaded = shipment.fuelLoaded + fuelTake)
    return body.copy(stockpiles = stock) to updated
}

private fun isReadyToLaunch(
    shipment: PadShipment,
    trip: Map<ResourceType, Double>,
    fuelTarget: Double
): Boolean {
    if (shipment.fuelLoaded + SHIPPING_EPS < fuelTarget) return false
    return trip.all { (resource, target) -> (shipment.loaded[resource] ?: 0.0) + SHIPPING_EPS >= target }
}

private fun spawnShuttle(
    state: GameState,
    pad: Pad,
    shipment: PadShipment,
    events: MutableList<SimEmittedEvent>
): Pair<GameState, PadShipment> {
    val flightSec = MissionPlanner.flightTimeSec(shipment.bodyId, shipment.target, pad)
    val shuttle =
        ShuttleInFlight(
            id = "shuttle_${state.nextShuttleSeq}",
            source = shipment.bodyId,
            target = shipment.target,
            cargo = shipment.loaded.filterValues { it > SHIPPING_EPS },
            totalSec = flightSec,
            remainingSec = flightSec,
            padIndex = shipment.padIndex
        )
    events.add(SimEmittedEvent.ShuttleLaunched(shuttle))
    val reset = shipment.copy(tripTarget = emptyMap(), loaded = emptyMap(), fuelLoaded = 0.0)
    return state.copy(shuttles = state.shuttles + shuttle, nextShuttleSeq = state.nextShuttleSeq + 1L) to reset
}

private fun padThrottle(
    body: BodyState,
    pad: Pad,
    state: GameState
): Double {
    val budget = ThrottleCalculator.computeBodyBudget(body, state)
    return Districts.districtOf(body.id, pad.index)?.let { budget.throttleFor(it) } ?: 1.0
}

private fun shuttleNumber(id: String): Int = id.substringAfterLast('_').toIntOrNull() ?: 0

private fun addUnloadFlows(
    body: BodyState,
    shuttle: ShuttleInFlight,
    rate: Double,
    flows: MutableMap<ResourceType, Double>
) {
    val cargo = shuttle.effectiveCargo
    val total = cargo.values.sum()
    if (total <= SHIPPING_EPS || rate <= SHIPPING_EPS) return
    for ((resource, amount) in cargo) {
        val room = (CommonSilo.spaceFor(body.silo, resource) - body.stock(resource)).coerceAtLeast(0.0)
        if (room > SHIPPING_EPS || shuttle.remainingSec > 0.0) {
            flows[resource] = (flows[resource] ?: 0.0) + rate * (amount / total)
        }
    }
}
