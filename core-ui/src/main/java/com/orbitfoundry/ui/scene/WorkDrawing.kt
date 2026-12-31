package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.ui.canvas.SceneClock
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private const val FULL_TURN = (2.0 * PI).toFloat()

private val fireCore = Color(0xFFFFE9A8)
private val fireEdge = Color(0xFFFF8A2B)
private val weldLight = Color(0xFFD9F4FF)
internal val coolLight = Color(0xFF7DF3FF)
private val dust = Color(0xFFCBA777)
private val rock = Color(0xFF8A6A48)
private val warmAir = Color(0xFFFFB27A)

/** Below this a building counts as standing still. */
internal const val SLOWEST_SHOWN = 0.02f
private val extractorVents = listOf(Offset(0.395f, 0.08f), Offset(0.475f, 0.045f))
private val chimneys = listOf(Offset(0.40f, 0.07f), Offset(0.585f, 0.145f))

/** The moment in a building's own time. It passes more slowly in a building that is slowed down. */
internal class WorkMoment(
    val pad: Int,
    clock: SceneClock
) {
    /** Starts elsewhere on each pad, so that neighbours don't move in step. */
    val time = clock.worked(pad) + pad * 1.37f
    val pace = clock.pace(pad)
}

/** A place on a building's picture, in shares of its sides. */
internal fun Rect.spot(
    x: Float,
    y: Float
) = Offset(left + x * width, top + y * height)

/** Looks random but is the same for the same number. */
internal fun noise(number: Float): Float {
    val scrambled = sin(number * 12.9898f) * 43_758.547f
    return scrambled - floor(scrambled)
}

/** What moves on a building while it works. The places fit the pictures. */
internal fun DrawScope.drawWork(
    building: BuildingView,
    moment: WorkMoment,
    frame: Rect
) {
    if (moment.pace < SLOWEST_SHOWN) return
    val extra = building.milestones
    when (building.type) {
        ModuleType.ORE_EXTRACTOR -> {
            for (vent in extractorVents) drawSmoke(frame.spot(vent.x, vent.y), frame, moment, puffs = 2)
            drawDigging(frame, moment, extra)
        }
        ModuleType.ALLOY_SMELTER -> {
            for (chimney in chimneys) drawSmoke(frame.spot(chimney.x, chimney.y), frame, moment, puffs = 2 + extra)
            drawFurnace(frame, moment, extra)
        }
        ModuleType.COMPONENT_FAB -> drawLab(frame, moment, extra)
        ModuleType.HULL_SHIPYARD -> drawWelding(frame, moment, extra)
        ModuleType.FUEL_REFINERY -> drawFlare(frame, moment, extra)
        ModuleType.SOLAR_ARRAY -> drawGlint(frame, moment, extra)
        ModuleType.RADIATOR_FIN -> drawWarmAir(frame, moment, extra)
        ModuleType.LAUNCH_PAD, null -> Unit
        // They come from newer worlds and look the same everywhere.
        else -> drawLitWork(building, moment, frame)
    }
}

internal fun DrawScope.drawGlow(
    center: Offset,
    radius: Float,
    color: Color,
    alpha: Float
) {
    val brush = Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center, radius)
    drawCircle(brush, radius, center, blendMode = BlendMode.Plus)
}

private fun DrawScope.drawSmoke(
    mouth: Offset,
    frame: Rect,
    moment: WorkMoment,
    puffs: Int
) {
    val perSec = 0.28f
    for (puff in 0 until puffs) {
        val progress = (moment.time * perSec + puff.toFloat() / puffs + mouth.x) % 1f
        val alpha = 0.34f * moment.pace * (1f - progress) * (progress * 8f).coerceAtMost(1f)
        val sway = sin((progress + puff) * 5f) * 0.02f
        val spot = mouth + Offset((progress * 0.13f + sway) * frame.width, -0.30f * progress * frame.height)
        val size = frame.width * (0.030f + 0.065f * progress)
        drawCircle(Color.White.copy(alpha = alpha), size, spot)
    }
}

/** Rocks jump out of the pit and dust hangs over it. */
private fun DrawScope.drawDigging(
    frame: Rect,
    moment: WorkMoment,
    extra: Int
) {
    val pit = frame.spot(0.49f, 0.73f)
    val clouds = 4
    for (cloud in 0 until clouds) {
        val progress = (moment.time * 0.45f + cloud.toFloat() / clouds) % 1f
        val side = if (cloud % 2 == 0) -1f else 1f
        val spot = pit + Offset(side * (0.05f + 0.20f * progress) * frame.width, -0.07f * progress * frame.height)
        val alpha = 0.42f * (1f - progress) * moment.pace
        val size = frame.width * (0.035f + 0.06f * progress)
        drawCircle(dust.copy(alpha = alpha), size, spot)
    }
    val rocks = 5 + extra * 2
    for (nth in 0 until rocks) {
        val turn = moment.time * 0.85f + nth.toFloat() / rocks
        val progress = turn % 1f
        val seed = floor(turn) * 7f + nth
        val reach = (noise(seed) - 0.5f) * 0.72f
        val height = 0.16f + 0.16f * noise(seed + 3f)
        val rise = 4f * progress * (1f - progress) * height - progress * 0.07f
        val spot = pit + Offset(reach * progress * frame.width, -rise * frame.height)
        val size = frame.width * (0.011f + 0.013f * noise(seed + 5f))
        val alpha = ((1f - progress) * 5f).coerceAtMost(1f)
        drawCircle(rock.copy(alpha = alpha), size, spot)
        val shine = spot - Offset(size * 0.3f, size * 0.3f)
        drawCircle(dust.copy(alpha = alpha), size / 2f, shine)
    }
}

/** The fire breathes, and embers rise from it. */
private fun DrawScope.drawFurnace(
    frame: Rect,
    moment: WorkMoment,
    extra: Int
) {
    val mouth = frame.spot(0.30f, 0.67f)
    val flicker = 0.75f + 0.15f * sin(moment.time * 7f) + 0.10f * sin(moment.time * 17f)
    val glow = 0.55f * moment.pace * flicker
    val halo = frame.width * (0.17f + 0.02f * extra)
    drawGlow(mouth, halo, fireEdge, glow)
    val tongues = 3
    val breadth = frame.width * 0.022f
    for (tongue in 0 until tongues) {
        val sway = sin(moment.time * (5f + tongue) + tongue * 2f)
        val height = frame.height * (0.055f + 0.025f * sway) * moment.pace
        val foot = mouth + Offset((tongue - 1) * 0.045f * frame.width, (0.055f + tongue * 0.016f) * frame.height)
        drawFlame(foot, height, breadth, sway)
    }
    val embers = 3 + extra * 2
    val ember = frame.width * 0.008f
    for (nth in 0 until embers) {
        val turn = moment.time * 0.7f + nth.toFloat() / embers
        val progress = turn % 1f
        val seed = floor(turn) * 5f + nth
        val drift = (noise(seed) - 0.7f) * 0.22f * progress
        val spot = mouth + Offset(drift * frame.width, -0.24f * progress * frame.height)
        val alpha = (1f - progress) * moment.pace
        drawCircle(fireCore.copy(alpha = alpha), ember, spot)
    }
}

private fun DrawScope.drawFlame(
    foot: Offset,
    height: Float,
    halfWidth: Float,
    sway: Float
) {
    val tip = foot + Offset(sway * halfWidth * 0.8f, -height)
    val bulge = height * 0.35f

    fun flame(share: Float) =
        Path().apply {
            val half = halfWidth * share
            val top = foot + (tip - foot) * share
            moveTo(foot.x - half, foot.y)
            quadraticTo(foot.x - half, foot.y - bulge * share, top.x, top.y)
            quadraticTo(foot.x + half, foot.y - bulge * share, foot.x + half, foot.y)
            close()
        }
    val inner = 0.55f
    drawPath(flame(1f), fireEdge)
    drawPath(flame(inner), fireCore)
}

/** Light moves behind the window while something is being printed. */
private fun DrawScope.drawLab(
    frame: Rect,
    moment: WorkMoment,
    extra: Int
) {
    val pulse = 0.5f + 0.5f * sin(moment.time * 2.4f)
    val window = frame.spot(0.33f, 0.50f)
    val halo = frame.width * 0.20f
    val glow = (0.16f + 0.16f * pulse) * moment.pace
    drawGlow(window, halo, coolLight, glow)
    val beams = 1 + extra
    val beamWidth = frame.width * 0.008f
    val touch = frame.width * 0.05f
    for (beam in 0 until beams) {
        val along = 0.5f + 0.5f * sin(moment.time * (1.7f + beam * 0.6f) + beam * 2f)
        val head = frame.spot(0.35f + 0.09f * along, 0.43f + 0.03f * along)
        val work = head + Offset(0f, frame.height * 0.09f)
        val alpha = 0.85f * moment.pace
        drawLine(coolLight.copy(alpha = alpha), head, work, beamWidth, StrokeCap.Round)
        drawGlow(work, touch, Color.White, alpha)
    }
}

/** Short bursts of sparks with pauses between them, as a welder works. */
private fun DrawScope.drawWelding(
    frame: Rect,
    moment: WorkMoment,
    extra: Int
) {
    val shift = moment.time * 0.55f
    val burst = shift % 1f
    val welding = 0.72f
    if (burst > welding) return
    val spots = listOf(0.50f to 0.47f, 0.54f to 0.54f, 0.55f to 0.62f)
    val (x, y) = spots[floor(shift).toInt() % spots.size]
    val point = frame.spot(x, y)
    val flicker = 0.6f + 0.4f * noise(floor(moment.time * 24f))
    val halo = frame.width * 0.13f
    val glow = 0.9f * flicker * moment.pace
    drawGlow(point, halo, weldLight, glow)
    val sparks = 7 + extra * 3
    val thickness = frame.width * 0.008f
    for (nth in 0 until sparks) {
        val turn = moment.time * 2.1f + nth.toFloat() / sparks
        val progress = turn % 1f
        val seed = floor(turn) * 11f + nth
        val angle = noise(seed) * FULL_TURN
        val reach = frame.width * (0.06f + 0.10f * noise(seed + 2f)) * progress
        val fall = frame.height * 0.12f * progress * progress
        val spot = point + Offset(cos(angle) * reach, sin(angle) * reach * 0.8f + fall)
        val tail = Offset(cos(angle), sin(angle)) * (frame.width * 0.018f)
        val color = fireCore.copy(alpha = (1f - progress) * moment.pace)
        drawLine(color, spot - tail, spot, thickness, StrokeCap.Round)
    }
}

/** The flame on top of the tower. */
private fun DrawScope.drawFlare(
    frame: Rect,
    moment: WorkMoment,
    extra: Int
) {
    val foot = frame.spot(0.737f, 0.115f)
    val sway = sin(moment.time * 6f) * 0.7f + sin(moment.time * 13f) * 0.3f
    val height = frame.height * (0.11f + 0.018f * extra + 0.018f * sway) * (0.4f + 0.6f * moment.pace)
    val halo = frame.width * 0.13f
    val breadth = frame.width * 0.034f
    drawGlow(foot - Offset(0f, height / 2f), halo, fireEdge, moment.pace / 2f)
    drawFlame(foot, height, breadth, sway)
    drawSmoke(foot - Offset(0f, height), frame, moment, puffs = 2)
}

private val leftPanel = listOf(0.26f to 0.09f, 0.50f to 0.18f, 0.32f to 0.47f, 0.06f to 0.36f)
private val rightPanel = listOf(0.70f to 0.26f, 0.94f to 0.36f, 0.75f to 0.63f, 0.50f to 0.53f)

/** A band of sunlight that wanders over the panels now and then. */
private fun DrawScope.drawGlint(
    frame: Rect,
    moment: WorkMoment,
    extra: Int
) {
    val period = 5.2f / (1f + extra * 0.25f)
    val sweep = 0.38f
    val progress = (moment.time % period) / period / sweep
    if (progress > 1f) return
    val middle = frame.left + frame.width * (progress * 1.4f - 0.2f)
    val half = frame.width * 0.09f
    val lean = frame.height * 0.35f
    val alpha = 0.55f * sin(progress * PI.toFloat())
    val shine = listOf(Color.Transparent, Color.White.copy(alpha = alpha), Color.Transparent)
    val from = Offset(middle - half, frame.top)
    val to = Offset(middle + half, frame.top + lean / 2f)
    val brush = Brush.linearGradient(shine, from, to)
    for (panel in listOf(leftPanel, rightPanel)) {
        val outline =
            Path().apply {
                panel.forEachIndexed { nth, (x, y) ->
                    val corner = frame.spot(x, y)
                    if (nth == 0) moveTo(corner.x, corner.y) else lineTo(corner.x, corner.y)
                }
                close()
            }
        clipPath(outline) { drawRect(brush, frame.topLeft, frame.size) }
    }
}

/** Warm air wavers above the fins, more of it the more heat there is to carry off. */
private fun DrawScope.drawWarmAir(
    frame: Rect,
    moment: WorkMoment,
    extra: Int
) {
    val slot = 0.5f + 0.5f * sin(moment.time * 1.8f)
    val glow = (0.18f + 0.18f * slot) * moment.pace
    val fins = frame.spot(0.58f, 0.32f)
    val halo = frame.width * 0.22f
    drawGlow(fins, halo, warmAir, glow)
    val strands = 4 + extra
    val steps = 8
    for (strand in 0 until strands) {
        val progress = (moment.time * 0.35f + strand * 0.37f) % 1f
        val x = 0.36f + 0.34f * strand / (strands - 1f)
        val alpha = 0.55f * moment.pace * sin(progress * PI.toFloat())
        val path = Path()
        for (step in 0..steps) {
            val up = step.toFloat() / steps
            val wave = sin(up * 7f + moment.time * 3f + strand) * 0.016f
            val point = frame.spot(x + wave, 0.12f - progress * 0.16f - up * 0.11f)
            if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        val line = Stroke(frame.width * 0.012f, cap = StrokeCap.Round)
        drawPath(path, warmAir.copy(alpha = alpha), style = line)
    }
}
