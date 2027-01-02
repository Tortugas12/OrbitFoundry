package com.orbitfoundry.sim

import kotlin.math.min

/** Player actions and building-lifecycle hooks for Launch Pad shipments. */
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
        val rejection = validationError(source, pad, target, event.manifest)
        if (rejection != null) {
            events.add(SimEmittedEvent.ActionRejected(rejection))
            return state
        }
        val validPad = checkNotNull(pad)
        val capacity = Shipping.cargoOf(source, validPad)
        val cleaned = normalizeManifest(event.manifest, capacity)
        if (cleaned.isEmpty()) return clear(state, event.bodyId, event.padIndex)
        val previous = Shipping.shipmentAt(state, event.bodyId, event.padIndex)
        val (keptLoaded, keptFuel, refunded) = reconcileLoaded(previous, event.target, cleaned)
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
                loaded = keptLoaded,
                fuelLoaded = keptFuel,
                isPaused = false
            )
        return state
            .withBody(updatedBody)
            .copy(shipping = replaceShipment(state.shipping, shipment))
    }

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
        return state
            .withBody(updatedBody)
            .copy(shipping = removeShipment(state.shipping, bodyId, padIndex))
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

    /** Launches the docked ship early if it has any cargo aboard and enough fuel (topping up from stock if needed). */
    fun launchNow(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val source = state.body(bodyId)
        val pad = source.pads.getOrNull(padIndex)
        val shipment = Shipping.shipmentAt(state, bodyId, padIndex)
        if (pad == null || pad.activeType != ModuleType.LAUNCH_PAD || shipment == null) {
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
        val cargo = shipment.loaded.filterValues { it > EPS }
        val shuttle =
            ShuttleInFlight(
                id = "shuttle_${state.nextShuttleSeq}",
                source = bodyId,
                target = shipment.target,
                cargo = cargo,
                totalSec = Shipping.FLIGHT_SEC,
                remainingSec = Shipping.FLIGHT_SEC,
                padIndex = padIndex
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
    ): GameState = clear(state, bodyId, padIndex)

    /** Swaps shipment ownership when a Launch Pad is moved to another pad. */
    fun onPadMoved(
        state: GameState,
        bodyId: BodyId,
        fromPad: Int,
        toPad: Int
    ): GameState {
        val updated =
            state.shipping.shipments.map { shipment ->
                when {
                    shipment.bodyId != bodyId -> shipment
                    shipment.padIndex == fromPad -> shipment.copy(padIndex = toPad)
                    shipment.padIndex == toPad -> shipment.copy(padIndex = fromPad)
                    else -> shipment
                }
            }
        return state.copy(shipping = state.shipping.copy(shipments = updated))
    }

    private fun validationError(
        source: BodyState,
        pad: Pad?,
        target: BodyState?,
        manifest: Map<ResourceType, Double>
    ): RejectionReason? =
        when {
            !source.unlocked -> RejectionReason.BODY_LOCKED
            pad == null || pad.activeType != ModuleType.LAUNCH_PAD -> RejectionReason.INVALID_PAD
            target == null || !target.unlocked || target.id == source.id -> RejectionReason.BODY_LOCKED
            manifest.values.any { !it.isFinite() || it < 0.0 } -> RejectionReason.INVALID_SPLIT
            else -> null
        }

    private fun normalizeManifest(
        manifest: Map<ResourceType, Double>,
        capacity: Double
    ): Map<ResourceType, Double> {
        val positive = manifest.filterValues { it > EPS }
        val total = positive.values.sum()
        if (total <= EPS || capacity <= EPS) return emptyMap()
        val scale = if (total > capacity) capacity / total else 1.0
        return positive.mapValues { (_, amount) -> amount * scale }
    }

    private fun reconcileLoaded(
        previous: PadShipment?,
        newTarget: BodyId,
        newManifest: Map<ResourceType, Double>
    ): Triple<Map<ResourceType, Double>, Double, Map<ResourceType, Double>> {
        if (previous == null) return Triple(emptyMap(), 0.0, emptyMap())
        val kept = mutableMapOf<ResourceType, Double>()
        val refunded = mutableMapOf<ResourceType, Double>()
        for ((resource, amount) in previous.loaded) {
            if (amount <= EPS) continue
            val targetAmount = if (previous.target == newTarget) newManifest[resource] ?: 0.0 else 0.0
            val keep = min(amount, targetAmount)
            val giveBack = amount - keep
            if (keep > EPS) kept[resource] = keep
            if (giveBack > EPS) refunded[resource] = (refunded[resource] ?: 0.0) + giveBack
        }
        val keptFuel = if (previous.target == newTarget) previous.fuelLoaded else 0.0
        val fuelBack = previous.fuelLoaded - keptFuel
        if (fuelBack > EPS) {
            refunded[ResourceType.FUEL] = (refunded[ResourceType.FUEL] ?: 0.0) + fuelBack
        }
        return Triple(kept, keptFuel, refunded)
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

    private fun removeShipment(
        shipping: ShippingState,
        bodyId: BodyId,
        padIndex: Int
    ): ShippingState =
        shipping.copy(shipments = shipping.shipments.filterNot { it.bodyId == bodyId && it.padIndex == padIndex })
}
