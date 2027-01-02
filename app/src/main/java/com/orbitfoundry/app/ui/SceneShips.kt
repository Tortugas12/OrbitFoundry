package com.orbitfoundry.app.ui

import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.scene.CargoFlight
import com.orbitfoundry.ui.scene.ShipView

/** Parked/loading ships on Launch Pads, ships taking off, arriving outbound ships, and returning ships landing home. */
internal fun shipsNear(
    body: BodyState,
    state: GameState
): List<ShipView> {
    val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }.map { it.index }
    val awayPads = state.shuttles.filter { it.source == body.id }.mapNotNull { it.padIndex }.toSet()
    val flying =
        state.shuttles.mapIndexedNotNull { nth, shuttle ->
            flyingShipView(body, shuttle, nth, pads, awayPads)
        }
    return dockedShips(body, state, pads, awayPads) + flying
}

private fun flyingShipView(
    body: BodyState,
    shuttle: ShuttleInFlight,
    nth: Int,
    pads: List<Int>,
    awayPads: Set<Int>
): ShipView? {
    val isHome = shuttle.source == body.id
    val isLeaving = !shuttle.isReturning && isHome
    val isArrivingDest = !shuttle.isReturning && shuttle.target == body.id
    if (!isHome && !isArrivingDest) return null
    val sec = if (isLeaving) shuttle.totalSec - shuttle.remainingSec else shuttle.remainingSec
    if (sec > CargoFlight.SHOWN_SEC) return null
    val pad = shipPadIndex(shuttle, isHome, isArrivingDest, nth, pads, awayPads)
    val cargo = if (shuttle.isReturning) null else shuttle.primaryResource
    return ShipView(shuttle.id, cargo, shuttle.source, isLeaving, pad, sec.toFloat())
}

private fun shipPadIndex(
    shuttle: ShuttleInFlight,
    isHome: Boolean,
    isArrivingDest: Boolean,
    nth: Int,
    pads: List<Int>,
    awayPads: Set<Int>
): Int? {
    if (isHome) return shuttle.padIndex?.takeIf { it in pads }
    if (!isArrivingDest) return null
    val number = shuttle.id.substringAfterLast('_').toIntOrNull() ?: nth
    return pads.firstOrNull { it in awayPads } ?: pads.getOrNull(number % pads.size.coerceAtLeast(1))
}

private fun dockedShips(
    body: BodyState,
    state: GameState,
    pads: List<Int>,
    awayPads: Set<Int>
): List<ShipView> =
    pads.filter { it !in awayPads }.map { padIndex ->
        val shipment = Shipping.shipmentAt(state, body.id, padIndex)
        val pad = body.pads[padIndex]
        val progress =
            if (shipment != null && !shipment.isCancelling && shipment.manifest.isNotEmpty()) {
                val fuelNeeded = Shipping.fuelFor(body, pad)
                val totalTarget = (shipment.tripTargetTotal + fuelNeeded).coerceAtLeast(1.0)
                ((shipment.loadedTotal + shipment.fuelLoaded) / totalTarget).toFloat().coerceIn(0f, 1f)
            } else {
                null
            }
        val primary =
            shipment?.takeIf { !it.isCancelling }?.let { s ->
                (s.tripTarget.ifEmpty { s.manifest }).maxByOrNull { it.value }?.key
            }
        ShipView(
            id = "docked_${body.id.name}_$padIndex",
            cargo = primary,
            from = body.id,
            isLeaving = false,
            pad = padIndex,
            sec = 0f,
            isDocked = true,
            loadProgress = progress
        )
    }
