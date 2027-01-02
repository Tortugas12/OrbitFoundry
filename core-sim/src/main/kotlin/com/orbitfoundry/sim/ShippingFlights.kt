package com.orbitfoundry.sim

import kotlin.math.min

internal const val SHIPPING_EPS = 1e-6

internal fun currentTripOf(
    shipment: PadShipment,
    capacity: Double
): Map<ResourceType, Double> =
    if (shipment.tripTarget.isNotEmpty()) {
        shipment.tripTarget
    } else {
        MissionPlanner.nextTripTarget(shipment.manifest, shipment.delivered, capacity)
    }

internal fun advanceShippingFlights(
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

internal fun activePadFor(
    state: GameState,
    shipment: PadShipment
): Pad? {
    val body = state.bodies[shipment.bodyId]
    val target = state.bodies[shipment.target]
    val pad = body?.pads?.getOrNull(shipment.padIndex)
    val shipAway = MissionPlanner.activeShuttleFor(state, shipment.bodyId, shipment.padIndex) != null
    val ready =
        !shipAway &&
            body != null &&
            target != null &&
            pad != null &&
            body.unlocked &&
            target.unlocked &&
            pad.activeType == ModuleType.LAUNCH_PAD &&
            !shipment.isPaused &&
            !shipment.isCancelling &&
            shipment.manifest.isNotEmpty() &&
            !Weather.isStorm(body, state)
    return if (ready) pad else null
}

internal fun loadStep(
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

internal fun isReadyToLaunch(
    shipment: PadShipment,
    trip: Map<ResourceType, Double>,
    fuelTarget: Double
): Boolean {
    if (shipment.fuelLoaded + SHIPPING_EPS < fuelTarget) return false
    return trip.all { (resource, target) -> (shipment.loaded[resource] ?: 0.0) + SHIPPING_EPS >= target }
}

internal fun spawnShuttle(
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

internal fun padThrottle(
    body: BodyState,
    pad: Pad,
    state: GameState
): Double {
    val budget = ThrottleCalculator.computeBodyBudget(body, state)
    return Districts.districtOf(body.id, pad.index)?.let { budget.throttleFor(it) } ?: 1.0
}

internal fun shuttleNumber(id: String): Int = id.substringAfterLast('_').toIntOrNull() ?: 0

internal fun addUnloadFlows(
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
                    resource = moved.primaryResource,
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
