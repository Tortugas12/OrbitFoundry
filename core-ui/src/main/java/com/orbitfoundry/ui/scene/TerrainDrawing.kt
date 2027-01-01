package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** The colors of one world by day. */
private const val OUTLINE_STEP = 1.7f

internal class Palette(
    val far: Color,
    val near: Color,
    val groundTop: Color,
    val groundBottom: Color,
    val plantDark: Color,
    val plantLight: Color,
    /** Trodden ground around the silo. */
    val floor: Color
)

private val EARTH_PALETTE =
    Palette(
        far = Color(0xFF6F9FB4),
        near = Color(0xFF4F8A78),
        groundTop = Color(0xFF7DB56B),
        groundBottom = Color(0xFF4E8A4C),
        plantDark = Color(0xFF2F6B43),
        plantLight = Color(0xFF5FA85A),
        floor = Color(0xFFD9C9A3)
    )

private val MOON_PALETTE =
    Palette(
        far = Color(0xFF8A93A6),
        near = Color(0xFF747E93),
        groundTop = Color(0xFFB4BCCB),
        groundBottom = Color(0xFF7E889C),
        plantDark = Color(0xFF5C6579),
        plantLight = Color(0xFF9CA6B8),
        floor = Color(0xFFD5DAE4)
    )

private val MARS_PALETTE =
    Palette(
        far = Color(0xFFB9785A),
        near = Color(0xFF9E5A3E),
        groundTop = Color(0xFFD08A5E),
        groundBottom = Color(0xFFA45A38),
        plantDark = Color(0xFF7E4230),
        plantLight = Color(0xFFC07A55),
        floor = Color(0xFFE9C3A0)
    )

/** There are no hills here and no ground between the rocks, so only the rocks themselves have a color. */
private val BELT_PALETTE =
    Palette(
        far = Color(0xFF4A4650),
        near = Color(0xFF5B5550),
        groundTop = Color(0xFF9B9189),
        groundBottom = Color(0xFF625A54),
        plantDark = Color(0xFF4B443F),
        plantLight = Color(0xFFB3A89E),
        floor = Color(0xFFB9AFA5)
    )

private val EUROPA_PALETTE =
    Palette(
        far = Color(0xFF8FB0C4),
        near = Color(0xFF7C9FB5),
        groundTop = Color(0xFFCFE3EC),
        groundBottom = Color(0xFF93B4C6),
        plantDark = Color(0xFF7FA3B8),
        plantLight = Color(0xFFE6F6FC),
        floor = Color(0xFFE9F4F8)
    )

private fun paletteOf(bodyId: BodyId): Palette =
    when (bodyId) {
        BodyId.EARTH -> EARTH_PALETTE
        BodyId.MOON -> MOON_PALETTE
        BodyId.MARS -> MARS_PALETTE
        BodyId.BELT -> BELT_PALETTE
        BodyId.EUROPA -> EUROPA_PALETTE
    }

/** Each district has its own ground, so it can be recognized without reading its sign. */
internal val districtGround: Map<DistrictId, Pair<Color, Color>> =
    mapOf(
        DistrictId.EARTH_QUARRY to (Color(0xFFC79A63) to Color(0xFF9C6F43)),
        DistrictId.EARTH_FOUNDRY_ROW to (Color(0xFF9AA3AE) to Color(0xFF6E7885)),
        DistrictId.EARTH_POWER_RIDGE to (Color(0xFFA9C66B) to Color(0xFF7EA04E)),
        DistrictId.EARTH_SPACEPORT to (Color(0xFFCBD0D3) to Color(0xFF9AA2A8)),
        DistrictId.MOON_MARE to (Color(0xFF8C95A8) to Color(0xFF666F84)),
        DistrictId.MOON_WORKS to (Color(0xFFA3ABBB) to Color(0xFF7A8397)),
        DistrictId.MOON_BRIGHT_RIDGE to (Color(0xFFE3E6EC) to Color(0xFFB7BECB)),
        DistrictId.MARS_DUNES to (Color(0xFFE2A468) to Color(0xFFB87443)),
        DistrictId.MARS_CANYON to (Color(0xFFA5644B) to Color(0xFF7C4334)),
        DistrictId.MARS_WINDY_RIM to (Color(0xFFDDB48F) to Color(0xFFB5835F)),
        DistrictId.MARS_PORT to (Color(0xFFCDB2A2) to Color(0xFF9C7D6E)),
        DistrictId.BELT_NEAR_ROCKS to (Color(0xFFA2968B) to Color(0xFF6A6058)),
        DistrictId.BELT_WORKS to (Color(0xFF8F969F) to Color(0xFF5B626B)),
        DistrictId.BELT_DOCK to (Color(0xFFB3AEA7) to Color(0xFF77726C)),
        DistrictId.BELT_FAR_ROCKS to (Color(0xFF9A8279) to Color(0xFF5F4C47)),
        DistrictId.EUROPA_ICE_FIELD to (Color(0xFFBFE4F2) to Color(0xFF7FB3CB)),
        DistrictId.EUROPA_RIDGE to (Color(0xFFB4C3CF) to Color(0xFF8397A8)),
        DistrictId.EUROPA_RIFT to (Color(0xFFB08F82) to Color(0xFF7A5D55)),
        DistrictId.EUROPA_HARBOR to (Color(0xFFDDE8ED) to Color(0xFFA9BCC6))
    )

/** Puts a color of the land into the light of the hour. */
internal class Tone(private val tint: Color) {
    fun of(color: Color): Color =
        Color(color.red * tint.red, color.green * tint.green, color.blue * tint.blue, color.alpha)
}

private val sunlit = Tone(Color.White)

private val nightHaze = Color(0xFF16203F)
private const val HAZE = 0.6f
private val stormDust = Color(0xFFD08A58)
private const val DUST_FAR = 0.85f
private const val DUST_NEAR = 0.45f
private const val OUTLINE_STEPS = 144
private const val GROUND_LAYERS = 9
private const val OPEN_LAYER_ALPHA = 0.27f
private const val CLOSED_LAYER_ALPHA = 0.045f
private const val SPECKS = 60
private const val TUFT_INSET = 0.055f
private const val RIDGE_STEPS = 96

/** With a runway. */
private val ports = setOf(DistrictId.EARTH_SPACEPORT, DistrictId.MARS_PORT, DistrictId.EUROPA_HARBOR)
private const val PLANT_SEED = 40127L
private const val PLANTS_BETWEEN = 34
private const val PLANTS_PER_CLOSED_PLOT = 14
private const val TERRACES = 3
private const val SILO_FOOT = 0.35f

/** Everything that stands still below the sky: hills, plants and the ground of each district. */
fun DrawScope.drawTerrain(
    bodyId: BodyId,
    layout: SceneLayout,
    openDistricts: Set<DistrictId>,
    light: SceneLight
) {
    val palette = paletteOf(bodyId)
    if (light.isInSpace) {
        drawRockField(layout, openDistricts, palette)
        return
    }
    val tone = Tone(light.tint)
    // Far hills fade into the night sky behind them.
    val dust = tone.of(stormDust)
    val far = lerp(lerp(tone.of(palette.far), nightHaze, HAZE * light.night), dust, DUST_FAR * light.haze)
    val near = lerp(tone.of(palette.near), dust, DUST_NEAR * light.haze)
    drawRidge(layout, far, lift = 0.42f, wobble = 0.20f, waves = 1.6f, shift = 0.7f)
    drawRidge(layout, near, lift = 0.16f, wobble = 0.13f, waves = 2.7f, shift = 2.1f)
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
    if (bodyId == BodyId.EUROPA) drawCracks(ground, layout.padRadius)
    drawPlants(ground, PLANTS_BETWEEN, PLANT_SEED, palette, tone, layout)
    val silo = layout.silo
    drawFloor(Offset(silo.center.x, silo.bottom - silo.height * SILO_FOOT), silo.width / 2f, tone.of(palette.floor))
    for (plot in layout.plots) {
        val open = plot.id in openDistricts
        val plotTone = if (Districts.def(plot.id).isAlwaysSunny) sunlit else tone
        drawPlot(plot, open, palette, plotTone, layout)
        if (!open) {
            drawPlants(plot.bounds, PLANTS_PER_CLOSED_PLOT, PLANT_SEED + plot.id.ordinal, palette, tone, layout)
        }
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

/**
 * The rim of a district: a rounded shape with an uneven edge. [inset] moves it towards the middle. It never leaves the
 * district's bounds.
 */
internal fun plotOutline(
    plot: DistrictPlot,
    inset: Float = 0f,
    roughness: Float = 1f
): Path = unevenOutline(plot.bounds, plot.outlineShift, inset, roughness)

internal val DistrictPlot.outlineShift: Float
    get() = id.ordinal * OUTLINE_STEP

/** Each [shift] gives another edge. */
internal fun unevenOutline(
    area: Rect,
    shift: Float,
    inset: Float = 0f,
    roughness: Float = 1f
): Path {
    val squareness = 0.58f
    val fullTurn = (2.0 * PI).toFloat()
    return Path().apply {
        for (step in 0 until OUTLINE_STEPS) {
            val angle = step * fullTurn / OUTLINE_STEPS
            val broad = sin(angle * 3f + shift) * 0.026f
            val middling = sin(angle * 8f + shift * 2f) * 0.016f * roughness
            val fine = sin(angle * 19f + shift * 5f) * 0.006f * roughness
            val reach = 0.95f - inset + broad + middling + fine
            val across = sign(cos(angle)) * abs(cos(angle)).pow(squareness)
            val down = sign(sin(angle)) * abs(sin(angle)).pow(squareness)
            val x = area.center.x + across * reach * area.width / 2f
            val y = area.center.y + down * reach * area.height / 2f
            if (step == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/** Worn ground that fades into the grass around it, layer by layer. */
private fun DrawScope.drawPlot(
    plot: DistrictPlot,
    open: Boolean,
    palette: Palette,
    tone: Tone,
    layout: SceneLayout
) {
    val (light, dark) = districtGround.getValue(plot.id)
    val soil = 0.22f
    val top = tone.of(lerp(light, palette.groundTop, soil))
    val bottom = tone.of(lerp(dark, palette.groundBottom, soil))
    val brush = Brush.verticalGradient(listOf(top, bottom), startY = plot.bounds.top, endY = plot.bounds.bottom)
    val alpha = if (open) OPEN_LAYER_ALPHA else CLOSED_LAYER_ALPHA
    val step = 0.022f
    for (layer in 0 until GROUND_LAYERS) drawPath(plotOutline(plot, layer * step), brush, alpha)
    if (!open) return
    drawPlotMarks(plot, bottom, top, layout)
    drawSpecks(plot, bottom, top)
    // Nothing grows in over the ice.
    if (palette !== EUROPA_PALETTE) drawTufts(plot, tone.of(palette.plantLight), tone.of(palette.plantDark))
}

/** Dug steps, worn floors or a runway, depending on the district. */
private fun DrawScope.drawPlotMarks(
    plot: DistrictPlot,
    dark: Color,
    light: Color,
    layout: SceneLayout
) {
    val area = plot.bounds
    val faint = 0.40f
    val line = 2f
    when (plot.id) {
        DistrictId.EARTH_QUARRY, DistrictId.MOON_MARE, DistrictId.MARS_DUNES, DistrictId.EUROPA_ICE_FIELD ->
            for (ring in 1..TERRACES) {
                val inset = 0.09f + ring * 0.13f
                val step = plotOutline(plot, inset, roughness = 0.3f)
                val shade = lerp(dark, Color.Black, 0.25f)
                translate(top = line) { drawPath(step, light.copy(alpha = faint), style = Stroke(line)) }
                drawPath(step, shade.copy(alpha = faint), style = Stroke(line * 2f))
            }
        DistrictId.EARTH_POWER_RIDGE, DistrictId.MOON_BRIGHT_RIDGE, DistrictId.MARS_WINDY_RIM, DistrictId.EUROPA_RIFT ->
            for (ring in 1..TERRACES) {
                val inset = 0.12f + ring * 0.16f
                drawPath(
                    plotOutline(plot, inset, roughness = 0.3f),
                    light.copy(alpha = faint / 2f),
                    style = Stroke(line * 2f)
                )
            }
        else -> {
            val floor = lerp(light, Color.White, 0.10f)
            for (pad in plot.padIndices) drawFloor(layout.padCenters[pad], layout.padRadius, floor)
        }
    }
    if (plot.id in ports) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
        val y = area.bottom - area.height * 0.09f
        val inset = area.width * 0.10f
        drawLine(light, Offset(area.left + inset, y), Offset(area.right - inset, y), line, pathEffect = dash)
    }
}

/** A worn floor around a building, without a hard edge. */
internal fun DrawScope.drawFloor(
    center: Offset,
    radius: Float,
    color: Color
) {
    val reach = radius * 1.5f
    val flat = 0.6f
    val strong = 0.62f
    val solid = 0.55f
    val middle = center + Offset(0f, radius * 0.35f)
    val brush =
        Brush.radialGradient(
            0f to color.copy(alpha = strong),
            solid to color.copy(alpha = strong),
            1f to color.copy(alpha = 0f),
            center = middle,
            radius = reach
        )
    scale(1f, flat, middle) { drawCircle(brush, reach, middle) }
}

/** Small stones and stains, so that the ground doesn't look painted. */
internal fun DrawScope.drawSpecks(
    plot: DistrictPlot,
    dark: Color,
    light: Color
) {
    val area = plot.bounds
    val spread = 0.84f
    val alpha = 0.55f
    var rng = PLANT_SEED * 3L + plot.id.ordinal
    repeat(SPECKS) { nth ->
        val (x, afterX) = DeterministicRng.nextDouble(rng)
        val (y, afterY) = DeterministicRng.nextDouble(afterX)
        val (extra, next) = DeterministicRng.nextDouble(afterY)
        rng = next
        val across = (x.toFloat() - 0.5f) * spread * area.width
        val down = (y.toFloat() - 0.5f) * spread * area.height
        val wide = 1.5f + extra.toFloat() * 3.5f
        val color = if (nth % 3 == 0) lerp(light, Color.White, 0.2f) else lerp(dark, Color.Black, 0.18f)
        val oval = Size(wide, wide * 0.6f)
        drawOval(color.copy(alpha = alpha), area.center + Offset(across, down), oval)
    }
}

/** Grass that grows in over the edge. */
private fun DrawScope.drawTufts(
    plot: DistrictPlot,
    light: Color,
    dark: Color
) {
    val measure = PathMeasure().apply { setPath(plotOutline(plot, TUFT_INSET), forceClosed = true) }
    val gap = 11f
    val blade = 5f
    val width = 1.4f
    var rng = PLANT_SEED * 7L + plot.id.ordinal
    var along = 0f
    while (along < measure.length) {
        val (roll, next) = DeterministicRng.nextDouble(rng)
        rng = next
        val lean = roll.toFloat() - 0.5f
        val foot = measure.getPosition(along) + Offset(lean * gap, lean * gap)
        val color = if (roll > 0.5) light else dark
        for (side in -1..1) {
            val tip = foot + Offset(side * blade * 0.6f + lean * 2f, -blade * (1f - abs(side) * 0.3f))
            drawLine(color, foot, tip, width, StrokeCap.Round)
        }
        val stride = gap * (0.5f + roll.toFloat() * 1.6f)
        along += stride
    }
}

/** Trees on Earth, boulders elsewhere. Kept off open districts by being drawn before them. */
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
