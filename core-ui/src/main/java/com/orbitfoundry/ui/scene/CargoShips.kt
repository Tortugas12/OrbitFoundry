package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ResourceType
import kotlin.math.abs

/** A cargo ship that is parked/loading on a pad, has just left this world, or is about to reach it. */
data class ShipView(
    val id: String,
    /** Null when idle on pad or returning empty. */
    val cargo: ResourceType?,
    /** The world that sent it. Each builds ships of its own. */
    val from: BodyId,
    val isLeaving: Boolean,
    /** The Launch Pad it uses. Null where there is none. */
    val pad: Int?,
    /** Since it left, or until it lands. 0 for one that stands there loading or waiting for room in the silo. */
    val sec: Float,
    /** True while docked (idle, loading, or unloading) on a pad. */
    val isDocked: Boolean = false,
    /** 0..1 progress while actively loading or unloading, or null when idle/parked. */
    val loadProgress: Float? = null,
    /** True when positioned on the world's built-in Landing Pad rather than a Launch Pad. */
    val atLandingPad: Boolean = false,
    /** Compact 'X / Y' label shown below the loading/unloading bar, if any. */
    val progressLabel: String? = null,
    /** True when unloading is blocked because the destination silo is full. */
    val isBlocked: Boolean = false,
    /** Short warning badge text (e.g. 'Silo full') shown when [isBlocked] is true. */
    val blockedText: String? = null
)

/** One ship as it is drawn right now. */
data class ShipOnScreen(
    val ship: ShipView,
    val strength: Float = 1f
)

/** Lets the ships move smoothly between two steps of the game. */
class ShipTraffic {
    private val flying = mutableMapOf<String, ShipView>()

    val all: List<ShipOnScreen>
        get() = flying.values.map { ShipOnScreen(it) }

    fun show(ships: List<ShipView>) {
        val shown = ships.associateBy { it.id }
        flying.keys.retainAll(shown.keys)
        for (ship in ships) {
            val before = flying[ship.id]
            val samePhase =
                before != null &&
                    before.isLeaving == ship.isLeaving &&
                    before.atLandingPad == ship.atLandingPad
            val isClose =
                !ship.isDocked &&
                    samePhase &&
                    !before!!.isDocked &&
                    abs(before.sec - ship.sec) < MAX_DRIFT_SEC
            flying[ship.id] = if (isClose) ship.copy(sec = before!!.sec) else ship
        }
    }

    fun advance(seconds: Float) {
        for ((id, ship) in flying.toMap()) {
            if (ship.isDocked) continue
            val passed = if (ship.isLeaving) seconds else -seconds
            flying[id] = ship.copy(sec = (ship.sec + passed).coerceAtLeast(0f))
        }
    }

    private companion object {
        const val MAX_DRIFT_SEC = 2.5f
    }
}

object CargoFlight {
    /** A ship is out of sight this long after it left and before it lands. */
    const val SHOWN_SEC = 8f
    private const val IGNITION_SEC = 1.2f
    private const val SMALLEST_FLAME = 0.02f

    /** 0 on the ground, 1 out of sight. */
    fun rise(ship: ShipView): Float {
        if (ship.isDocked) return 0f
        val sec = if (ship.isLeaving) ship.sec - IGNITION_SEC else ship.sec
        val span = if (ship.isLeaving) SHOWN_SEC - IGNITION_SEC else SHOWN_SEC
        val part = (sec / span).coerceIn(0f, 1f)
        return part * part
    }

    fun flame(ship: ShipView): Float =
        when {
            ship.isDocked -> 0f
            ship.isLeaving -> (ship.sec / IGNITION_SEC).coerceIn(SMALLEST_FLAME, 1f)
            ship.sec > 0f -> 1f
            else -> 0f
        }
}

private const val SHIP_SIZE = 1.5f
private const val SHIP_FOOT = 0.45f

/** The steam is gone once the ship has done a sixth of its way up. */
private const val STEAM_ENDS = 6f
private const val STEAM_WIDTH = 0.7f

/** Where the hatch is on each ship, and how big the goods on it are in shares of the ship's height. */
private class CargoShip(
    picture: JourneyPicture,
    val hatch: Offset
) {
    val pieces = listOf(ArtPiece(picture, height = 1f))
}

private const val CARGO_SIZE = 0.21f
private val cargoShips: Map<BodyId, CargoShip> =
    mapOf(
        BodyId.EARTH to CargoShip(JourneyPicture.EARTH_SHIP, Offset(0.5f, 0.60f)),
        BodyId.MOON to CargoShip(JourneyPicture.MOON_SHIP, Offset(0.5f, 0.57f)),
        BodyId.MARS to CargoShip(JourneyPicture.MARS_SHIP, Offset(0.5f, 0.59f)),
        BodyId.BELT to CargoShip(JourneyPicture.BELT_SHIP, Offset(0.5f, 0.47f)),
        BodyId.EUROPA to CargoShip(JourneyPicture.EUROPA_SHIP, Offset(0.5f, 0.59f))
    )
private val moonDustCloud = Color(0xFFC9CFDB)
private val marsDustCloud = Color(0xFFDFA379)
private val rockDustCloud = Color(0xFFA9A29B)
private val iceCloud = Color(0xFFE3F4FA)
private val rocketSteam = Color(0xFFF4F6FA)

/** What an engine stirs up near the ground. */
internal fun cloudOn(world: BodyId): Color =
    when (world) {
        BodyId.EARTH -> rocketSteam
        BodyId.MOON -> moonDustCloud
        BodyId.MARS -> marsDustCloud
        BodyId.BELT -> rockDustCloud
        BodyId.EUROPA -> iceCloud
    }

/** Where a ship stands on this world: on its Launch Pad, or else at [without]. */
internal fun shipPlace(
    layout: SceneLayout,
    pad: Int?,
    size: Float,
    without: Rect
): Rect {
    if (pad == null) return without
    val side = layout.padRadius * size
    val foot = layout.padCenters[pad] + Offset(0f, layout.padRadius * SHIP_FOOT)
    return Rect(foot - Offset(side / 2f, side), Size(side, side))
}

internal fun DrawScope.drawCargoShips(
    layout: SceneLayout,
    world: BodyId,
    light: SceneLight,
    tools: SceneTools,
    seconds: Float
) {
    val art = tools.journey ?: return
    for ((ship, strength) in tools.ships.all) {
        val rise = CargoFlight.rise(ship)
        if (rise >= 1f) continue
        val ground =
            if (ship.atLandingPad) {
                val side = layout.padRadius * SHIP_SIZE
                val foot = layout.landingPad.center + Offset(0f, layout.padRadius * SHIP_FOOT)
                Rect(foot - Offset(side / 2f, side), Size(side, side))
            } else {
                shipPlace(layout, ship.pad, SHIP_SIZE, layout.cargoSite)
            }
        val frame = ground.translate(Offset(0f, -rise * ground.bottom))
        val flame = CargoFlight.flame(ship)
        val look = cargoShips.getValue(ship.from)
        if (flame > 0f) {
            val nearGround = (1f - rise * STEAM_ENDS).coerceIn(0f, 1f) * flame
            if (nearGround > 0f) {
                drawSteam(
                    1f - nearGround / 2f,
                    ground.bottomCenter,
                    ground.width * STEAM_WIDTH,
                    cloudOn(world)
                )
            }
            drawJets(art, look.pieces, frame, flame, seconds)
        }
        inLight(layout, light) {
            for (piece in look.pieces) drawPiece(art, piece, frame, strength)
            val side = frame.height * CARGO_SIZE
            ship.cargo?.let { res ->
                tools.art?.cargo?.get(res)?.let {
                    drawPicture(it, frame.spot(look.hatch.x, look.hatch.y), Size(side, side), strength)
                }
            }
        }
        ship.loadProgress?.let { progress -> drawShipProgress(frame, ship, progress, tools) }
    }
}

private fun DrawScope.drawShipProgress(
    frame: Rect,
    ship: ShipView,
    progress: Float,
    tools: SceneTools
) {
    val barColor = if (ship.isBlocked) tools.tokens.warningAmber else tools.tokens.primaryAccent
    drawLoadingBar(frame, progress.coerceIn(0f, 1f), tools.tokens.surfaceElevated, barColor)
    val badge =
        if (ship.isBlocked && !ship.blockedText.isNullOrEmpty()) {
            ship.blockedText
        } else {
            ship.progressLabel
        }
    if (!badge.isNullOrEmpty()) drawShipBadge(frame, badge, ship.isBlocked, tools)
}

private const val BAR_WIDTH_SHARE = 0.62f
private const val BAR_HEIGHT_SHARE = 0.06f
private const val BAR_GAP_SHARE = 0.03f
private const val MIN_BAR_HEIGHT = 4f
private const val BADGE_PAD_X = 6f
private const val BADGE_PAD_Y = 2f

private fun DrawScope.drawLoadingBar(
    frame: Rect,
    progress: Float,
    trackColor: Color,
    fillColor: Color
) {
    val width = frame.width * BAR_WIDTH_SHARE
    val height = (frame.height * BAR_HEIGHT_SHARE).coerceAtLeast(MIN_BAR_HEIGHT)
    val left = frame.center.x - width / 2f
    val top = frame.top - frame.height * BAR_GAP_SHARE - height
    val corner = CornerRadius(height / 2f, height / 2f)
    drawRoundRect(trackColor, Offset(left, top), Size(width, height), corner)
    if (progress > 0f) {
        drawRoundRect(fillColor, Offset(left, top), Size(width * progress, height), corner)
    }
}

private fun DrawScope.drawShipBadge(
    frame: Rect,
    label: String,
    isWarning: Boolean,
    tools: SceneTools
) {
    val barHeight = (frame.height * BAR_HEIGHT_SHARE).coerceAtLeast(MIN_BAR_HEIGHT)
    val barTop = frame.top - frame.height * BAR_GAP_SHARE - barHeight
    val measured = tools.text.measure(label)
    val pillW = measured.size.width + BADGE_PAD_X * 2f
    val pillH = measured.size.height + BADGE_PAD_Y * 2f
    val left = frame.center.x - pillW / 2f
    val top = barTop - 2f - pillH
    val bg = if (isWarning) tools.tokens.warningAmber else tools.tokens.surfaceElevated
    val fg = if (isWarning) tools.tokens.background else tools.tokens.onSurface
    drawRoundRect(bg, Offset(left, top), Size(pillW, pillH), CornerRadius(pillH / 2f, pillH / 2f))
    drawText(measured, fg, Offset(left + BADGE_PAD_X, top + BADGE_PAD_Y))
}

/** A ship far out in space. [heading] is where its nose points, in degrees from straight up. */
internal fun DrawScope.drawFlyingCargoShip(
    art: JourneyArt,
    from: BodyId,
    center: Offset,
    side: Float,
    heading: Float,
    /** Null while its engine is off. */
    seconds: Float?
) {
    val pieces = cargoShips.getValue(from).pieces
    val frame = Rect(center - Offset(side / 2f, side / 2f), Size(side, side))
    rotate(heading, center) {
        if (seconds != null) drawJets(art, pieces, frame, CRUISING, seconds)
        for (piece in pieces) drawPiece(art, piece, frame)
    }
}

private const val CRUISING = 0.6f
