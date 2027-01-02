package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.components.ThermometerReading
import com.orbitfoundry.ui.components.colorForStatus
import com.orbitfoundry.ui.components.drawThermalBar
import com.orbitfoundry.ui.theme.OrbitColorTokens

private const val SIDE_BY_SIDE_SHARE = 0.65f
private const val SIGN_HALF_MARGIN = 14f
private const val COMPACT_SCENE_WIDTH = 420f

private class SignMetrics(
    val padding: Float,
    val gap: Float,
    val barWidth: Float,
    val markSpace: Float,
    val board: Size
)

/** The district's name and temperature. Compacts automatically on narrow side-by-side layouts so signs never overlap. */
internal fun DrawScope.drawSign(
    plot: DistrictPlot,
    district: DistrictView,
    sceneWidth: Float,
    text: SceneText,
    tokens: OrbitColorTokens
) {
    val label = text.measure(district.name)
    val degrees = district.temperature?.let { text.measure(it.text) }
    val hasMark = !district.isOpen || district.status != StatusHealth.BALANCED
    val metrics = signMetrics(plot, label, degrees, hasMark, sceneWidth, text.scale)
    val left = if (plot.signEndsHere) plot.sign.x - metrics.board.width else plot.sign.x
    val origin = Offset(left, plot.sign.y - metrics.board.height / 2f)
    val alert = district.isOpen && hasMark
    val rim = if (alert) colorForStatus(district.status, tokens) else tokens.border
    val corner = CornerRadius(metrics.board.height / 2f)
    drawRoundRect(tokens.surface.copy(alpha = 0.92f), origin, metrics.board, corner)
    drawRoundRect(rim, origin, metrics.board, corner, Stroke(if (alert) 2f else 1f))
    drawSignMark(district, hasMark, alert, origin, metrics, rim, tokens)
    val color = if (district.isOpen) tokens.onSurface else tokens.onSurfaceMuted
    val name = Offset(origin.x + metrics.padding + metrics.markSpace, origin.y + 2f)
    drawText(label, color, name)
    if (degrees != null) {
        drawSignTemperature(
            spot = Offset(name.x + label.size.width + metrics.gap, origin.y),
            metrics = metrics,
            degrees = degrees,
            reading = district.temperature.reading,
            color = color,
            tokens = tokens
        )
    }
}

private fun signMetrics(
    plot: DistrictPlot,
    label: TextLayoutResult,
    degrees: TextLayoutResult?,
    hasMark: Boolean,
    sceneWidth: Float,
    textScale: Float
): SignMetrics {
    val markSpace = if (hasMark) 18f else 0f
    val fullBar = 34f * textScale
    val fullWidth =
        label.size.width + 14f + markSpace + if (degrees == null) 0f else fullBar + degrees.size.width + 12f
    val isSideBySide = plot.bounds.width < sceneWidth * SIDE_BY_SIDE_SHARE
    val isCompact = isSideBySide && (sceneWidth < COMPACT_SCENE_WIDTH || fullWidth > sceneWidth / 2f - SIGN_HALF_MARGIN)
    val padding = if (isCompact) 5f else 7f
    val gap = if (isCompact) 4f else 6f
    val barWidth = if (isCompact) 0f else fullBar
    val gauge =
        when {
            degrees == null -> 0f
            barWidth > 0f -> barWidth + degrees.size.width + gap * 2f
            else -> degrees.size.width + gap
        }
    val height = label.size.height + 4f
    val width = label.size.width + padding * 2f + markSpace + gauge
    return SignMetrics(padding, gap, barWidth, markSpace, Size(width, height))
}

private fun DrawScope.drawSignMark(
    district: DistrictView,
    hasMark: Boolean,
    alert: Boolean,
    origin: Offset,
    metrics: SignMetrics,
    rim: Color,
    tokens: OrbitColorTokens
) {
    val mark = Offset(origin.x + metrics.padding + 6f, origin.y + metrics.board.height / 2f)
    if (alert) {
        drawStatusShapeOnCanvas(district.status, mark, radius = 5.5f, color = rim)
    } else if (hasMark) {
        drawPadlock(mark, tokens.onSurfaceMuted)
    }
}

private fun DrawScope.drawSignTemperature(
    spot: Offset,
    metrics: SignMetrics,
    degrees: TextLayoutResult,
    reading: ThermometerReading,
    color: Color,
    tokens: OrbitColorTokens
) {
    val textY = spot.y + 2f
    if (metrics.barWidth > 0f) {
        val inset = metrics.board.height * 0.32f
        val bar = Rect(spot.x, spot.y + inset, spot.x + metrics.barWidth, spot.y + metrics.board.height - inset)
        drawSignGauge(bar, reading, tokens)
        drawText(degrees, color, Offset(bar.right + metrics.gap, textY))
    } else {
        drawText(degrees, color, Offset(spot.x, textY))
    }
}

private fun DrawScope.drawSignGauge(
    bar: Rect,
    reading: ThermometerReading,
    tokens: OrbitColorTokens
) {
    drawThermalBar(bar, reading.zone, tokens)
    val x = bar.left + bar.width * reading.now
    val over = 2.5f
    val needle = 2.6f
    val from = Offset(x, bar.top - over)
    val to = Offset(x, bar.bottom + over)
    drawLine(tokens.surface, from, to, needle * 2f, StrokeCap.Round)
    drawLine(tokens.onSurface, from, to, needle, StrokeCap.Round)
}
