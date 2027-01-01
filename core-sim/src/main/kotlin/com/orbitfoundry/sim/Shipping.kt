package com.orbitfoundry.sim

import kotlin.math.min

/** Launch Pads load player-selected cargo & fuel via conveyors per second, launch when full, and unload at destination. */
object Shipping {
    const val FLIGHT_SEC = 120.0
    const val SMALLEST_LOAD = 1.0
    private const val DEFAULT_LAUNCH_SEC = 60.0
    private const val MAX_LAUNCHES_PER_TICK = 10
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

    /** Exact per-second conveyor intake rates currently flowing into this Launch Pad. */
    fun activeLoadRates(
        body: BodyState,
        pad: Pad,
        state: GameState
    ): Map<ResourceType, Double> {
        if (pad.activeType != ModuleType.LAUNCH_PAD || Weather.isStorm(body, state)) return emptyMap()
        val shipment = shipmentAt(state, body.id, pad.index) ?: return emptyMap()
        if (shipment.isPaused || shipment.manifest.isEmpty()) return emptyMap()
        val rates = mutableMapOf<ResourceType, Double>()
        val fuelNeeded = (fuelFor(body, pad) - shipment.fuelLoaded).coerceAtLeast(0.0)
        if (fuelNeeded > EPS && body.stock(ResourceType.FUEL) > EPS) {
            rates[ResourceType.FUEL] = fuelRatePerSec(body, pad, state)
        }
        val missing =
            shipment.manifest.mapNotNull { (resource, target) ->
                val need = (target - (shipment.loaded[resource] ?: 0.0)).coerceAtLeast(0.0)
                if (need > EPS && body.stock(resource) > EPS) resource to need else null
            }
        val missingTotal = missing.sumOf { it.second }
        if (missingTotal > EPS) {
            val totalRate = cargoRatePerSec(body, pad, state)
            for ((resource, need) in missing) {
                val share = totalRate * (need / missingTotal)
                rates[resource] = (rates[resource] ?: 0.0) + share
            }
        }
        return rates
    }

    /** Conveyor outflow rates for ships landing or waiting to unload on this world's Launch Pads. */
    fun activeUnloadRates(
        body: BodyState,
        state: GameState
    ): Map<Int, Map<ResourceType, Double>> {
        val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }
        if (pads.isEmpty() || Weather.isStorm(body, state)) return emptyMap()
        val result = mutableMapOf<Int, MutableMap<ResourceType, Double>>()
        val arriving = state.shuttles.filter { it.target == body.id && it.remainingSec <= UNLOAD_DISPLAY_SEC }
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
        val landed = land(state, deltaSec, events)
        return loadAndLaunch(landed, deltaSec, events) to events
    }

    /** A ship unloads what there is room for and waits with the rest, so nothing is ever lost. */
    private fun land(
        state: GameState,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (state.shuttles.isEmpty()) return state
        var current = state
        val flying =
            state.shuttles.mapNotNull { shuttle ->
                val moved = shuttle.copy(remainingSec = (shuttle.remainingSec - deltaSec).coerceAtLeast(0.0))
                if (moved.remainingSec > 0.0) return@mapNotNull moved
                val target = current.body(moved.target)
                if (Weather.isStorm(target, state)) return@mapNotNull moved
                val (updatedBody, leftover) = unloadInto(target, moved.effectiveCargo)
                current = current.withBody(updatedBody)
                if (leftover.isEmpty()) {
                    events.add(SimEmittedEvent.ShuttleDelivered(moved))
                    null
                } else {
                    moved.copy(cargo = leftover, resource = null, amount = 0.0)
                }
            }
        return current.copy(shuttles = flying)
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
            current = advancePad(current, pad, initial, deltaSec, events)
        }
        return current
    }

    private fun advancePad(
        state: GameState,
        pad: Pad,
        initial: PadShipment,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        var current = state
        var shipment = initial
        var timeLeft = deltaSec
        var launches = 0
        while (timeLeft > EPS && launches < MAX_LAUNCHES_PER_TICK) {
            val body = current.body(shipment.bodyId)
            val fuelTarget = fuelFor(body, pad)
            val cargoRate = cargoRatePerSec(body, pad, current)
            val fuelRate = fuelRatePerSec(body, pad, current)
            val (afterStock, loadedShip, usedSec) = loadStep(body, shipment, fuelTarget, cargoRate, fuelRate, timeLeft)
            current = current.withBody(afterStock)
            shipment = loadedShip
            if (isReadyToLaunch(shipment, fuelTarget)) {
                val (launchedState, resetShipment) = spawnShuttle(current, shipment, events)
                current = launchedState
                shipment = resetShipment
                launches += 1
                timeLeft -= usedSec
            } else {
                break
            }
        }
        return current.copy(shipping = ShipmentActions.replaceShipment(current.shipping, shipment))
    }
}

private const val SHIPPING_EPS = 1e-6

private fun activePadFor(
    state: GameState,
    shipment: PadShipment
): Pad? {
    val body = state.bodies[shipment.bodyId] ?: return null
    val pad = body.pads.getOrNull(shipment.padIndex) ?: return null
    val target = state.bodies[shipment.target] ?: return null
    val ready =
        body.unlocked &&
            target.unlocked &&
            pad.activeType == ModuleType.LAUNCH_PAD &&
            !shipment.isPaused &&
            shipment.manifest.isNotEmpty() &&
            !Weather.isStorm(body, state)
    return pad.takeIf { ready }
}

private fun unloadInto(
    target: BodyState,
    cargo: Map<ResourceType, Double>
): Pair<BodyState, Map<ResourceType, Double>> {
    val stock = target.stockpiles.toMutableMap()
    val leftover = mutableMapOf<ResourceType, Double>()
    for ((resource, amount) in cargo) {
        if (amount <= SHIPPING_EPS) continue
        val have = stock[resource] ?: 0.0
        val room = (CommonSilo.spaceFor(target.silo, resource) - have).coerceAtLeast(0.0)
        val unloaded = min(room, amount)
        stock[resource] = have + unloaded
        val remain = amount - unloaded
        if (remain > SHIPPING_EPS) leftover[resource] = remain
    }
    return target.copy(stockpiles = stock) to leftover
}

private fun loadStep(
    body: BodyState,
    shipment: PadShipment,
    fuelTarget: Double,
    cargoRate: Double,
    fuelRate: Double,
    deltaSec: Double
): Triple<BodyState, PadShipment, Double> {
    val stock = body.stockpiles.toMutableMap()
    val fuelNeed = (fuelTarget - shipment.fuelLoaded).coerceAtLeast(0.0)
    val fuelAvail = stock[ResourceType.FUEL] ?: 0.0
    val fuelTake = minOf(fuelNeed, fuelRate * deltaSec, fuelAvail)
    if (fuelTake > SHIPPING_EPS) stock[ResourceType.FUEL] = (fuelAvail - fuelTake).coerceAtLeast(0.0)
    val fuelTime = if (fuelRate > SHIPPING_EPS) fuelTake / fuelRate else 0.0

    val loaded = shipment.loaded.toMutableMap()
    val missing =
        shipment.manifest.mapNotNull { (resource, target) ->
            val need = (target - (loaded[resource] ?: 0.0)).coerceAtLeast(0.0)
            if (need > SHIPPING_EPS) resource to need else null
        }
    val missingTotal = missing.sumOf { it.second }
    val maxCargo = cargoRate * deltaSec
    var cargoTaken = 0.0
    if (missingTotal > SHIPPING_EPS && maxCargo > SHIPPING_EPS) {
        for ((resource, need) in missing) {
            val avail = stock[resource] ?: 0.0
            val allowance = maxCargo * (need / missingTotal)
            val take = minOf(need, allowance, avail)
            if (take > SHIPPING_EPS) {
                stock[resource] = (avail - take).coerceAtLeast(0.0)
                loaded[resource] = (loaded[resource] ?: 0.0) + take
                cargoTaken += take
            }
        }
    }
    val cargoTime = if (cargoRate > SHIPPING_EPS) cargoTaken / cargoRate else 0.0
    val usedSec = maxOf(fuelTime, cargoTime).coerceAtMost(deltaSec)
    val updated = shipment.copy(loaded = loaded, fuelLoaded = shipment.fuelLoaded + fuelTake)
    return Triple(body.copy(stockpiles = stock), updated, usedSec)
}

private fun isReadyToLaunch(
    shipment: PadShipment,
    fuelTarget: Double
): Boolean {
    if (shipment.fuelLoaded + SHIPPING_EPS < fuelTarget) return false
    return shipment.manifest.all { (resource, target) -> (shipment.loaded[resource] ?: 0.0) + SHIPPING_EPS >= target }
}

private fun spawnShuttle(
    state: GameState,
    shipment: PadShipment,
    events: MutableList<SimEmittedEvent>
): Pair<GameState, PadShipment> {
    val shuttle =
        ShuttleInFlight(
            id = "shuttle_${state.nextShuttleSeq}",
            source = shipment.bodyId,
            target = shipment.target,
            cargo = shipment.loaded.filterValues { it > SHIPPING_EPS },
            totalSec = Shipping.FLIGHT_SEC,
            remainingSec = Shipping.FLIGHT_SEC,
            padIndex = shipment.padIndex
        )
    events.add(SimEmittedEvent.ShuttleLaunched(shuttle))
    val reset = shipment.copy(loaded = emptyMap(), fuelLoaded = 0.0)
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
