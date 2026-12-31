package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.ui.canvas.drawProceduralBody
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.sin

/** The colors of one world by day. [Tone] fits them to the theme. */
private class Palette(
    val skyLow: Color,
    val far: Color,
    val near: Color,
    val groundTop: Color,
    val groundBottom: Color,
    val plantDark: Color,
    val plantLight: Color,
    val road: Color
)

private val EARTH_PALETTE =
    Palette(
        skyLow = Color(0xFF8FD3E8),
        far = Color(0xFF6F9FB4),
        near = Color(0xFF4F8A78),
        groundTop = Color(0xFF7DB56B),
        groundBottom = Color(0xFF4E8A4C),
        plantDark = Color(0xFF2F6B43),
        plantLight = Color(0xFF5FA85A),
        road = Color(0xFFD9C9A3)
    )

private val MOON_PALETTE =
    Palette(
        skyLow = Color(0xFF2A3350),
        far = Color(0xFF8A93A6),
        near = Color(0xFF747E93),
        groundTop = Color(0xFFB4BCCB),
        groundBottom = Color(0xFF7E889C),
        plantDark = Color(0xFF5C6579),
        plantLight = Color(0xFF9CA6B8),
        road = Color(0xFFD5DAE4)
    )

/** Each district has its own ground, so it can be recognized without reading its sign. */
private val districtGround: Map<DistrictId, Pair<Color, Color>> =
    mapOf(
        DistrictId.EARTH_QUARRY to (Color(0xFFC79A63) to Color(0xFF9C6F43)),
        DistrictId.EARTH_FOUNDRY_ROW to (Color(0xFF9AA3AE) to Color(0xFF6E7885)),
        DistrictId.EARTH_POWER_RIDGE to (Color(0xFFA9C66B) to Color(0xFF7EA04E)),
        DistrictId.EARTH_SPACEPORT to (Color(0xFFCBD0D3) to Color(0xFF9AA2A8)),
        DistrictId.MOON_MARE to (Color(0xFF8C95A8) to Color(0xFF666F84)),
        DistrictId.MOON_WORKS to (Color(0xFFA3ABBB) to Color(0xFF7A8397)),
        DistrictId.MOON_BRIGHT_RIDGE to (Color(0xFFE3E6EC) to Color(0xFFB7BECB))
    )

/** Blends a daytime color with the theme: evening for the dark themes, clear morning for the light one. */
internal class Tone(private val tokens: OrbitColorTokens) {
    private val amount =
        when {
            !tokens.isDark -> 0.06f
            tokens.background == Color.Black -> 0.42f
            else -> 0.30f
        }

    fun of(color: Color): Color = lerp(color, tokens.background, amount)
}

private const val PLOT_CORNER = 26f
private const val EDGE = 3f
private const val RIDGE_STEPS = 96
private const val PLANT_SEED = 40127L
private const val PLANTS_BETWEEN = 34
private const val PLANTS_PER_CLOSED_PLOT = 14
private const val CLOSED_ALPHA = 0.30f
private const val TERRACES = 3
private const val FURROWS = 5

/** Everything that stands still: sky, hills, roads and the ground of each district. */
fun DrawScope.drawTerrain(
    bodyId: BodyId,
    layout: SceneLayout,
    openDistricts: Set<DistrictId>,
    tokens: OrbitColorTokens
) {
    val palette = if (bodyId == BodyId.EARTH) EARTH_PALETTE else MOON_PALETTE
    val tone = Tone(tokens)
    drawSky(bodyId, layout, palette, tone, tokens)
    drawRidge(layout, tone.of(palette.far), lift = 0.42f, wobble = 0.20f, waves = 1.6f, shift = 0.7f)
    drawRidge(layout, tone.of(palette.near), lift = 0.16f, wobble = 0.13f, waves = 2.7f, shift = 2.1f)
    val ground = Rect(0f, layout.horizonY, layout.size.width, layout.size.height)
    drawRect(
        brush =
            Brush.verticalGradient(
                listOf(tone.of(palette.groundTop), tone.of(palette.groundBottom)),
                startY = ground.top,
                endY = ground.bottom
            ),
        topLeft = ground.topLeft,
        size = ground.size
    )
    drawRoads(layout, tone.of(palette.road))
    drawPlants(ground, PLANTS_BETWEEN, PLANT_SEED, palette, tone, layout)
    for (plot in layout.plots) {
        val open = plot.id in openDistricts
        drawPlot(plot, open, tone)
        if (!open) {
            drawPlants(plot.bounds, PLANTS_PER_CLOSED_PLOT, PLANT_SEED + plot.id.ordinal, palette, tone, layout)
        }
    }
}

private fun DrawScope.drawSky(
    bodyId: BodyId,
    layout: SceneLayout,
    palette: Palette,
    tone: Tone,
    tokens: OrbitColorTokens
) {
    val low = tone.of(palette.skyLow)
    val high = if (tokens.isDark) tokens.background else lerp(low, tokens.primaryAccent, 0.18f)
    val sky = Size(layout.size.width, layout.horizonY + 1f)
    drawRect(brush = Brush.verticalGradient(listOf(high, low), startY = 0f, endY = layout.horizonY), size = sky)
    if (tokens.isDark) drawStars(layout, tokens)
    // The next world hangs in the sky from the first minute, out of reach.
    val neighbor = if (bodyId == BodyId.EARTH) BodyId.MOON else BodyId.EARTH
    val radius = layout.horizonY * 0.17f
    val spot = Offset(layout.size.width * 0.86f, layout.horizonY * 0.30f)
    drawProceduralBody(neighbor, spot, radius, unlocked = true, tokens = tokens)
}

private fun DrawScope.drawStars(
    layout: SceneLayout,
    tokens: OrbitColorTokens
) {
    val count = 40
    val dimmest = 0.18f
    val range = 0.5f
    var rng = PLANT_SEED
    repeat(count) {
        val (x, afterX) = DeterministicRng.nextDouble(rng)
        val (y, afterY) = DeterministicRng.nextDouble(afterX)
        val (glow, next) = DeterministicRng.nextDouble(afterY)
        rng = next
        // Fewer and fainter towards the bright horizon.
        val height = (y * y).toFloat()
        val alpha = (dimmest + glow.toFloat() * range) * (1f - height)
        val spot = Offset(x.toFloat() * layout.size.width, height * layout.horizonY)
        drawCircle(tokens.starTint.copy(alpha = alpha), radius = 0.6f + glow.toFloat(), center = spot)
    }
}

private fun DrawScope.drawRidge(
    layout: SceneLayout,
    color: Color,
    lift: Float,
    wobble: Float,
    waves: Float,
    shift: Float
) {
    val fullTurn = (2.0 * PI).toFloat()
    val detail = 2.9f
    val detailShare = 0.35f
    val path =
        Path().apply {
            moveTo(0f, layout.horizonY + 1f)
            for (step in 0..RIDGE_STEPS) {
                val along = step.toFloat() / RIDGE_STEPS
                val angle = along * waves * fullTurn + shift
                val wave = sin(angle) + detailShare * sin(angle * detail)
                lineTo(along * layout.size.width, layout.horizonY * (1f - lift - wobble * wave))
            }
            lineTo(layout.size.width, layout.horizonY + 1f)
            close()
        }
    drawPath(path, color)
}

/** One road from front to back that passes every district. */
private fun DrawScope.drawRoads(
    layout: SceneLayout,
    color: Color
) {
    val stops = layout.plots.map { it.bounds.center }
    val path =
        Path().apply {
            moveTo(layout.size.width / 2f, layout.size.height)
            for (stop in stops.reversed()) lineTo(stop.x, stop.y)
        }
    val width = layout.padRadius * 0.5f
    val alpha = 0.55f
    drawPath(path, color.copy(alpha = alpha), style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawPlot(
    plot: DistrictPlot,
    open: Boolean,
    tone: Tone
) {
    val (light, dark) = districtGround.getValue(plot.id)
    val corner = CornerRadius(PLOT_CORNER)
    val alpha = if (open) 1f else CLOSED_ALPHA
    val top = plot.bounds.topLeft
    val size = plot.bounds.size
    if (open) {
        // A darker edge underneath gives the ground some thickness.
        val edgeShade = 0.35f
        drawRoundRect(tone.of(lerp(dark, Color.Black, edgeShade)), top + Offset(0f, EDGE), size, corner)
    }
    drawRoundRect(
        brush =
            Brush.verticalGradient(
                listOf(tone.of(light).copy(alpha = alpha), tone.of(dark).copy(alpha = alpha)),
                startY = plot.bounds.top,
                endY = plot.bounds.bottom
            ),
        topLeft = top,
        size = size,
        cornerRadius = corner
    )
    if (open) drawPlotMarks(plot, tone.of(dark), tone.of(light))
}

/** Terraces, floor slabs, rows or a runway, depending on the district. */
private fun DrawScope.drawPlotMarks(
    plot: DistrictPlot,
    dark: Color,
    light: Color
) {
    val area = plot.bounds
    val faint = 0.45f
    val thin = 1.5f
    val outline = Path().apply { addRoundRect(RoundRect(area, CornerRadius(PLOT_CORNER))) }
    clipPath(outline) {
        when (plot.id) {
            DistrictId.EARTH_QUARRY, DistrictId.MOON_MARE ->
                for (ring in 1..TERRACES) {
                    val inset = area.height * 0.13f * ring
                    drawOval(
                        color = dark.copy(alpha = faint),
                        topLeft = area.topLeft + Offset(inset, inset),
                        size = Size(area.width - inset * 2f, area.height - inset * 2f),
                        style = Stroke(thin * 2f)
                    )
                }
            DistrictId.EARTH_POWER_RIDGE, DistrictId.MOON_BRIGHT_RIDGE ->
                for (row in 1..FURROWS) {
                    val y = area.top + area.height * row / (FURROWS + 1f)
                    drawLine(dark.copy(alpha = faint), Offset(area.left, y), Offset(area.right, y - PLOT_CORNER), thin)
                }
            DistrictId.EARTH_SPACEPORT -> {
                val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
                val y = area.bottom - 10f
                drawLine(light, Offset(area.left, y), Offset(area.right, y), thin * 2f, pathEffect = dash)
            }
            else -> {
                val slab = area.width / plot.padIndices.size
                for (nth in 1 until plot.padIndices.size) {
                    val x = area.left + slab * nth
                    drawLine(dark.copy(alpha = faint), Offset(x, area.top), Offset(x, area.bottom), thin)
                }
            }
        }
    }
}

/** Trees on Earth, boulders on the Moon. Kept off open districts by being drawn before them. */
private fun DrawScope.drawPlants(
    area: Rect,
    count: Int,
    seed: Long,
    palette: Palette,
    tone: Tone,
    layout: SceneLayout
) {
    val dark = tone.of(palette.plantDark)
    val lit = tone.of(palette.plantLight)
    val shade = Color.Black.copy(alpha = 0.16f)
    val smallest = layout.padRadius * 0.13f
    val spots = mutableListOf<Pair<Offset, Float>>()
    var rng = seed
    repeat(count) {
        val (x, afterX) = DeterministicRng.nextDouble(rng)
        val (y, afterY) = DeterministicRng.nextDouble(afterX)
        val (extra, next) = DeterministicRng.nextDouble(afterY)
        rng = next
        val spot = Offset(area.left + x.toFloat() * area.width, area.top + y.toFloat() * area.height)
        spots.add(spot to smallest * (1f + extra.toFloat()))
    }
    // From back to front, so nearer ones overlap those behind them.
    for ((spot, radius) in spots.sortedBy { it.first.y }) {
        val base = spot + Offset(-radius, radius * 0.55f)
        val shadow = Size(radius * 2.2f, radius * 0.8f)
        val glint = Offset(radius * 0.22f, radius * 0.28f)
        val litRadius = radius * 0.62f
        drawOval(shade, base, shadow)
        drawCircle(dark, radius, spot)
        drawCircle(lit, litRadius, spot - glint)
    }
}
