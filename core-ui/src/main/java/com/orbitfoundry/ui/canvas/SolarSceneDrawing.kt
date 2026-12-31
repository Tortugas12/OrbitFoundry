package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.hypot
import kotlin.math.min

private const val GLOW_RATIO = 2.8f
private const val GLOW_INNER_ALPHA = 0.55f
private const val GLOW_OUTER_ALPHA = 0.08f
private const val SHELL_RATIO = 1.38f
private const val SHELL_OUTLINE_ALPHA = 0.6f
private const val SHELL_OUTLINE_RATIO = 0.03f
private const val PANEL_ALPHA = 0.88f
private const val PANEL_SEAM_RATIO = 0.035f
private const val TRAIL_PARTS = 6
private const val TRAIL_ALPHA = 0.75f
private const val TRAIL_RATIO = 9f
private const val TRAIL_WIDTH_RATIO = 0.9f
private const val WING_RATIO = 0.75f
private const val PULSE_GROWTH = 1.6f
private const val PULSE_ALPHA = 0.85f
private const val PULSE_STROKE_RATIO = 0.16f

/** The sun with the finished plates of the Dyson Sphere in front of it. Light shows through whatever is still open. */
fun DrawScope.drawSunAndDysonShell(
    center: Offset,
    sunRadius: Float,
    panels: List<DysonPanel>,
    completed: Int,
    tokens: OrbitColorTokens
) {
    drawCircle(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        tokens.warningAmber.copy(alpha = GLOW_INNER_ALPHA),
                        tokens.warningAmber.copy(alpha = GLOW_OUTER_ALPHA),
                        Color.Transparent
                    ),
                center = center,
                radius = sunRadius * GLOW_RATIO
            ),
        radius = sunRadius * GLOW_RATIO,
        center = center
    )
    drawCircle(color = tokens.warningAmber, radius = sunRadius, center = center)
    val shellRadius = sunRadius * SHELL_RATIO
    drawCircle(
        color = tokens.ringLine.copy(alpha = SHELL_OUTLINE_ALPHA),
        radius = shellRadius,
        center = center,
        style = Stroke(width = sunRadius * SHELL_OUTLINE_RATIO)
    )
    for (idx in 0 until min(completed, panels.size)) {
        val plate = panelPath(panels[idx], center, shellRadius)
        drawPath(path = plate, color = tokens.primaryAccent.copy(alpha = PANEL_ALPHA))
        drawPath(path = plate, color = tokens.background, style = Stroke(width = sunRadius * PANEL_SEAM_RATIO))
    }
}

/** Makes the newest plate glow; [strength] runs from 0 to 1. */
fun DrawScope.drawNewestPanelGlow(
    center: Offset,
    sunRadius: Float,
    panel: DysonPanel,
    strength: Float,
    tokens: OrbitColorTokens
) {
    drawPath(
        path = panelPath(panel, center, sunRadius * SHELL_RATIO),
        color = tokens.warningAmber.copy(alpha = strength.coerceIn(0f, 1f))
    )
}

private fun panelPath(
    panel: DysonPanel,
    center: Offset,
    radius: Float
): Path {
    val path = Path()
    for ((idx, corner) in panel.corners.withIndex()) {
        val point = center + corner * radius
        if (idx == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    path.close()
    return path
}

/** A small ship pointing where it is going, with a trail that fades behind it. */
fun DrawScope.drawShuttle(
    start: Offset,
    end: Offset,
    progress: Float,
    size: Float,
    tokens: OrbitColorTokens
) {
    val length = hypot(end.x - start.x, end.y - start.y)
    if (length <= 0f) return
    val dir = (end - start) / length
    val nose = start + (end - start) * progress
    val trail = min(size * TRAIL_RATIO, length * progress)
    for (part in 0 until TRAIL_PARTS) {
        val fade = 1f - part.toFloat() / TRAIL_PARTS
        drawLine(
            color = tokens.secondaryAccent.copy(alpha = TRAIL_ALPHA * fade * fade),
            start = nose - dir * (trail * part / TRAIL_PARTS),
            end = nose - dir * (trail * (part + 1) / TRAIL_PARTS),
            strokeWidth = size * TRAIL_WIDTH_RATIO * fade,
            cap = StrokeCap.Round
        )
    }
    val side = Offset(-dir.y, dir.x) * (size * WING_RATIO)
    val tail = nose - dir * size
    val tip = nose + dir * size
    val hull =
        Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(tail.x + side.x, tail.y + side.y)
            lineTo(tail.x - side.x, tail.y - side.y)
            close()
        }
    drawPath(path = hull, color = tokens.onBackground)
}

/** A ring that spreads out and fades where cargo has just landed; [age] runs from 0 to 1. */
fun DrawScope.drawArrivalPulse(
    center: Offset,
    targetRadius: Float,
    age: Float,
    tokens: OrbitColorTokens
) {
    val faded = (1f - age).coerceIn(0f, 1f)
    drawCircle(
        color = tokens.balanced.copy(alpha = PULSE_ALPHA * faded),
        radius = targetRadius * (1f + PULSE_GROWTH * age),
        center = center,
        style = Stroke(width = targetRadius * PULSE_STROKE_RATIO * (1f + faded))
    )
}
