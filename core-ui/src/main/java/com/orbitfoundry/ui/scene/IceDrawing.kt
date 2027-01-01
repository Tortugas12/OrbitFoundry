package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate

private const val CRACKS = 7
private const val BENDS = 26
private val rustyIce = Color(0xFFA9705C)
private val brightEdge = Color(0xFFF6FDFF)

/** The long rusty cracks that run all over Europa. Each has a bright edge where the ice stands up. */
internal fun DrawScope.drawCracks(
    ground: Rect,
    radius: Float
) {
    for (nth in 0 until CRACKS) {
        val crack = crack(ground, nth)
        val wide = radius * (0.03f + 0.05f * noise(nth * 5.1f))
        val edge = Stroke(wide * 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val line = Stroke(wide, cap = StrokeCap.Round, join = StrokeJoin.Round)
        clipRect(ground.left, ground.top, ground.right, ground.bottom) {
            translate(top = wide * 0.9f) { drawPath(crack, brightEdge, alpha = 0.55f, style = edge) }
            drawPath(crack, rustyIce, alpha = 0.50f, style = line)
        }
    }
}

/** From one side of the land to the other. */
private fun crack(
    ground: Rect,
    nth: Int
): Path {
    val from = ground.top + ground.height * (nth + noise(nth * 3.7f)) / CRACKS
    val drop = ground.height * (noise(nth * 7.3f) - 0.5f) * 0.9f
    val jitter = ground.height * 0.035f
    val path = Path()
    for (bend in 0..BENDS) {
        val along = bend.toFloat() / BENDS
        val off = (noise(nth * 17f + bend) - 0.5f) * 2f * jitter
        val spot = Offset(ground.left + ground.width * along, from + drop * along + off)
        if (bend == 0) path.moveTo(spot.x, spot.y) else path.lineTo(spot.x, spot.y)
    }
    return path
}
