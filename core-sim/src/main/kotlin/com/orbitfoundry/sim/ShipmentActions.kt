package com.orbitfoundry.sim

import kotlin.math.min

/** Player actions and building-lifecycle hooks for Launch Pad supply missions. */
object ShipmentActions {
    private const val EPS = 1e-6

    fun configure(
        state: GameState,
        event: SimInputEvent.ConfigureShipment,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val source = state.body(event.bodyId)
        val pad = source.pads.getOrNull(event.padIndex)
        val target = state.bodies[event.target]
        val rejection = validationError(state, source, pad, target, event.toDysonStation, event.manifest)
        if (rejection != null) {
            events.add(SimEmittedEvent.ActionRejected(rejection))
            return state
        }
        if (MissionPlanner.activeShuttleFor(state, event.bodyId, event.padIndex) != null) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INVALID_PAD))
            return state
        }
        val validPad = checkNotNull(pad)
        val cleaned = event.manifest.filterValues { it > EPS }
        if (cleaned.isEmpty()) return clear(state, event.bodyId, event.padIndex)
        val capacity = Shipping.cargoOf(source, validPad, state)
        val firstTrip = MissionPlanner.nextTripTarget(cleaned, emptyMap(), capacity)
        val previous = Shipping.shipmentAt(state, event.bodyId, event.padIndex)
        val (keptLoaded, keptFuel, refunded) =
            reconcileLoaded(previous, event.target, event.toDysonStation, firstTrip)
        val updatedBody =
            if (refunded.isEmpty()) {
                source
            } else {
                source.copy(stockpiles = ActionProcessor.addMaps(source.stockpiles, refunded))
            }
        val shipment =
            PadShipment(
                bodyId = event.bodyId,
                padIndex = event.padIndex,
                target = event.target,
                manifest = cleaned,
                delivered = emptyMap(),
                tripTarget = firstTrip,
                loaded = keptLoaded,
                fuelLoaded = keptFuel,
                isPaused = false,
                isCancelling = false,
                toDysonStation = event.toDysonStation
            )
        return state
            .withBody(updatedBody)
            .copy(shipping = replaceShipment(state.shipping, shipment))
    }

    /**
     * Cancels a mission: refunds any cargo & fuel currently loaded on the pad back to the silo.
     * If its ship is already in flight, marks the mission as cancelling so the ship finishes delivery & returns home.
     */
    fun clear(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int
    ): GameState {
        val previous = Shipping.shipmentAt(state, bodyId, padIndex) ?: return state
        val refunded = refundOf(previous)
        val source = state.body(bodyId)
        val updatedBody =
            if (refunded.isEmpty()) {
                source
            } else {
                source.copy(stockpiles = ActionProcessor.addMaps(source.stockpiles, refunded))
            }
        val inFlight = MissionPlanner.activeShuttleFor(state, bodyId, padIndex)
        val updatedShipping =
            if (inFlight != null) {
                replaceShipment(
                    state.shipping,
                    previous.copy(loaded = emptyMap(), fuelLoaded = 0.0, isCancelling = true)
                )
            } else {
                removeShipment(state.shipping, bodyId, padIndex)
            }
        return state.withBody(updatedBody).copy(shipping = updatedShipping)
    }

    fun pause(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int,
        isPaused: Boolean
    ): GameState {
        val previous = Shipping.shipmentAt(state, bodyId, padIndex) ?: return state
        return state.copy(shipping = replaceShipment(state.shipping, previous.copy(isPaused = isPaused)))
    }

    /** Launches the docked ship early if it has any cargo aboard and enough fuel. */
    fun launchNow(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val source = state.body(bodyId)
        val pad = source.pads.getOrNull(padIndex)
        val shipment = Shipping.shipmentAt(state, bodyId, padIndex)
        val shipAway = MissionPlanner.activeShuttleFor(state, bodyId, padIndex) != null
        val padReady = pad != null && pad.activeType == ModuleType.LAUNCH_PAD
        if (!padReady || shipment == null || shipAway) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INVALID_PAD))
            return state
        }
        if (Weather.isStorm(source, state) || shipment.loadedTotal < Shipping.SMALLEST_LOAD) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INSUFFICIENT_RESOURCES))
            return state
        }
        val fuelNeeded = Shipping.fuelFor(source, pad)
        val missingFuel = (fuelNeeded - shipment.fuelLoaded).coerceAtLeast(0.0)
        if (source.stock(ResourceType.FUEL) + EPS < missingFuel) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INSUFFICIENT_RESOURCES))
            return state
        }
        val afterFuel =
            if (missingFuel > EPS) {
                val fuelPrice = mapOf(ResourceType.FUEL to missingFuel)
                source.copy(stockpiles = ActionProcessor.subtractCost(source.stockpiles, fuelPrice))
            } else {
                source
            }
        val flightSec = MissionPlanner.flightTimeSec(bodyId, shipment.target, pad)
        val cargoMap = shipment.loaded.filterValues { it > EPS }
        val shuttle =
            ShuttleInFlight(
                id = "shuttle_${state.nextShuttleSeq}",
                source = bodyId,
                target = shipment.target,
                cargo = cargoMap,
                totalSec = flightSec,
                remainingSec = flightSec,
                padIndex = padIndex,
                initialCargoTotal = cargoMap.values.sum(),
                departedAtSec = state.simTimeSec
            )
        events.add(SimEmittedEvent.ShuttleLaunched(shuttle))
        val reset = shipment.copy(loaded = emptyMap(), fuelLoaded = 0.0)
        return state
            .withBody(afterFuel)
            .copy(
                shipping = replaceShipment(state.shipping, reset),
                shuttles = state.shuttles + shuttle,
                nextShuttleSeq = state.nextShuttleSeq + 1L
            )
    }

    /** Returns any loaded cargo & fuel to the silo when a Launch Pad is dismantled or swapped away. */
    fun onPadRemoved(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int
    ): GameState {
        val previous = Shipping.shipmentAt(state, bodyId, padIndex)
        val source = state.body(bodyId)
        val updatedBody =
            if (previous == null) {
                source
            } else {
                val refunded = refundOf(previous)
                if (refunded.isEmpty()) {
                    source
                } else {
                    source.copy(
                        stockpiles = ActionProcessor.addMaps(source.stockpiles, refunded)
                    )
                }
            }
        val shuttles =
            state.shuttles.mapNotNull { shuttle ->
                when {
                    shuttle.source == bodyId && shuttle.padIndex == padIndex && shuttle.isReturning -> null
                    shuttle.source == bodyId && shuttle.padIndex == padIndex -> shuttle.copy(padIndex = null)
                    else -> shuttle
                }
            }
        return state
            .withBody(updatedBody)
            .copy(shipping = removeShipment(state.shipping, bodyId, padIndex), shuttles = shuttles)
    }

    /** Swaps mission & in-flight ship ownership when a Launch Pad is moved to another pad. */
    fun onPadMoved(
        state: GameState,
        bodyId: BodyId,
        fromPad: Int,
        toPad: Int
    ): GameState {
        val updatedShipments =
            state.shipping.shipments.map { shipment ->
                when {
                    shipment.bodyId != bodyId -> shipment
                    shipment.padIndex == fromPad -> shipment.copy(padIndex = toPad)
                    shipment.padIndex == toPad -> shipment.copy(padIndex = fromPad)
                    else -> shipment
                }
            }
        val updatedShuttles =
            state.shuttles.map { shuttle ->
                when {
                    shuttle.source != bodyId -> shuttle
                    shuttle.padIndex == fromPad -> shuttle.copy(padIndex = toPad)
                    shuttle.padIndex == toPad -> shuttle.copy(padIndex = fromPad)
                    else -> shuttle
                }
            }
        return state.copy(
            shipping = state.shipping.copy(shipments = updatedShipments),
            shuttles = updatedShuttles
        )
    }

    private fun validationError(
        state: GameState,
        source: BodyState,
        pad: Pad?,
        target: BodyState?,
        toDysonStation: Boolean,
        manifest: Map<ResourceType, Double>
    ): RejectionReason? =
        when {
            !source.unlocked -> RejectionReason.BODY_LOCKED
            pad == null || pad.activeType != ModuleType.LAUNCH_PAD -> RejectionReason.INVALID_PAD
            toDysonStation && !state.dysonStation.deployed -> RejectionReason.BODY_LOCKED
            !toDysonStation && (target == null || !target.unlocked || target.id == source.id) ->
                RejectionReason.BODY_LOCKED
            manifest.values.any { !it.isFinite() || it < 0.0 } -> RejectionReason.INVALID_SPLIT
            else -> null
        }

    private fun reconcileLoaded(
        previous: PadShipment?,
        newTarget: BodyId,
        newToStation: Boolean,
        newTripTarget: Map<ResourceType, Double>
    ): Triple<Map<ResourceType, Double>, Double, Map<ResourceType, Double>> {
        if (previous == null) return Triple(emptyMap(), 0.0, emptyMap())
        val sameRoute = previous.toDysonStation == newToStation && (newToStation || previous.target == newTarget)
        if (!sameRoute) return Triple(emptyMap(), 0.0, refundOf(previous))
        val kept = mutableMapOf<ResourceType, Double>()
        val refunded = mutableMapOf<ResourceType, Double>()
        for ((resource, amount) in previous.loaded) {
            if (amount <= EPS) continue
            val keep = min(amount, newTripTarget[resource] ?: 0.0)
            if (keep > EPS) kept[resource] = keep
            if (amount - keep > EPS) refunded[resource] = (refunded[resource] ?: 0.0) + (amount - keep)
        }
        return Triple(kept, previous.fuelLoaded, refunded)
    }

    private fun refundOf(shipment: PadShipment): Map<ResourceType, Double> {
        val back = shipment.loaded.filterValues { it > EPS }.toMutableMap()
        if (shipment.fuelLoaded > EPS) {
            back[ResourceType.FUEL] = (back[ResourceType.FUEL] ?: 0.0) + shipment.fuelLoaded
        }
        return back
    }

    internal fun replaceShipment(
        shipping: ShippingState,
        shipment: PadShipment
    ): ShippingState {
        val others = shipping.shipments.filterNot { it.bodyId == shipment.bodyId && it.padIndex == shipment.padIndex }
        return shipping.copy(shipments = others + shipment)
    }

    internal fun removeShipment(
        shipping: ShippingState,
        bodyId: BodyId,
        padIndex: Int
    ): ShippingState =
        shipping.copy(shipments = shipping.shipments.filterNot { it.bodyId == bodyId && it.padIndex == padIndex })
}
