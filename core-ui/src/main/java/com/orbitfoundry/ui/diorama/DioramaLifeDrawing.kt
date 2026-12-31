package com.orbitfoundry.ui.diorama

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.components.colorForStatus
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val FULL_CIRCLE = (2.0 * PI).toFloat()
private const val SPARK_COUNT = 8
private const val DRONE_COUNT = 4
private const val ROVER_COUNT_T1 = 1
private const val ROVER_COUNT_T2 = 4
private const val ROVER_COUNT_T3 = 6

private val ROVER_CHASSIS = Color(0xFFE2E8F0)
private val ROVER_WHEEL = Color(0xFF1E293B)
private val CRATE_GOLD = Color(0xFFFBBF24)

/**
 * Draws autonomous rovers carrying tiny glowing cargo crates along curved campus terrain roads.
 * Freezes cleanly at static hero positions when [animPhase] == 0f (reduced motion).
 */
fun DrawScope.drawAutonomousRovers(
    layout: DioramaLayout,
    campusTier: BuildingTier,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val roads = layout.roadSegments
    if (roads.isEmpty()) return
    val roverCount =
        when (campusTier) {
            BuildingTier.TIER_1 -> ROVER_COUNT_T1
            BuildingTier.TIER_2 -> ROVER_COUNT_T2
            BuildingTier.TIER_3 -> ROVER_COUNT_T3
        }
    val roverSize = (layout.slotRadius * 0.24f).coerceIn(5f, 11f)
    for (idx in 0 until roverCount) {
        val (from, to) = roads[idx % roads.size]
        val ctrlX = (from.x + to.x) * 0.5f
        val ctrlY = (from.y + to.y) * 0.5f - 10f
        val ctrl = Offset(ctrlX, ctrlY)
        // Whole-number speeds and a there-and-back trip, so no rover jumps when the phase starts over.
        val speedFactor = 1f + idx % 2
        val phaseOffset = idx * 0.23f
        val trip = (animPhase * speedFactor + phaseOffset) % 1f * 2f
        val t = if (trip <= 1f) trip else 2f - trip
        val pos = quadBezier(from, ctrl, to, t)
        drawSingleRover(pos, roverSize, tokens)
    }
}

private fun DrawScope.drawSingleRover(
    center: Offset,
    r: Float,
    tokens: OrbitColorTokens
) {
    val bodyW = r * 1.9f
    val bodyH = r * 0.95f
    val bodyTopLeft = Offset(center.x - bodyW * 0.5f, center.y - bodyH * 0.5f)
    drawRect(color = ROVER_CHASSIS, topLeft = bodyTopLeft, size = Size(bodyW, bodyH))

    val crateTopLeft = Offset(center.x - r * 0.45f, center.y - bodyH * 1.05f)
    val crateSize = Size(r * 0.9f, r * 0.7f)
    drawRect(color = CRATE_GOLD, topLeft = crateTopLeft, size = crateSize)

    val glowAlpha = 0.38f
    val glowRadius = r * 0.95f
    val glowCenter = Offset(center.x, center.y - r * 0.4f)
    drawCircle(color = tokens.warningAmber.copy(alpha = glowAlpha), radius = glowRadius, center = glowCenter)

    val wheelR = r * 0.32f
    val wheelDx = r * 0.52f
    val wheelY = center.y + bodyH * 0.5f
    drawCircle(ROVER_WHEEL, wheelR, Offset(center.x - wheelDx, wheelY))
    drawCircle(ROVER_WHEEL, wheelR, Offset(center.x + wheelDx, wheelY))
}

/**
 * Draws Tier 3 hovering cargo drones cruising along upper sky lanes between maxed complexes.
 */
fun DrawScope.drawHoveringDrones(
    layout: DioramaLayout,
    campusTier: BuildingTier,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    if (campusTier != BuildingTier.TIER_3) return
    val droneR = (layout.slotRadius * 0.18f).coerceIn(4f, 8f)
    val wingHalf = droneR * 1.3f
    val hullR = droneR * 0.65f
    val cargoR = droneR * 0.42f
    val cargoDy = droneR * 0.85f
    val wingStroke = 2f
    for (i in 0 until DRONE_COUNT) {
        // Drones enter and leave past the edges of the screen, so starting over is never visible.
        val speed = 1f + i % 2
        val uFrac = (animPhase * speed + i * 0.27f) % 1f
        val u = uFrac * 1.1f - 0.05f
        val bobPhase = animPhase * FULL_CIRCLE * 3f + i
        val bob = sin(bobPhase) * 6f
        val laneFrac = 0.72f + (i % 2) * 0.22f
        val v = layout.horizonTopY * laneFrac + bob
        val pos = Offset(u * size.width, v)
        drawLine(
            color = tokens.onSurface,
            start = Offset(pos.x - wingHalf, pos.y),
            end = Offset(pos.x + wingHalf, pos.y),
            strokeWidth = wingStroke,
            cap = StrokeCap.Round
        )
        drawCircle(color = tokens.primaryAccent, radius = hullR, center = pos)
        drawCircle(color = CRATE_GOLD, radius = cargoR, center = Offset(pos.x, pos.y + cargoDy))
    }
}

/**
 * Draws an active cargo rocket blast-off rising from [padCenter] toward the orbital ring.
 * [launchProgress] runs from 0f (ignition) to 1f (orbital insertion).
 */
fun DrawScope.drawRocketLaunchChoreography(
    padCenter: Offset,
    slotRadius: Float,
    tier: BuildingTier,
    launchProgress: Float,
    tokens: OrbitColorTokens
) {
    if (launchProgress <= 0f || launchProgress >= 1f) return
    val climbSpan = padCenter.y * 0.92f
    val climbY = padCenter.y - launchProgress * climbSpan
    val rocketHeight = slotRadius * 0.95f
    val plumeAlpha = (1f - launchProgress).coerceIn(0.15f, 0.9f)
    val plumeR = slotRadius * (0.55f + launchProgress * 0.65f)
    val plumeCenter = Offset(padCenter.x, padCenter.y - slotRadius * 0.12f)
    val smokeAlpha = plumeAlpha * 0.55f
    drawCircle(color = Color.White.copy(alpha = smokeAlpha), radius = plumeR, center = plumeCenter)

    if (tier == BuildingTier.TIER_3) {
        val twinDx = slotRadius * 0.24f
        val staggerDy = slotRadius * 0.22f
        val leftRocket = Offset(padCenter.x - twinDx, climbY)
        val rightRocket = Offset(padCenter.x + twinDx, climbY + staggerDy)
        drawRocketSilhouette(leftRocket, rocketHeight, true, tokens)
        drawRocketSilhouette(rightRocket, rocketHeight, true, tokens)
    } else {
        drawRocketSilhouette(Offset(padCenter.x, climbY), rocketHeight, true, tokens)
    }
}

/**
 * Radial spark burst on a newly upgraded building. [burstProgress] runs 0f..1f.
 */
fun DrawScope.drawUpgradeSparkBurst(
    center: Offset,
    radius: Float,
    burstProgress: Float,
    tokens: OrbitColorTokens
) {
    if (burstProgress <= 0f || burstProgress >= 1f) return
    val alpha = (1f - burstProgress).coerceIn(0f, 1f)
    val innerR = radius * (0.45f + burstProgress * 0.65f)
    val outerR = radius * (0.85f + burstProgress * 1.15f)
    val sparkStroke = 2.8f
    for (i in 0 until SPARK_COUNT) {
        val angle = i * (FULL_CIRCLE / SPARK_COUNT)
        val p1 = Offset(center.x + cos(angle) * innerR, center.y + sin(angle) * innerR)
        val p2 = Offset(center.x + cos(angle) * outerR, center.y + sin(angle) * outerR)
        drawLine(
            color = tokens.warningAmber.copy(alpha = alpha),
            start = p1,
            end = p2,
            strokeWidth = sparkStroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Returns true only when a building needs player attention (throttled, holding cargo, or ready to upgrade).
 * Healthy buildings stay clean without green checkmark badge spam.
 */
fun shouldShowDioramaStatusBadge(
    status: StatusHealth,
    upgradeReady: Boolean
): Boolean = status != StatusHealth.BALANCED || upgradeReady

/**
 * Floating colorblind-safe status badge above a diorama building for actionable states only:
 * - Upward arrow = upgrade ready
 * - Warning exclamation = power/heat throttled
 * - Pause bars = holding cargo / storage blocked
 */
fun DrawScope.drawDioramaStatusBadge(
    center: Offset,
    radius: Float,
    status: StatusHealth,
    upgradeReady: Boolean,
    tokens: OrbitColorTokens
) {
    if (!shouldShowDioramaStatusBadge(status, upgradeReady)) return
    val badgeR = (radius * 0.24f).coerceIn(6.5f, 10.5f)
    val badgeCenter = Offset(center.x + radius * 0.56f, center.y - radius * 0.96f)
    val bgColor =
        when {
            status != StatusHealth.BALANCED -> colorForStatus(status, tokens)
            else -> tokens.primaryAccent
        }
    val rimAlpha = 0.80f
    drawCircle(color = tokens.background.copy(alpha = rimAlpha), radius = badgeR + 1.8f, center = badgeCenter)
    drawCircle(color = bgColor.copy(alpha = 0.92f), radius = badgeR, center = badgeCenter)
    val iconColor = tokens.onWarm
    val strokeW = (badgeR * 0.24f).coerceAtLeast(1.6f)
    val iconStroke = Stroke(width = strokeW, cap = StrokeCap.Round)
    val warnR = badgeR * 0.52f
    val pauseR = badgeR * 0.44f
    val okR = badgeR * 0.48f
    when {
        status == StatusHealth.POWER_SOFT_THROTTLED ||
            status == StatusHealth.HEAT_SOFT_THROTTLED ||
            status == StatusHealth.BOTH_THROTTLED -> drawWarningMark(badgeCenter, warnR, iconColor, iconStroke)
        status == StatusHealth.HOLDING_CARGO -> drawPauseBars(badgeCenter, pauseR, iconColor, iconStroke)
        else -> drawUpArrow(badgeCenter, okR, iconColor, iconStroke)
    }
}

private fun DrawScope.drawUpArrow(
    c: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val stemBot = Offset(c.x, c.y + r * 0.75f)
    val stemTop = Offset(c.x, c.y - r * 0.65f)
    drawLine(color, stemBot, stemTop, stroke.width, StrokeCap.Round)
    val wingDx = r * 0.65f
    val wingY = c.y - r * 0.10f
    val tipY = c.y - r * 0.75f
    val head =
        Path().apply {
            moveTo(c.x - wingDx, wingY)
            lineTo(c.x, tipY)
            lineTo(c.x + wingDx, wingY)
        }
    drawPath(path = head, color = color, style = stroke)
}

private fun DrawScope.drawWarningMark(
    c: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val barTop = Offset(c.x, c.y - r * 0.70f)
    val barBot = Offset(c.x, c.y + r * 0.15f)
    val dotR = r * 0.22f
    val dotCenter = Offset(c.x, c.y + r * 0.62f)
    drawLine(color, barTop, barBot, stroke.width, StrokeCap.Round)
    drawCircle(color, dotR, dotCenter)
}

private fun DrawScope.drawPauseBars(
    c: Offset,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val dx = r * 0.45f
    val halfH = r * 0.65f
    val topY = c.y - halfH
    val botY = c.y + halfH
    drawLine(color, Offset(c.x - dx, topY), Offset(c.x - dx, botY), stroke.width, StrokeCap.Round)
    drawLine(color, Offset(c.x + dx, topY), Offset(c.x + dx, botY), stroke.width, StrokeCap.Round)
}

private fun quadBezier(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    t: Float
): Offset {
    val inv = 1f - t
    val x = inv * inv * p0.x + 2f * inv * t * p1.x + t * t * p2.x
    val y = inv * inv * p0.y + 2f * inv * t * p1.y + t * t * p2.y
    return Offset(x, y)
}
