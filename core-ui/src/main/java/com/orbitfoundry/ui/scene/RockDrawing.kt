package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.orbitfoundry.sim.Deposits
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.sin

private val spaceTop = Color(0xFF04050C)
private val spaceLow = Color(0xFF161327)
private val dustBand = Color(0xFF6B5A66)
private const val DUST_ALPHA = 0.16f
private const val SPACE_STARS = 170
private const val DISTANT_ROCKS = 16
private const val PASSING_ROCKS = 5
private const val FULL_CIRCLE = 360f

/** Stars above and below, a band of dust, and rocks too far away to reach. */
internal fun DrawScope.drawDeepSpace(
    layout: SceneLayout,
    art: JourneyArt?
) {
    val size = layout.size
    drawRect(Brush.verticalGradient(listOf(spaceTop, spaceLow), 0f, size.height), size = size)
    val reach = size.width * 0.55f
    val dustClouds = listOf(0.15f, 0.85f)
    for (x in dustClouds) {
        val middle = Offset(size.width * x, size.height * (0.95f - 0.8f * x))
        val dust = Brush.radialGradient(listOf(dustBand.copy(alpha = DUST_ALPHA), Color.Transparent), middle, reach)
        drawCircle(dust, reach, middle)
    }
    for (nth in 0 until SPACE_STARS) {
        val glow = noise(nth * 5.3f)
        val spot = Offset(noise(nth * 1.7f) * size.width, noise(nth * 2.9f) * size.height)
        val color = DeepSpaceIndigoTokens.starTint.copy(alpha = 0.25f + 0.6f * glow)
        val radius = 0.5f + glow
        drawCircle(color, radius, spot)
    }
    if (art == null) return
    for (nth in 0 until DISTANT_ROCKS) {
        val spot = Offset(noise(nth * 3.1f) * size.width, noise(nth * 7.3f) * size.height)
        val wide = layout.horizonY * (0.06f + 0.10f * noise(nth * 4.3f))
        val turn = noise(nth * 6.1f) * FULL_CIRCLE
        val dim = 0.35f
        drawRock(art, spot, wide, turn, dim)
    }
}

/** A few that go by above the factory, the nearer ones faster. */
internal fun DrawScope.drawPassingRocks(
    layout: SceneLayout,
    art: JourneyArt,
    seconds: Float
) {
    for (nth in 0 until PASSING_ROCKS) {
        val near = nth.toFloat() / PASSING_ROCKS
        val wide = layout.horizonY * (0.14f + 0.22f * near)
        val along = (noise(nth * 2.7f) + seconds * (0.002f + 0.004f * near)) % 1f
        val x = along * (layout.size.width + 2f * wide) - wide
        val y = layout.horizonY * (0.14f + 0.40f * noise(nth * 9.7f))
        val turn = noise(nth * 3.9f) * FULL_CIRCLE + seconds * (1f + nth)
        drawRock(art, Offset(x, y), wide, turn, light = 0.45f + 0.4f * near)
    }
}

private fun DrawScope.drawRock(
    art: JourneyArt,
    center: Offset,
    wide: Float,
    turn: Float = 0f,
    light: Float = 1f,
    alpha: Float = 1f
) {
    val picture = art.of(JourneyPicture.DRIFT_ROCK)
    val shape = Size(wide, wide * picture.height / picture.width)
    val frame = Rect(center - Offset(shape.width / 2f, shape.height / 2f), shape)
    val filter = if (light < 1f) ColorFilter.tint(Color(light, light, light), BlendMode.Modulate) else null
    rotate(turn, center) { drawPicture(picture, frame, alpha, filter) }
}

private const val SLAB_THICKNESS = 0.16f
private const val CLOSED_ALPHA = 0.38f
private const val SILO_FOOT = 0.35f
private const val RIM_LINE = 1.5f
private const val SMALLEST_ROCK = 0.38f

/** The rocks that the factory stands on: one for each district, one for the silo and one where the crew landed. */
internal fun DrawScope.drawRockField(
    layout: SceneLayout,
    openDistricts: Set<DistrictId>,
    palette: Palette
) {
    val thick = layout.padRadius * SLAB_THICKNESS
    val ground = palette.groundTop to palette.groundBottom
    val site = layout.site
    val campSize = Size(site.width * 2.3f, site.height * 0.42f)
    val campMiddle = site.center.x + site.width * if (hasRoomBesideLander(site)) -0.18f else 0.42f
    val camp = Rect(Offset(campMiddle - campSize.width / 2f, site.bottom - campSize.height * 0.55f), campSize)
    drawSlab(camp, shift = 2f, thick, ground)
    val cargo = layout.cargoSite
    val cargoSize = Size(cargo.width * 1.5f, cargo.height * 0.40f)
    val cargoCorner = Offset(cargo.center.x - cargoSize.width / 2f, cargo.bottom - cargoSize.height * 0.55f)
    drawSlab(Rect(cargoCorner, cargoSize), shift = 3.4f, thick, ground)
    val silo = layout.silo
    val siloSize = Size(silo.width * 1.12f, silo.width * 0.74f)
    val siloFoot = Offset(silo.center.x, silo.bottom - silo.height * SILO_FOOT)
    val underSilo = Rect(siloFoot - Offset(siloSize.width / 2f, siloSize.height / 2f), siloSize)
    drawSlab(underSilo, shift = 5f, thick, ground)
    for (plot in layout.plots) {
        val isOpen = plot.id in openDistricts
        val (light, dark) = districtGround.getValue(plot.id)
        drawSlab(plot.bounds, plot.outlineShift, thick, light to dark, if (isOpen) 1f else CLOSED_ALPHA)
        if (isOpen) {
            drawCraters(plot, layout.padRadius, light, dark)
            drawSpecks(plot, dark, light)
            if (!Districts.def(plot.id).hasRocks) {
                // Light falls on the rock and not on the empty space beside it.
                clipPath(slabOutline(plot.bounds, plot.outlineShift)) {
                    for (pad in plot.padIndices) drawFloor(layout.padCenters[pad], layout.padRadius, palette.floor)
                }
            }
        }
    }
}

private fun slabOutline(
    area: Rect,
    shift: Float
) = unevenOutline(area, shift, inset = 0.02f, roughness = 1.8f)

/** A flat rock with a broken edge below it. */
private fun DrawScope.drawSlab(
    area: Rect,
    shift: Float,
    thick: Float,
    colors: Pair<Color, Color>,
    alpha: Float = 1f
) {
    val outline = slabOutline(area, shift)
    val (light, dark) = colors
    val side = lerp(dark, Color.Black, 0.55f)
    translate(top = thick) { drawPath(outline, side, alpha) }
    drawPath(outline, Brush.verticalGradient(listOf(light, dark), area.top, area.bottom), alpha)
    val rim = lerp(light, Color.White, 0.35f)
    val rimAlpha = alpha * 0.55f
    drawPath(outline, rim, rimAlpha, Stroke(RIM_LINE))
}

private fun DrawScope.drawCraters(
    plot: DistrictPlot,
    padRadius: Float,
    light: Color,
    dark: Color
) {
    val craters = 9
    val seed = plot.id.ordinal * 31f
    val area = plot.bounds
    for (nth in 0 until craters) {
        val x = area.center.x + (noise(seed + nth * 1.9f) - 0.5f) * area.width * 0.84f
        val y = area.center.y + (noise(seed + nth * 4.1f) - 0.5f) * area.height * 0.76f
        val wide = padRadius * (0.18f + 0.34f * noise(seed + nth * 6.7f))
        val hole = Size(wide, wide * 0.55f)
        val shade = lerp(dark, Color.Black, 0.35f).copy(alpha = 0.55f)
        val shine = lerp(light, Color.White, 0.25f).copy(alpha = 0.5f)
        drawOval(shade, Offset(x, y), hole)
        drawOval(shine, Offset(x, y + RIM_LINE), hole, style = Stroke(1f))
    }
}

/** The rock on an empty pad. The next one comes closer from above while this one is used up. */
internal fun DrawScope.drawRockOnPad(
    art: JourneyArt,
    rock: RockView,
    center: Offset,
    radius: Float,
    seconds: Float
) {
    val lying = center + Offset(0f, radius * 0.10f)
    val wide = radius * 1.9f * bulk(rock.left)
    drawRock(art, lying, wide)
    val near = rock.arrival ?: return
    val away = 1f - near
    val sway = radius * 0.05f * sin(seconds * PI / 2.0).toFloat()
    val spot = center + Offset(radius * 0.55f * away, -radius * (0.45f + 0.75f * away) + sway)
    val size = radius * (0.6f + 0.9f * near)
    val turn = 24f * away
    val alpha = 0.45f + 0.45f * near
    drawRock(art, spot, size, turn, alpha = alpha)
}

/** What is left of the rock lies beside the miner. */
internal fun DrawScope.drawRockBesideMiner(
    art: JourneyArt,
    rock: RockView,
    center: Offset,
    radius: Float
) {
    val place = center + Offset(-radius * 0.66f, radius * 0.44f)
    val wide = radius * 1.05f * bulk(rock.left)
    drawRock(art, place, wide)
}

/** Even the emptiest rock can still be seen. */
private fun bulk(left: Float): Float = SMALLEST_ROCK + (1f - SMALLEST_ROCK) * left

/** How full the rock under a miner is. */
internal fun DrawScope.drawRockGauge(
    rock: RockView,
    center: Offset,
    radius: Float,
    tokens: OrbitColorTokens
) {
    val bar = Size(radius * 0.72f, 5f)
    val origin = center + Offset(-radius * 0.72f - bar.width / 2f, radius * SceneGeometry.DROP - bar.height)
    val corner = CornerRadius(bar.height / 2f)
    val rim = 1.5f
    val back = Size(bar.width + 2f * rim, bar.height + 2f * rim)
    drawRoundRect(tokens.surface, origin - Offset(rim, rim), back, CornerRadius(back.height / 2f))
    val color = if (rock.left <= Deposits.NEARLY_EMPTY) tokens.warningAmber else tokens.onSurface
    val shown = bar.width * rock.left.coerceIn(0f, 1f)
    if (shown > 0f) drawRoundRect(color, origin, Size(maxOf(shown, bar.height), bar.height), corner)
}
