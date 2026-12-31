package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbitfoundry.sim.LinkKind
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.hypot

private const val LINK_STROKE_RATIO = 0.08f
private const val LINK_CURVE_RATIO = 0.14f
private const val LINK_ALPHA = 0.68f
private const val MARK_RATIO = 0.28f
private const val MARK_STROKE_RATIO = 0.12f
private const val BAR_GAP_RATIO = 0.4f
private const val VEIN_RADIUS_RATIO = 1.2f
private const val VEIN_STROKE_RATIO = 0.14f
private const val VEIN_TRACK_ALPHA = 0.25f
private const val VEIN_START_DEG = -90f
private const val VEIN_FULL_DEG = 360f
private const val STORM_BANDS = 3
private const val STORM_BAND_STEP = 0.14f
private const val STORM_START_RATIO = 1.12f
private const val STORM_STROKE_RATIO = 0.05f
private const val STORM_DASH_RATIO = 0.3f
private const val STORM_ALPHA = 0.8f
private const val STORM_GAP_RATIO = 0.6f

fun colorForLink(
    kind: LinkKind,
    tokens: OrbitColorTokens
): Color =
    when (kind) {
        LinkKind.SUPPLY -> tokens.primaryAccent
        LinkKind.COOLING -> tokens.holdingCargo
        LinkKind.MATCHED -> tokens.balanced
    }

/** Joins two linked slots with a subtle curved connector. The midpoint mark tells the kinds apart without color. */
fun DrawScope.drawSlotLink(
    kind: LinkKind,
    from: Offset,
    to: Offset,
    slotRadius: Float,
    tokens: OrbitColorTokens
) {
    val length = hypot(to.x - from.x, to.y - from.y)
    if (length <= slotRadius * 2f) return
    val dir = Offset((to.x - from.x) / length, (to.y - from.y) / length)
    val start = from + dir * slotRadius
    val end = to - dir * slotRadius
    val normal = Offset(-dir.y, dir.x)
    val lift = length * LINK_CURVE_RATIO
    val control = (start + end) * 0.5f + normal * lift
    val curve =
        Path().apply {
            moveTo(start.x, start.y)
            quadraticTo(control.x, control.y, end.x, end.y)
        }
    val color = colorForLink(kind, tokens)
    drawPath(
        path = curve,
        color = color.copy(alpha = LINK_ALPHA),
        style = Stroke(width = slotRadius * LINK_STROKE_RATIO, cap = StrokeCap.Round)
    )
    val curveMid = start * 0.25f + control * 0.5f + end * 0.25f
    drawLinkMark(kind, curveMid, dir, slotRadius * MARK_RATIO, color, tokens.background)
}

/** Supply is an arrow towards the module being fed, cooling is two bars, a matched pair is a dot. */
private fun DrawScope.drawLinkMark(
    kind: LinkKind,
    center: Offset,
    dir: Offset,
    size: Float,
    color: Color,
    backing: Color
) {
    val side = Offset(-dir.y, dir.x)
    drawCircle(color = backing, radius = size * 1.5f, center = center)
    when (kind) {
        LinkKind.SUPPLY -> {
            val tip = center + dir * size
            val left = center - dir * size + side * size
            val right = center - dir * size - side * size
            val arrow =
                Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(left.x, left.y)
                    lineTo(right.x, right.y)
                    close()
                }
            drawPath(path = arrow, color = color)
        }
        LinkKind.COOLING ->
            for (sign in listOf(-1f, 1f)) {
                val middle = center + dir * (size * BAR_GAP_RATIO * sign)
                drawLine(
                    color = color,
                    start = middle - side * size,
                    end = middle + side * size,
                    strokeWidth = size * BAR_GAP_RATIO,
                    cap = StrokeCap.Round
                )
            }
        LinkKind.MATCHED -> drawCircle(color = color, radius = size * 0.7f, center = center)
    }
    drawCircle(
        color = color,
        radius = size * 1.5f,
        center = center,
        style = Stroke(width = size * MARK_STROKE_RATIO)
    )
}

/** How much of the rich vein under a slot is left, as a ring that empties clockwise. */
fun DrawScope.drawVeinGauge(
    center: Offset,
    slotRadius: Float,
    remainingFraction: Float,
    tokens: OrbitColorTokens
) {
    val radius = slotRadius * VEIN_RADIUS_RATIO
    val stroke = Stroke(width = slotRadius * VEIN_STROKE_RATIO, cap = StrokeCap.Round)
    drawCircle(
        color = tokens.secondaryAccent.copy(alpha = VEIN_TRACK_ALPHA),
        radius = radius,
        center = center,
        style = stroke
    )
    if (remainingFraction <= 0f) return
    drawArc(
        color = tokens.secondaryAccent,
        startAngle = VEIN_START_DEG,
        sweepAngle = VEIN_FULL_DEG * remainingFraction.coerceIn(0f, 1f),
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = stroke
    )
}

/** Broken bands of dust around a planet. */
fun DrawScope.drawDustStorm(
    center: Offset,
    planetRadius: Float,
    tokens: OrbitColorTokens
) {
    for (band in 0 until STORM_BANDS) {
        val dash = planetRadius * STORM_DASH_RATIO * (band + 1)
        drawCircle(
            color = tokens.secondaryAccent.copy(alpha = STORM_ALPHA / (band + 1)),
            radius = planetRadius * (STORM_START_RATIO + band * STORM_BAND_STEP),
            center = center,
            style =
                Stroke(
                    width = planetRadius * STORM_STROKE_RATIO,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * STORM_GAP_RATIO), dash * band)
                )
        )
    }
}
