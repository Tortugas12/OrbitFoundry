package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
private const val FULL_CIRCLE_DEG = 360f
private const val DYSON_START_DEG = -90f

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

fun DrawScope.drawSunAndDysonRing(
    center: Offset,
    sunRadius: Float,
    dysonFraction: Float,
    tokens: OrbitColorTokens
) {
    drawCircle(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        tokens.warningAmber.copy(alpha = 0.55f),
                        tokens.warningAmber.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                center = center,
                radius = sunRadius * 2.8f
            ),
        radius = sunRadius * 2.8f,
        center = center
    )
    drawCircle(
        color = tokens.warningAmber,
        radius = sunRadius,
        center = center
    )
    val ringRadius = sunRadius * 1.48f
    drawCircle(
        color = tokens.ringLine.copy(alpha = 0.5f),
        radius = ringRadius,
        center = center,
        style = Stroke(width = sunRadius * 0.18f)
    )
    val sweep = FULL_CIRCLE_DEG * dysonFraction.coerceIn(0f, 1f)
    if (sweep > 0f) {
        drawArc(
            color = tokens.primaryAccent,
            startAngle = DYSON_START_DEG,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
            size = Size(ringRadius * 2f, ringRadius * 2f),
            style = Stroke(width = sunRadius * 0.2f, cap = StrokeCap.Round)
        )
    }
}

private const val CONTINENT_OFFSET_X = 0.22f
private const val CONTINENT_OFFSET_Y = 0.14f
private const val SQUARE_HALF_SCALE = 0.85f
private const val SQUARE_FULL_SCALE = 1.7f
private const val EARTH_CONTINENT_RATIO = 0.38f
private const val BELT_RING_RATIO = 1.25f

fun DrawScope.drawStylizedBody(
    bodyId: BodyId,
    center: Offset,
    radius: Float,
    unlocked: Boolean,
    tokens: OrbitColorTokens
) {
    val baseColor =
        when (bodyId) {
            BodyId.EARTH -> Color(0xFF3B82F6)
            BodyId.MOON -> Color(0xFFB8C4D4)
            BodyId.MARS -> Color(0xFFD96B43)
            BodyId.ASTEROID_BELT -> Color(0xFF9CA3AF)
            BodyId.EUROPA -> Color(0xFF7DD3FC)
        }
    val drawColor = if (unlocked) baseColor else baseColor.copy(alpha = 0.35f)
    if (unlocked) {
        drawCircle(
            color = drawColor.copy(alpha = 0.22f),
            radius = radius * 1.38f,
            center = center
        )
    }
    drawCircle(color = drawColor, radius = radius, center = center)
    if (bodyId == BodyId.EARTH && unlocked) {
        drawCircle(
            color = tokens.balanced.copy(alpha = 0.72f),
            radius = radius * EARTH_CONTINENT_RATIO,
            center = Offset(center.x - radius * CONTINENT_OFFSET_X, center.y - radius * CONTINENT_OFFSET_Y)
        )
    }
    if (bodyId == BodyId.ASTEROID_BELT) {
        drawCircle(
            color = drawColor.copy(alpha = 0.65f),
            radius = radius * BELT_RING_RATIO,
            center = center,
            style = Stroke(width = 2.5f)
        )
    }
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
