package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import com.orbitfoundry.ui.scene.SceneArranger.GROUND_SLOPE
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.atan2

/** All in pad radii. */
internal const val BELT_WIDTH = 0.48f
private const val NARROWING = 0.9f
private const val CARGO = 0.32f
private const val CHOSEN_WIDTH = 0.74f

/** Goods stand on the belt instead of lying in it, so they are drawn a little higher than where they are. */
private const val CARGO_LIFT = 0.10f

/** They come out of the dark of a building and vanish into it again. */
private const val FADE = 0.3f

/** The parts of a curve overlap by this share of the belt's width, so that no wedge stays open on the outside. */
private const val OVERLAP = 0.06f

private const val HALF_TURN_DEG = 180f
private val divider = Color(0xFF2A313B)

/** The belts of the districts behind the silo or of those before it, with what rides on them and the sorters above. */
internal fun DrawScope.drawBelts(
    tools: SceneTools,
    isInFront: Boolean,
    selectedPad: Int?,
    whileOpen: DrawScope.() -> Unit = {}
) {
    val art = tools.art ?: return
    val radius = tools.plan.radius
    val lines = tools.plan.lines.filter { it.isInFront == isInFront }
    // Seen from straight above while drawing, then flattened. That way belts have the right width in every direction.
    withTransform({ scale(1f, GROUND_SLOPE, Offset.Zero) }) {
        if (selectedPad != null) drawChosenWay(lines, selectedPad, radius, tools.tokens)
        for (line in lines) {
            for (belt in line.belts) {
                for (part in belt.parts) drawPart(part, art, tools.traffic.moved(line.number), BELT_WIDTH * radius)
            }
        }
    }
    drawGoods(tools.traffic, lines.map { it.number }, art, radius)
    whileOpen()
    for (sorter in lines.flatMap { it.sorters }) drawSorter(tools, art, lines, sorter)
}

/** A bright rim along the way from the selected building to the silo. */
private fun DrawScope.drawChosenWay(
    lines: List<BeltLine>,
    pad: Int,
    radius: Float,
    tokens: OrbitColorTokens
) {
    val parts = lines.firstOrNull { pad in it.pads }?.way(pad, null)?.path?.parts ?: return
    val points = parts.map { it.from } + parts.last().to
    drawPoints(points, PointMode.Polygon, tokens.primaryAccent, CHOSEN_WIDTH * radius, StrokeCap.Round)
}

/** A belt always has two lanes. Everything keeps to the right of its own direction. */
internal fun DrawScope.drawPart(
    part: BeltPart,
    art: SceneArt,
    moved: Float,
    width: Float
) {
    val angle = atan2(part.direction.y, part.direction.x) * HALF_TURN_DEG / PI.toFloat()
    val fit = width / art.beltHeight
    val overlap = art.beltHeight * OVERLAP
    val length = part.length / fit + overlap * 2f
    val start = part.before / fit - overlap
    val shift = moved / fit
    val half = art.beltHeight / 2f
    withTransform({
        translate(part.from.x, part.from.y)
        rotate(angle, Offset.Zero)
        scale(fit, fit, Offset.Zero)
        translate(-overlap, -half)
    }) {
        val lane = Size(length, half)
        drawTread(art, lane, top = 0f, shift = (-start - shift) % art.beltTile)
        drawTread(art, lane, top = half, shift = (shift - start) % art.beltTile)
        val line = art.beltHeight * 0.05f
        drawLine(divider, Offset(0f, half), Offset(length, half), line)
        val rails = -start % art.beltTile
        withTransform({ translate(rails, 0f) }) {
            drawRect(art.railBrush, Offset(-rails, 0f), Size(length, half * 2f))
        }
    }
}

/** The pattern is fixed to where drawing starts, so moving that moves the belt. */
private fun DrawScope.drawTread(
    art: SceneArt,
    lane: Size,
    top: Float,
    shift: Float
) = withTransform({ translate(shift, 0f) }) { drawRect(art.treadBrush, Offset(-shift, top), lane) }

/** From back to front, whatever they are and whichever lane they are on. */
private fun DrawScope.drawGoods(
    traffic: BeltTraffic,
    lines: List<Int>,
    art: SceneArt,
    radius: Float
) {
    val fade = FADE * radius
    val shown = traffic.items.filter { it.way.line in lines }
    for (item in shown) item.spot = item.way.at(item.travelled, BeltPlan.LANE * radius, NARROWING * radius).onScreen()
    for (item in shown.sortedBy { it.spot.y }) {
        val toEnd = minOf(item.travelled, item.way.path.length - item.travelled)
        drawItem(item, art, radius, alpha = (toEnd / fade).coerceIn(0f, 1f))
    }
}

internal fun DrawScope.drawItem(
    item: BeltItem,
    art: SceneArt,
    radius: Float,
    alpha: Float,
    spot: Offset = item.spot
) {
    val lift = Offset(0f, CARGO_LIFT * radius)
    drawPicture(art.cargo.getValue(item.resource), spot - lift, Size(CARGO * radius, CARGO * radius), alpha)
}
