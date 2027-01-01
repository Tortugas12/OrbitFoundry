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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.Temperature
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens

/** From cold to hot. The pointer, the zone and the number say the same without color. */
private val thermalColors = listOf(Color(0xFF4C8DFF), Color(0xFF45C4C9), Color(0xFFF2B441), Color(0xFFE5484D))

/** Where things sit on a thermometer, as shares of its length. */
data class ThermometerReading(
    val now: Float,
    /** Where everything runs at full speed. */
    val zone: ClosedFloatingPointRange<Float>,
    /** Where the temperature would go. */
    val next: Float? = null
) {
    companion object {
        private const val BELOW_BASE = 10.0
        private const val ABOVE_BASE = 110.0

        /** Anything hotter than the scale stops at its end. The number beside it still tells the truth. */
        fun of(
            bodyId: BodyId,
            fahrenheit: Double,
            next: Double? = null,
            /** Most things are never too cold, so their zone starts at the cold end. */
            coldest: Double? = null
        ): ThermometerReading {
            val start = Catalog.bodyDef(bodyId).baseTemperature - BELOW_BASE

            fun share(value: Double) = ((value - start) / (BELOW_BASE + ABOVE_BASE)).coerceIn(0.0, 1.0).toFloat()
            val zone = (coldest?.let { share(it) } ?: 0f)..share(Temperature.zoneTop(bodyId))
            return ThermometerReading(share(fahrenheit), zone, next?.let { share(it) })
        }
    }
}

/** The bar alone. The text next to it carries the meaning for screen readers. */
@Composable
fun Thermometer(
    reading: ThermometerReading,
    modifier: Modifier = Modifier,
    isSlim: Boolean = false
) {
    val tokens = LocalOrbitColors.current
    val now by animateFloatAsState(reading.now, label = "temperature")
    val next by animateFloatAsState(reading.next ?: reading.now, label = "next temperature")
    val height = if (isSlim) 16.dp else 30.dp
    Canvas(modifier = modifier.fillMaxWidth().height(height).clearAndSetSemantics {}) {
        val pointer = size.height * 0.42f
        val side = pointer * 0.6f
        val bar = Rect(side, pointer * 0.8f, size.width - side, size.height)
        drawThermalBar(bar, reading.zone, tokens)
        if (reading.next != null) {
            drawPointer(bar, next, pointer, tokens, isGhost = true)
        }
        drawPointer(bar, now, pointer, tokens, isGhost = false)
    }
}

/** Also used for the small ones on the signs in the scene. */
internal fun DrawScope.drawThermalBar(
    bar: Rect,
    zone: ClosedFloatingPointRange<Float>,
    tokens: OrbitColorTokens
) {
    val corner = CornerRadius(bar.height / 2f)
    val outside = 0.38f
    val line = bar.height * 0.14f
    val start = bar.left + bar.width * zone.start
    val end = bar.left + bar.width * zone.endInclusive
    drawThermalScale(bar, corner, thermalColors.map { it.copy(alpha = outside).compositeOver(tokens.background) })
    clipRect(left = if (zone.start > 0f) start else 0f, right = end) {
        drawThermalScale(bar, corner, thermalColors)
        drawRoundRect(tokens.onSurface, bar.topLeft, bar.size, corner, Stroke(line))
    }
    for (x in listOfNotNull(start.takeIf { zone.start > 0f }, end)) {
        drawLine(tokens.onSurface, Offset(x, bar.top - line), Offset(x, bar.bottom + line), line * 2f)
    }
}

/**
 * The four colors from cold to hot, evenly spaced. Drawn as two gradients of three colors that meet in the middle: a
 * single one of four freezes the graphics of some Android emulators.
 */
private fun DrawScope.drawThermalScale(
    bar: Rect,
    corner: CornerRadius,
    colors: List<Color>
) {
    val (cold, cool) = colors
    val (warm, hot) = colors.drop(2)
    val nearMiddle = 2f / 3f
    val half = 0.5f
    val middle = warm.copy(alpha = half).compositeOver(cool)
    val coldHalf =
        Brush.horizontalGradient(
            0f to cold,
            nearMiddle to cool,
            1f to middle,
            startX = bar.left,
            endX = bar.center.x
        )
    val hotHalf =
        Brush.horizontalGradient(
            0f to middle,
            1f - nearMiddle to warm,
            1f to hot,
            startX = bar.center.x,
            endX = bar.right
        )
    drawRoundRect(coldHalf, bar.topLeft, bar.size, corner)
    clipRect(left = bar.center.x) { drawRoundRect(hotHalf, bar.topLeft, bar.size, corner) }
}

private fun DrawScope.drawPointer(
    bar: Rect,
    share: Float,
    height: Float,
    tokens: OrbitColorTokens,
    isGhost: Boolean
) {
    val x = bar.left + bar.width * share
    val half = height * 0.6f
    val needle = height * 0.26f
    val rim = height * 0.16f
    val arrow =
        Path().apply {
            moveTo(x - half, 0f)
            lineTo(x + half, 0f)
            lineTo(x, height)
            close()
        }
    if (isGhost) {
        val alpha = 0.7f
        val slot = Size(needle * 2f, bar.height)
        drawPath(arrow, tokens.surface)
        drawPath(arrow, tokens.onSurface, style = Stroke(rim))
        drawRect(tokens.onSurface.copy(alpha = alpha), Offset(x - needle, bar.top), slot, style = Stroke(rim))
    } else {
        drawLine(tokens.surface, Offset(x, bar.top), Offset(x, bar.bottom), needle * 2f)
        drawLine(tokens.onSurface, Offset(x, bar.top), Offset(x, bar.bottom), needle)
        drawPath(arrow, tokens.surface, style = Stroke(rim * 2f))
        drawPath(arrow, tokens.onSurface)
    }
}
