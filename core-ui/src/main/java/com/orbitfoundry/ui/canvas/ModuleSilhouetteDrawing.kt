package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val RING_ARC_SEGMENTS = 6
private const val RING_ARC_SWEEP = 34f
private const val RING_ARC_STEP = 60f
private const val FULL_DEGREES = 360f
private const val HALF_DEGREES = 180f

/**
 * Draws segmented glowing orbital ring arcs around a planet to show active throughput flow.
 * Freezes cleanly at [animPhase] = 0f when reduced motion is active.
 */
fun DrawScope.drawGlowingRingArcs(
    center: Offset,
    ringRadius: Float,
    throttled: Boolean,
    tokens: OrbitColorTokens,
    animPhase: Float = 0f
) {
    val accent = if (throttled) tokens.warningAmber else tokens.primaryAccent
    val glowAlpha = if (tokens.isDark) 0.42f else 0.34f
    val arcWidth = if (throttled) 7f else 5.5f
    val startOffset = animPhase * FULL_DEGREES
    val topLeft = Offset(center.x - ringRadius, center.y - ringRadius)
    val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
    for (seg in 0 until RING_ARC_SEGMENTS) {
        drawArc(
            color = accent.copy(alpha = glowAlpha),
            startAngle = startOffset + seg * RING_ARC_STEP,
            sweepAngle = RING_ARC_SWEEP,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = arcWidth, cap = StrokeCap.Round)
        )
    }
}

/**
 * Distinctive geometric silhouette for each module category inside an occupied ring slot.
 */
fun DrawScope.drawModuleSilhouette(
    moduleType: ModuleType,
    center: Offset,
    radius: Float,
    color: Color
) {
    val strokeWidth = (radius * 0.14f).coerceAtLeast(1.4f)
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    when (moduleType) {
        ModuleType.SOLAR_ARRAY -> drawSolarFin(center, radius, color, stroke)
        ModuleType.FUSION_REACTOR -> drawReactorCore(center, radius, color, stroke)
        ModuleType.RADIATOR_FIN, ModuleType.CRYO_SINK -> drawRadiatorVanes(center, radius, color, stroke)
        ModuleType.ORE_EXTRACTOR,
        ModuleType.HELIUM3_HARVESTER,
        ModuleType.TITANIUM_MINER,
        ModuleType.CRYO_EXTRACTOR -> drawExtractorDrill(center, radius, color)
        ModuleType.ALLOY_SMELTER,
        ModuleType.SILICA_REFINERY,
        ModuleType.FUEL_REFINERY -> drawSmelterForge(center, radius, color)
        ModuleType.COMPONENT_FAB, ModuleType.HULL_SHIPYARD -> drawShipyardFrame(center, radius, color, stroke)
        ModuleType.CARGO_SILO -> drawSiloDome(center, radius, color, stroke)
        ModuleType.LAUNCH_PAD -> drawLaunchChevron(center, radius, color, stroke)
    }
}

private fun DrawScope.drawSolarFin(
    center: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val spanX = r * 0.72f
    val wingAlpha = 0.75f
    val wingColor = color.copy(alpha = wingAlpha)
    val wingTop = center.y - r * 0.34f
    val wingSize = Size(r * 0.50f, r * 0.68f)
    val leftX = center.x - r * 0.68f
    val rightX = center.x + r * 0.18f
    drawLine(color, Offset(center.x - spanX, center.y), Offset(center.x + spanX, center.y), stroke.width)
    drawRect(wingColor, Offset(leftX, wingTop), wingSize)
    drawRect(wingColor, Offset(rightX, wingTop), wingSize)
}

private fun DrawScope.drawReactorCore(
    center: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val outerRadius = r * 0.55f
    val innerRadius = r * 0.24f
    drawCircle(color = color, radius = outerRadius, center = center, style = stroke)
    drawCircle(color = color, radius = innerRadius, center = center)
}

private fun DrawScope.drawRadiatorVanes(
    center: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val vaneOffsets = listOf(-0.42f, 0f, 0.42f)
    val halfHeight = r * 0.52f
    for (offset in vaneOffsets) {
        val x = center.x + r * offset
        drawLine(
            color = color,
            start = Offset(x, center.y - halfHeight),
            end = Offset(x, center.y + halfHeight),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawExtractorDrill(
    center: Offset,
    r: Float,
    color: Color
) {
    val halfW = r * 0.48f
    val topY = center.y - r * 0.42f
    val tipY = center.y + r * 0.58f
    val path =
        Path().apply {
            moveTo(center.x - halfW, topY)
            lineTo(center.x + halfW, topY)
            lineTo(center.x, tipY)
            close()
        }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawSmelterForge(
    center: Offset,
    r: Float,
    color: Color
) {
    val topY = center.y - r * 0.56f
    val midY = center.y + r * 0.04f
    val botY = center.y + r * 0.52f
    val midW = r * 0.48f
    val botW = r * 0.32f
    val path =
        Path().apply {
            moveTo(center.x, topY)
            lineTo(center.x + midW, midY)
            lineTo(center.x + botW, botY)
            lineTo(center.x - botW, botY)
            lineTo(center.x - midW, midY)
            close()
        }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawShipyardFrame(
    center: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val halfW = r * 0.48f
    val halfH = r * 0.44f
    val topLeft = Offset(center.x - halfW, center.y - halfH)
    val frameSize = Size(halfW * 2f, halfH * 2f)
    val braceWidth = stroke.width * 0.7f
    drawRect(color = color, topLeft = topLeft, size = frameSize, style = stroke)
    drawLine(color = color, start = topLeft, end = Offset(center.x + halfW, center.y + halfH), strokeWidth = braceWidth)
}

private fun DrawScope.drawSiloDome(
    center: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val halfW = r * 0.52f
    val topY = center.y - r * 0.48f
    val baseY = center.y + r * 0.40f
    val domeSize = Size(halfW * 2f, r * 0.88f)
    drawArc(
        color = color,
        startAngle = HALF_DEGREES,
        sweepAngle = HALF_DEGREES,
        useCenter = false,
        topLeft = Offset(center.x - halfW, topY),
        size = domeSize,
        style = stroke
    )
    drawLine(
        color = color,
        start = Offset(center.x - halfW, baseY),
        end = Offset(center.x + halfW, baseY),
        strokeWidth = stroke.width
    )
}

private fun DrawScope.drawLaunchChevron(
    center: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val shifts = listOf(-0.18f, 0.22f)
    val halfW = r * 0.46f
    val wingDrop = 0.24f
    val tipRise = 0.22f
    for (dy in shifts) {
        val wingY = center.y + r * (dy + wingDrop)
        val tipY = center.y + r * (dy - tipRise)
        val path =
            Path().apply {
                moveTo(center.x - halfW, wingY)
                lineTo(center.x, tipY)
                lineTo(center.x + halfW, wingY)
            }
        drawPath(path = path, color = color, style = stroke)
    }
}

/**
 * Draws a linked chevron indicator along a backward retro-upgrade route on the Solar System map.
 */
fun DrawScope.drawRetroRouteChevron(
    start: Offset,
    end: Offset,
    tokens: OrbitColorTokens
) {
    val half = 0.5f
    val mid = Offset((start.x + end.x) * half, (start.y + end.y) * half)
    val angle = kotlin.math.atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble()).toFloat()
    val size = 7f
    val spread = PI.toFloat() * 0.78f
    val tipScale = 0.7f
    val strokeWidth = 2.4f
    val backLeft = angle + spread
    val backRight = angle - spread
    val chevron =
        Path().apply {
            moveTo(mid.x + cos(backLeft) * size, mid.y + sin(backLeft) * size)
            lineTo(mid.x + cos(angle) * size * tipScale, mid.y + sin(angle) * size * tipScale)
            lineTo(mid.x + cos(backRight) * size, mid.y + sin(backRight) * size)
        }
    drawPath(
        path = chevron,
        color = tokens.warningAmber,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}
