package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.orbitfoundry.sim.StatusHealth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val HEX_SIDES = 6
private const val HEX_ANGLE_STEP = 60.0
private const val DEGREES_TO_RAD = PI / 180.0
private const val SQUARE_HALF_SCALE = 0.85f
private const val SQUARE_FULL_SCALE = 1.7f

fun DrawScope.drawStatusShapeOnCanvas(
    status: StatusHealth,
    center: Offset,
    radius: Float,
    color: Color
) {
    when (status) {
        StatusHealth.BALANCED -> drawCircle(color = color, radius = radius, center = center)
        StatusHealth.POWER_SOFT_THROTTLED -> drawTriangle(center, radius, color)
        StatusHealth.HEAT_SOFT_THROTTLED -> drawDiamond(center, radius, color)
        StatusHealth.BOTH_THROTTLED -> drawHexagon(center, radius, color)
        StatusHealth.FROZEN -> drawSnowflake(center, radius, color)
        StatusHealth.HOLDING_CARGO ->
            drawRect(
                color = color,
                topLeft = Offset(center.x - radius * SQUARE_HALF_SCALE, center.y - radius * SQUARE_HALF_SCALE),
                size = Size(radius * SQUARE_FULL_SCALE, radius * SQUARE_FULL_SCALE)
            )
    }
}

private fun DrawScope.drawSnowflake(
    center: Offset,
    radius: Float,
    color: Color
) {
    val wide = radius * 0.36f
    for (arm in 0 until HEX_SIDES / 2) {
        val turn = (arm * HEX_ANGLE_STEP + 90.0) * DEGREES_TO_RAD
        val tip = Offset(cos(turn).toFloat(), sin(turn).toFloat()) * (radius * 1.15f)
        drawLine(color, center - tip, center + tip, wide, StrokeCap.Round)
    }
}

private fun DrawScope.drawTriangle(
    center: Offset,
    radius: Float,
    color: Color
) {
    val path =
        Path().apply {
            moveTo(center.x, center.y - radius)
            lineTo(center.x + radius, center.y + radius * 0.85f)
            lineTo(center.x - radius, center.y + radius * 0.85f)
            close()
        }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawDiamond(
    center: Offset,
    radius: Float,
    color: Color
) {
    val path =
        Path().apply {
            moveTo(center.x, center.y - radius)
            lineTo(center.x + radius, center.y)
            lineTo(center.x, center.y + radius)
            lineTo(center.x - radius, center.y)
            close()
        }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawHexagon(
    center: Offset,
    radius: Float,
    color: Color
) {
    val path = Path()
    for (idx in 0 until HEX_SIDES) {
        val rad = (idx * HEX_ANGLE_STEP - 30.0) * DEGREES_TO_RAD
        val px = center.x + (cos(rad) * radius).toFloat()
        val py = center.y + (sin(rad) * radius).toFloat()
        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path = path, color = color)
}
