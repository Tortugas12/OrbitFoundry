package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val STAR_SEED = 71029L
private const val STAR_COUNT = 54
private const val HEX_SIDES = 6
private const val HEX_ANGLE_STEP = 60.0
private const val DEGREES_TO_RAD = PI / 180.0

fun DrawScope.drawStarfield(tokens: OrbitColorTokens) {
    var rng = STAR_SEED
    for (idx in 0 until STAR_COUNT) {
        val (nx, s1) = DeterministicRng.nextDouble(rng)
        val (ny, s2) = DeterministicRng.nextDouble(s1)
        val (nr, s3) = DeterministicRng.nextDouble(s2)
        rng = s3
        val alpha = if (tokens.isDark) 0.2f + (nr.toFloat() * 0.55f) else 0.14f + (nr.toFloat() * 0.22f)
        val radius = 1f + (nr.toFloat() * 2.1f)
        drawCircle(
            color = tokens.starTint.copy(alpha = alpha),
            radius = radius,
            center = Offset(nx.toFloat() * size.width, ny.toFloat() * size.height)
        )
    }
}

private const val SQUARE_HALF_SCALE = 0.85f
private const val SQUARE_FULL_SCALE = 1.7f

fun DrawScope.drawStylizedBody(
    bodyId: BodyId,
    center: Offset,
    radius: Float,
    unlocked: Boolean,
    tokens: OrbitColorTokens,
    animPhase: Float = 0f,
    sunCenter: Offset? = null
) {
    drawProceduralBody(
        bodyId = bodyId,
        center = center,
        radius = radius,
        unlocked = unlocked,
        tokens = tokens,
        animPhase = animPhase,
        sunCenter = sunCenter
    )
}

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
        StatusHealth.HOLDING_CARGO ->
            drawRect(
                color = color,
                topLeft = Offset(center.x - radius * SQUARE_HALF_SCALE, center.y - radius * SQUARE_HALF_SCALE),
                size = Size(radius * SQUARE_FULL_SCALE, radius * SQUARE_FULL_SCALE)
            )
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
