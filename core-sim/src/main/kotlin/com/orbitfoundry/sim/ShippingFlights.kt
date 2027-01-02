package com.orbitfoundry.sim

import kotlin.math.min

internal const val SHIPPING_EPS = 1e-6
internal const val DEFAULT_UNLOAD_SEC = 60.0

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
    val occupiedBerths = state.shuttles.filter { it.isUnloading && !it.toDysonStation }.map { it.target }.toMutableSet()
    var stationBerths = state.shuttles.count { it.isUnloading && it.toDysonStation }
    for (shuttle in state.shuttles) {
        if (shuttle.isUnloading) {
            val (next, freedStation) = advanceUnloading(current, shuttle, deltaSec, events, remaining, occupiedBerths)
            current = next
            if (freedStation) stationBerths = (stationBerths - 1).coerceAtLeast(0)
            continue
        }
        val unloadSec = (deltaSec - shuttle.remainingSec).coerceAtLeast(0.0)
        val moved = shuttle.copy(remainingSec = (shuttle.remainingSec - deltaSec).coerceAtLeast(0.0))
        if (moved.remainingSec > 0.0) {
            remaining += moved
        } else if (moved.isReturning) {
            current = finishReturn(current, moved, remaining)
        } else {
            val (next, deltaBerths) =
                tryDockOrWait(current, moved, unloadSec, events, remaining, occupiedBerths, stationBerths)
            current = next
            stationBerths += deltaBerths
        }
    }
    return current.copy(shuttles = remaining)
}

internal fun unloadRatePerSec(
    target: BodyState,
    shuttle: ShuttleInFlight,
    state: GameState
): Double {
    val budget = ThrottleCalculator.computeBodyBudget(target, state)
    val total = shuttle.unloadTotal.coerceAtLeast(1.0)
    return (total / DEFAULT_UNLOAD_SEC) * budget.powerRatio
}

internal fun blockedResourcesFor(
    target: BodyState,
    shuttle: ShuttleInFlight
): List<ResourceType> =
    shuttle.effectiveCargo.entries
        .filter { (res, amount) ->
            amount > SHIPPING_EPS &&
                (CommonSilo.spaceFor(target.silo, res) - target.stock(res)) <= SHIPPING_EPS
        }.map { it.key }

internal fun activePadFor(
    state: GameState,
    shipment: PadShipment
): Pad? {
    val body = state.bodies[shipment.bodyId]
    val targetReady =
        if (shipment.toDysonStation) {
            state.dysonStation.deployed
        } else {
            state.bodies[shipment.target]?.unlocked == true
        }
    val pad = body?.pads?.getOrNull(shipment.padIndex)
    val shipAway = MissionPlanner.activeShuttleFor(state, shipment.bodyId, shipment.padIndex) != null
    val ready =
        !shipAway && body != null && targetReady && pad != null && body.unlocked &&
            pad.activeType == ModuleType.LAUNCH_PAD && !shipment.isPaused &&
            !shipment.isCancelling && shipment.manifest.isNotEmpty() && !Weather.isStorm(body, state)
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
    val flightSec =
        MissionPlanner.flightTimeSec(shipment.bodyId, shipment.target, pad, state, shipment.toDysonStation)
    val cargoMap = shipment.loaded.filterValues { it > SHIPPING_EPS }
    val shuttle =
        ShuttleInFlight(
            id = "shuttle_${state.nextShuttleSeq}",
            source = shipment.bodyId,
            target = shipment.target,
            cargo = cargoMap,
            totalSec = flightSec,
            remainingSec = flightSec,
            padIndex = shipment.padIndex,
            initialCargoTotal = cargoMap.values.sum(),
            departedAtSec = state.simTimeSec,
            toDysonStation = shipment.toDysonStation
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

private fun tryDockOrWait(
    state: GameState,
    moved: ShuttleInFlight,
    deltaSec: Double,
    events: MutableList<SimEmittedEvent>,
    remaining: MutableList<ShuttleInFlight>,
    occupiedBerths: MutableSet<BodyId>,
    stationBerths: Int
): Pair<GameState, Int> {
    if (moved.toDysonStation) {
        if (stationBerths >= DysonStation.MAX_DOCKING_BERTHS) {
            remaining += moved
            return state to 0
        }
        val docked = moved.copy(isUnloading = true, remainingSec = 0.0, initialCargoTotal = moved.unloadTotal)
        val (next, freed) = advanceUnloading(state, docked, deltaSec, events, remaining, occupiedBerths)
        return next to (if (freed) 0 else 1)
    }
    val target = state.body(moved.target)
    if (Weather.isStorm(target, state) || moved.target in occupiedBerths) {
        remaining += moved
        return state to 0
    }
    occupiedBerths += moved.target
    val docked = moved.copy(isUnloading = true, remainingSec = 0.0, initialCargoTotal = moved.unloadTotal)
    val (next, _) = advanceUnloading(state, docked, deltaSec, events, remaining, occupiedBerths)
    return next to 0
}

private fun advanceUnloading(
    state: GameState,
    shuttle: ShuttleInFlight,
    deltaSec: Double,
    events: MutableList<SimEmittedEvent>,
    remaining: MutableList<ShuttleInFlight>,
    occupiedBerths: MutableSet<BodyId>
): Pair<GameState, Boolean> {
    val (afterCargo, deliveredNow, leftover) =
        if (shuttle.toDysonStation) {
            val maxUnload = DysonStation.unloadRatePerSec(shuttle, state) * deltaSec
            val (ns, del, left) = DysonStation.unloadToVault(state.dysonStation, shuttle.effectiveCargo, maxUnload)
            Triple(state.copy(dysonStation = ns), del, left)
        } else {
            val target = state.body(shuttle.target)
            val maxUnload = unloadRatePerSec(target, shuttle, state) * deltaSec
            val (nb, del, left) = unloadTimed(target, shuttle.effectiveCargo, maxUnload)
            Triple(state.withBody(nb), del, left)
        }
    var current = afterCargo
    val padIndex = shuttle.padIndex
    if (padIndex != null && deliveredNow.isNotEmpty()) {
        Shipping.shipmentAt(current, shuttle.source, padIndex)?.let { mission ->
            val updated = mission.copy(delivered = ActionProcessor.addMaps(mission.delivered, deliveredNow))
            current = current.copy(shipping = ShipmentActions.replaceShipment(current.shipping, updated))
        }
    }
    if (leftover.isEmpty()) {
        if (!shuttle.toDysonStation) occupiedBerths.remove(shuttle.target)
        events.add(SimEmittedEvent.ShuttleDelivered(shuttle))
        if (padIndex != null) {
            remaining +=
                shuttle.copy(
                    cargo = emptyMap(), remainingSec = shuttle.totalSec, isReturning = true,
                    isUnloading = false, departedAtSec = current.simTimeSec,
                    resource = shuttle.primaryResource, amount = 0.0
                )
        }
        return current to shuttle.toDysonStation
    }
    remaining += shuttle.copy(cargo = leftover, isUnloading = true, resource = null, amount = 0.0)
    return current to false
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
            MissionPlanner.nextTripTarget(mission.manifest, mission.delivered, Shipping.cargoOf(home, pad, state))
        }
    val updated =
        if (nextTrip.isEmpty()) {
            ShipmentActions.removeShipment(state.shipping, moved.source, padIndex)
        } else {
            ShipmentActions.replaceShipment(state.shipping, mission.copy(tripTarget = nextTrip))
        }
    return state.copy(shipping = updated)
}

private fun unloadTimed(
    target: BodyState,
    cargo: Map<ResourceType, Double>,
    maxUnload: Double
): Triple<BodyState, Map<ResourceType, Double>, Map<ResourceType, Double>> {
    val stock = target.stockpiles.toMutableMap()
    val delivered = mutableMapOf<ResourceType, Double>()
    val leftover = mutableMapOf<ResourceType, Double>()
    val available =
        cargo.entries.mapNotNull { (res, amount) ->
            val canMove = min((CommonSilo.spaceFor(target.silo, res) - (stock[res] ?: 0.0)).coerceAtLeast(0.0), amount)
            if (canMove > SHIPPING_EPS) res to canMove else null
        }
    val total = available.sumOf { it.second }
    val scale = if (total > maxUnload && total > SHIPPING_EPS) maxUnload / total else 1.0
    val moveByRes = available.associate { (res, canMove) -> res to canMove * scale }
    for ((resource, amount) in cargo) {
        if (amount <= SHIPPING_EPS) continue
        val unloaded = moveByRes[resource] ?: 0.0
        if (unloaded > SHIPPING_EPS) {
            stock[resource] = (stock[resource] ?: 0.0) + unloaded
            delivered[resource] = unloaded
        }
        if (amount - unloaded > SHIPPING_EPS) leftover[resource] = amount - unloaded
    }
    return Triple(target.copy(stockpiles = stock), delivered, leftover)
}
