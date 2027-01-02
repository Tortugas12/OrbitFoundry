package com.orbitfoundry.app.ui

import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.LandingPads
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.scene.CargoFlight
import com.orbitfoundry.ui.scene.ShipView

/**
 * Ships visible on [body]:
 * - Docked/loading ships on home Launch Pads (with X / Y progress)
 * - Outbound liftoffs & returning landings at home Launch Pads
 * - Arriving landings, docked/unloading ships (with X / Y & Silo full warning), and return liftoffs at Landing Pad
 */
internal fun shipsNear(
    body: BodyState,
    state: GameState,
    siloFullText: String = ""
): List<ShipView> {
    val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }.map { it.index }
    val awayPads = state.shuttles.filter { it.source == body.id }.mapNotNull { it.padIndex }.toSet()
    val mode = state.settings.numberFormatMode
    val flying = state.shuttles.mapNotNull { shuttle -> activeShipView(body, state, shuttle, pads, mode, siloFullText) }
    return dockedLaunchShips(body, state, pads, awayPads, mode) + flying
}

private fun activeShipView(
    body: BodyState,
    state: GameState,
    shuttle: ShuttleInFlight,
    pads: List<Int>,
    mode: NumberFormatMode,
    siloFullText: String
): ShipView? {
    if (shuttle.isUnloading && shuttle.target == body.id) {
        return unloadingShipView(body, shuttle, mode, siloFullText)
    }
    if (shuttle.source == body.id) {
        return homePadFlightView(shuttle, pads)
    }
    if (shuttle.target == body.id) {
        return landingPadFlightView(state, shuttle)
    }
    return null
}

private fun unloadingShipView(
    body: BodyState,
    shuttle: ShuttleInFlight,
    mode: NumberFormatMode,
    siloFullText: String
): ShipView {
    val total = shuttle.unloadTotal.coerceAtLeast(1.0)
    val unloaded = (total - shuttle.totalCargo).coerceIn(0.0, total)
    val progress = (unloaded / total).toFloat().coerceIn(0f, 1f)
    val blocked = LandingPads.blockedResources(body, shuttle).isNotEmpty()
    val label = "${NumberFormatter.format(unloaded, mode)} / ${NumberFormatter.format(total, mode)}"
    return ShipView(
        id = shuttle.id,
        cargo = shuttle.primaryResource,
        from = shuttle.source,
        isLeaving = false,
        pad = null,
        sec = 0f,
        isDocked = true,
        loadProgress = progress,
        atLandingPad = true,
        progressLabel = label,
        isBlocked = blocked,
        blockedText = siloFullText.takeIf { blocked }
    )
}

private fun homePadFlightView(
    shuttle: ShuttleInFlight,
    pads: List<Int>
): ShipView? {
    val isLeaving = !shuttle.isReturning && !shuttle.isUnloading
    val sec = if (isLeaving) shuttle.totalSec - shuttle.remainingSec else shuttle.remainingSec
    if (shuttle.isUnloading || sec > CargoFlight.SHOWN_SEC) return null
    val pad = shuttle.padIndex?.takeIf { it in pads } ?: return null
    val cargo = if (shuttle.isReturning) null else shuttle.primaryResource
    return ShipView(shuttle.id, cargo, shuttle.source, isLeaving, pad, sec.toFloat())
}

private fun landingPadFlightView(
    state: GameState,
    shuttle: ShuttleInFlight
): ShipView? =
    when {
        shuttle.isReturning -> {
            val elapsed = shuttle.totalSec - shuttle.remainingSec
            if (elapsed <= CargoFlight.SHOWN_SEC) {
                ShipView(
                    id = "${shuttle.id}_depart",
                    cargo = null,
                    from = shuttle.source,
                    isLeaving = true,
                    pad = null,
                    sec = elapsed.toFloat(),
                    atLandingPad = true
                )
            } else {
                null
            }
        }
        shuttle.remainingSec > 0.0 &&
            shuttle.remainingSec <= CargoFlight.SHOWN_SEC &&
            LandingPads.dockedShuttle(state, shuttle.target) == null ->
            ShipView(
                id = shuttle.id,
                cargo = shuttle.primaryResource,
                from = shuttle.source,
                isLeaving = false,
                pad = null,
                sec = shuttle.remainingSec.toFloat(),
                atLandingPad = true
            )
        else -> null
    }

private fun dockedLaunchShips(
    body: BodyState,
    state: GameState,
    pads: List<Int>,
    awayPads: Set<Int>,
    mode: NumberFormatMode
): List<ShipView> =
    pads.filter { it !in awayPads }.map { padIndex ->
        val shipment = Shipping.shipmentAt(state, body.id, padIndex)
        val pad = body.pads[padIndex]
        val active = shipment != null && !shipment.isCancelling && shipment.manifest.isNotEmpty()
        val progress =
            if (active) {
                val fuelNeeded = Shipping.fuelFor(body, pad)
                val totalTarget = (shipment!!.tripTargetTotal + fuelNeeded).coerceAtLeast(1.0)
                ((shipment.loadedTotal + shipment.fuelLoaded) / totalTarget).toFloat().coerceIn(0f, 1f)
            } else {
                null
            }
        val label =
            if (active) {
                "${NumberFormatter.format(shipment!!.loadedTotal, mode)} / " +
                    NumberFormatter.format(shipment.tripTargetTotal, mode)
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
            loadProgress = progress,
            progressLabel = label
        )
    }

internal fun rocksOf(
    body: BodyState,
    state: GameState
): Map<Int, com.orbitfoundry.ui.scene.RockView> =
    body.pads
        .filter { body.isPadOpen(it.index) }
        .mapNotNull { pad ->
            com.orbitfoundry.sim.Deposits.rockAt(body, pad.index)?.let { rock ->
                val arrival = com.orbitfoundry.sim.Deposits.arrival(body, state, pad.index)?.toFloat()
                val isMiner = com.orbitfoundry.sim.Deposits.isMiner(pad.activeType)
                pad.index to com.orbitfoundry.ui.scene.RockView(rock.left.toFloat(), isMiner, arrival)
            }
        }.toMap()
