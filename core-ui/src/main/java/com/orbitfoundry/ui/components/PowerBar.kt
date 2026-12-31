package com.orbitfoundry.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens
import com.orbitfoundry.ui.theme.PowerYellow

/**
 * Filled up to what is made, with a pointer at what is needed. What lies beyond the pointer is spare. What is missing up
 * to the pointer is hatched. The text next to it carries the meaning for screen readers.
 */
@Composable
fun PowerBar(
    reading: PowerReading,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val made by animateFloatAsState(reading.made, label = "power made")
    val needed by animateFloatAsState(reading.needed, label = "power needed")
    Canvas(modifier = modifier.fillMaxWidth().height(16.dp).clearAndSetSemantics {}) {
        val pointer = size.height * 0.42f
        val inset = pointer * 0.6f
        val bar = Rect(inset, pointer * 0.9f, size.width - inset, size.height)
        drawPowerFill(bar, made, needed, tokens)
        reading.nextMade?.let { drawGhostEnd(bar, it, tokens) }
        reading.nextNeeded?.let { drawNeed(bar, it, pointer, tokens, isGhost = true) }
        drawNeed(bar, needed, pointer, tokens, isGhost = false)
    }
}

private fun DrawScope.drawPowerFill(
    bar: Rect,
    made: Float,
    needed: Float,
    tokens: OrbitColorTokens
) {
    val corner = CornerRadius(bar.height / 2f)
    val end = bar.left + bar.width * made
    val need = bar.left + bar.width * needed
    val spare = 0.55f
    drawRoundRect(tokens.background, bar.topLeft, bar.size, corner)
    clipRect(right = end) {
        drawRoundRect(PowerYellow.copy(alpha = spare), bar.topLeft, bar.size, corner)
        clipRect(right = need) { drawRoundRect(PowerYellow, bar.topLeft, bar.size, corner) }
    }
    if (need > end) {
        val stripe = bar.height * 0.45f
        val step = stripe * 2.2f
        clipRect(end, bar.top, need, bar.bottom) {
            var x = end - bar.height
            while (x < need) {
                drawLine(tokens.warningAmber, Offset(x, bar.bottom), Offset(x + bar.height, bar.top), stripe)
                x += step
            }
        }
    }
    drawRoundRect(tokens.onSurfaceMuted, bar.topLeft, bar.size, corner, Stroke(1.dp.toPx()))
}

private fun DrawScope.drawGhostEnd(
    bar: Rect,
    share: Float,
    tokens: OrbitColorTokens
) {
    val x = bar.left + bar.width * share
    val half = bar.height * 0.22f
    drawRect(tokens.surface, Offset(x - half, bar.top), Size(half * 2f, bar.height))
    drawRect(tokens.onSurface, Offset(x - half, bar.top), Size(half * 2f, bar.height), style = Stroke(1.dp.toPx()))
}

private fun DrawScope.drawNeed(
    bar: Rect,
    share: Float,
    height: Float,
    tokens: OrbitColorTokens,
    isGhost: Boolean
) {
    val x = bar.left + bar.width * share
    val half = height * 0.6f
    val needle = height * 0.26f
    val arrow =
        Path().apply {
            moveTo(x - half, 0f)
            lineTo(x + half, 0f)
            lineTo(x, height)
            close()
        }
    if (isGhost) {
        drawPath(arrow, tokens.surface)
        drawPath(arrow, tokens.onSurface, style = Stroke(1.dp.toPx()))
    } else {
        drawLine(tokens.surface, Offset(x, bar.top), Offset(x, bar.bottom), needle * 2f)
        drawLine(tokens.onSurface, Offset(x, bar.top), Offset(x, bar.bottom), needle)
        drawPath(arrow, tokens.onSurface)
    }
}
