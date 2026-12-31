package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.sin

/** The project that is taking shape on the horizon. */
data class ProjectSite(
    val project: ProjectId,
    val delivered: Int
)

/** A launch while it is being shown. */
data class LaunchMoment(
    val project: ProjectId,
    val reachedGoal: Boolean,
    /** From 0 to 1. */
    val progress: Float
)

/** Where the rocket is. Heights and distances are in heights of the sky, so 1 is out of sight. */
data class LaunchPose(
    val rise: Float,
    val drift: Float,
    val tilt: Float,
    val flame: Float,
    val hasParachute: Boolean
)

object LaunchFlight {
    const val DURATION_MS = 7_500

    private const val IGNITION = 0.18f
    private const val BURNOUT = 0.40f
    private const val TURN = 0.52f
    private const val PEAK = 0.42f
    private const val TOP = 1.3f

    fun pose(moment: LaunchMoment): LaunchPose {
        val now = moment.progress.coerceIn(0f, 1f)
        return when {
            moment.project == ProjectId.ENGINE_TEST_STAND -> {
                val burn = (minOf(now, 1f - now) / IGNITION).coerceAtMost(1f)
                LaunchPose(rise = 0f, drift = 0f, tilt = 0f, flame = burn, hasParachute = false)
            }
            now < IGNITION -> LaunchPose(0f, 0f, 0f, flame = now / IGNITION, hasParachute = false)
            moment.reachedGoal -> {
                val climb = (now - IGNITION) / (1f - IGNITION)
                LaunchPose(TOP * climb * climb, 0f, 0f, flame = 1f, hasParachute = false)
            }
            else -> shortFlight(now)
        }
    }

    /** Runs out of push, tips over and floats back down. */
    private fun shortFlight(now: Float): LaunchPose {
        val maxTilt = 26f
        val reach = 0.55f
        if (now < TURN) {
            val left = 1f - (now - IGNITION) / (TURN - IGNITION)
            val flame = if (now < BURNOUT) 1f else 0f
            val tilt = maxTilt * (1f - left) * (1f - left)
            return LaunchPose(PEAK * (1f - left * left), drift = 0f, tilt, flame, hasParachute = false)
        }
        val fall = (now - TURN) / (1f - TURN)
        val sway = 7f * sin(fall * 4f * PI).toFloat() * (1f - fall)
        val tilt = maxTilt * (1f - fall * 4f).coerceAtLeast(0f) + sway
        return LaunchPose(PEAK * (1f - fall), reach * fall, tilt, flame = 0f, hasParachute = fall < 1f)
    }
}

private val flameCore = Color(0xFFFFF1C2)
private val flameEdge = Color(0xFFFF8A2B)
private val steam = Color(0xFFF4F6FA)
private val canopy = Color(0xFFF08A3C)
private const val ENGINE_BOTTOM = 0.93f
private const val STAND_NOZZLE = 0.74f

internal fun DrawScope.drawSite(
    site: ProjectSite,
    layout: SceneLayout,
    tokens: OrbitColorTokens
) {
    for (part in ProjectArt.onSite(site.project)) {
        drawPart(part, layout.site, part.color, part.stage <= site.delivered, tokens.onSurface)
    }
}

internal fun DrawScope.drawLaunch(
    moment: LaunchMoment,
    layout: SceneLayout,
    seconds: Float,
    tokens: OrbitColorTokens
) {
    val pose = LaunchFlight.pose(moment)
    val site = layout.site
    val (ground, flying) = ProjectArt.onSite(moment.project).partition { it.staysOnGround }
    for (part in ground) drawPart(part, site, part.color, isBuilt = true, ghost = tokens.onSurface)
    val shift = Offset(pose.drift * site.width * 1.6f, -pose.rise * layout.horizonY)
    val craft = site.translate(shift)
    val nozzleShare = if (moment.project == ProjectId.ENGINE_TEST_STAND) STAND_NOZZLE else ENGINE_BOTTOM
    drawSteam(moment.progress, Offset(site.center.x, site.bottom), site.width)
    rotate(pose.tilt, craft.center) {
        if (pose.flame > 0f) {
            val nozzle = Offset(craft.center.x, craft.top + craft.height * nozzleShare)
            val jet = Size(site.width * 0.16f, site.height * 0.42f * pose.flame)
            drawJet(nozzle, jet.width, jet.height, seconds)
        }
        for (part in flying) drawPart(part, craft, part.color, isBuilt = true, ghost = tokens.onSurface)
        if (pose.hasParachute) drawParachute(craft)
    }
}

internal fun DrawScope.drawJet(
    nozzle: Offset,
    width: Float,
    length: Float,
    seconds: Float
) {
    val flicker = 0.88f + 0.12f * sin(seconds * 47f)
    val tip = nozzle.y + length * flicker
    val jet =
        Path().apply {
            moveTo(nozzle.x - width / 2f, nozzle.y)
            quadraticTo(nozzle.x - width * 0.6f, nozzle.y + length * 0.4f, nozzle.x, tip)
            quadraticTo(nozzle.x + width * 0.6f, nozzle.y + length * 0.4f, nozzle.x + width / 2f, nozzle.y)
            close()
        }
    drawPath(jet, Brush.verticalGradient(listOf(flameCore, flameEdge, Color.Transparent), nozzle.y, tip))
}

internal fun DrawScope.drawSteam(
    progress: Float,
    base: Offset,
    width: Float,
    color: Color = steam
) {
    val puffs = 9
    val fade = (minOf(progress * 6f, (1f - progress) * 2f)).coerceIn(0f, 1f)
    for (puff in 0 until puffs) {
        val side = (puff - (puffs - 1) / 2f) / puffs
        val spread = 0.6f + 2.2f * progress
        val spot = base + Offset(side * width * spread, -width * 0.05f * (puff % 3))
        val size = width * (0.10f + 0.10f * progress + 0.03f * (puff % 2))
        val alpha = 0.5f * fade
        drawCircle(color.copy(alpha = alpha), size, spot)
    }
}

private fun DrawScope.drawParachute(craft: Rect) {
    val wide = craft.width * 0.9f
    val dome = Rect(Offset(craft.center.x - wide / 2f, craft.top - wide * 0.62f), Size(wide, wide * 0.8f))
    val halfTurn = 180f
    val line = 1f
    val knot = Offset(craft.center.x, craft.top + craft.height * 0.18f)
    val rim = dome.center.y
    for (x in listOf(dome.left, dome.center.x, dome.right)) drawLine(steam, Offset(x, rim), knot, line)
    drawArc(canopy, halfTurn, halfTurn, useCenter = true, topLeft = dome.topLeft, size = dome.size)
}
