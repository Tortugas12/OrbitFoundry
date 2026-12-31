package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import com.orbitfoundry.ui.canvas.SceneClock
import com.orbitfoundry.ui.scene.SceneArranger.GROUND_SLOPE
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.atan2

/** All in pad radii. */
private const val BELT_WIDTH = 0.58f
private const val TURNTABLE = 0.82f
private const val CARGO = 0.33f
private const val SPACING = 0.72f
private const val SPEED = 0.55f

/** Goods stand on the belt instead of lying in it, so they are drawn a little higher than where they are. */
private const val CARGO_LIFT = 0.10f
private const val HALF_TURN_DEG = 180f
private val divider = Color(0xFF2A313B)

/** The clock that drives the belts of the district with this number. They come after those of the buildings. */
internal fun beltClock(
    pads: Int,
    line: Int
): Int = pads + line

/** How fast each main belt runs: like the fastest of the buildings that use it. */
fun beltActivity(
    plan: BeltPlan,
    layout: SceneLayout,
    activity: List<Float>
): List<Float> =
    layout.plots.indices.map { line ->
        plan.trips.filter { it.line == line }.maxOfOrNull { activity.getOrElse(it.padIndex) { 0f } } ?: 0f
    }

/** Everything on the ground between the buildings: belts, turntables and the goods that ride on them. */
internal fun DrawScope.drawBelts(
    plan: BeltPlan,
    layout: SceneLayout,
    art: SceneArt,
    clock: SceneClock,
    selectedPad: Int?,
    tokens: OrbitColorTokens
) {
    val radius = layout.padRadius
    val pads = layout.padCenters.size
    // Seen from straight above while drawing, then flattened. That way belts have the right width in every direction.
    withTransform({ scale(1f, GROUND_SLOPE, Offset.Zero) }) {
        if (selectedPad != null) drawChosenWay(plan, selectedPad, radius, tokens)
        for (piece in plan.pieces) {
            drawPiece(piece, art, clock.worked(beltClock(pads, piece.line)) * SPEED * radius, BELT_WIDTH * radius)
        }
        val table = Size(TURNTABLE * radius, TURNTABLE * radius)
        for (spot in plan.turntables) drawPicture(art.turntable, spot.onGround(), table)
    }
    for (trip in plan.trips) {
        val pace = if (clock.isMoving) clock.pace(trip.padIndex) else 1f
        val fullFrom = 4f
        val alpha = (pace * fullFrom).coerceIn(0f, 1f)
        if (alpha > 0f) drawGoods(trip, art, clock.worked(beltClock(pads, trip.line)) * SPEED * radius, radius, alpha)
    }
}

/** A bright rim along the way of what the selected building makes and needs. */
private fun DrawScope.drawChosenWay(
    plan: BeltPlan,
    pad: Int,
    radius: Float,
    tokens: OrbitColorTokens
) {
    val width = BELT_WIDTH * radius * 1.35f
    for (trip in plan.trips.filter { it.padIndex == pad }.take(1)) {
        for (way in trip.pieces) {
            drawLine(tokens.primaryAccent, way.from.onGround(), way.to.onGround(), width, StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawPiece(
    piece: BeltPiece,
    art: SceneArt,
    travelled: Float,
    width: Float
) {
    val from = piece.from.onGround()
    val span = piece.to.onGround() - from
    val angle = atan2(span.y, span.x) * HALF_TURN_DEG / PI.toFloat()
    val fit = width / art.beltHeight
    val length = span.getDistance() / fit
    val shift = travelled / fit % art.beltTile
    val half = art.beltHeight / 2f
    withTransform({
        translate(from.x, from.y)
        rotate(angle, Offset.Zero)
        scale(fit, fit, Offset.Zero)
        translate(0f, -half)
    }) {
        val lane = Size(length, if (piece.hasTwoLanes) half else half * 2f)
        // Goods for the silo keep to the right as well, which is the upper half here.
        if (piece.carriesIn) drawTread(art, lane, top = 0f, shift = -shift)
        if (piece.carriesOut) drawTread(art, lane, top = if (piece.hasTwoLanes) half else 0f, shift = shift)
        if (piece.hasTwoLanes) {
            val line = art.beltHeight * 0.05f
            drawLine(divider, Offset(0f, half), Offset(length, half), line)
        }
        drawRect(art.railBrush, size = Size(length, half * 2f))
    }
}

/** The pattern is fixed to where drawing starts, so moving that moves the belt. */
private fun DrawScope.drawTread(
    art: SceneArt,
    lane: Size,
    top: Float,
    shift: Float
) = withTransform({ translate(shift, 0f) }) { drawRect(art.treadBrush, Offset(-shift, top), lane) }

private fun DrawScope.drawGoods(
    trip: BeltTrip,
    art: SceneArt,
    travelled: Float,
    radius: Float,
    alpha: Float
) {
    val picture = art.cargo.getValue(trip.resource)
    val side = Size(CARGO * radius, CARGO * radius)
    val lane = BELT_WIDTH * radius * 0.23f
    val smoothing = BELT_WIDTH * radius / 3f
    val lift = Offset(0f, CARGO_LIFT * radius)
    for (distance in trip.places(travelled, SPACING * radius)) {
        drawPicture(picture, trip.at(distance, lane, smoothing).onScreen() - lift, side, alpha)
    }
}
