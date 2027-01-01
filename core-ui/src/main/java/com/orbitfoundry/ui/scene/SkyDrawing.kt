package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.withSaveLayer
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
import com.orbitfoundry.ui.canvas.drawGiant
import com.orbitfoundry.ui.canvas.drawWorld
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens

/** The colors at one time of day, high up and near the horizon. */
class SkyShade(
    val top: Color,
    val low: Color
)

/** What a sky with air looks like by day, at night, and at dawn and dusk. */
class SkyColors(
    val day: SkyShade,
    val night: SkyShade,
    val glow: SkyShade
) {
    internal companion object {
        val EARTH =
            SkyColors(
                day = SkyShade(Color(0xFF4C9FD8), Color(0xFFB4E3F0)),
                night = SkyShade(Color(0xFF070B1F), Color(0xFF24335F)),
                glow = SkyShade(Color(0xFF5B5794), Color(0xFFF59A62))
            )
        val MARS =
            SkyColors(
                day = SkyShade(Color(0xFFC58A5E), Color(0xFFF2D3AC)),
                night = SkyShade(Color(0xFF0E0A16), Color(0xFF3D2A3A)),
                glow = SkyShade(Color(0xFF7D6470), Color(0xFF9DC4DC))
            )
    }
}

private const val DUST_IN_SKY = 0.82f
private val dustHigh = Color(0xFF8F5233)
private val dustLow = Color(0xFFD08A58)
private const val STAR_SEED = 40127L
private const val STARS = 40
private const val MOON_BY_DAY = 0.35f
private const val GLOW_IN_SKY = 0.8f
private const val SUN_WITHOUT_AIR = 0.62f
private const val SUN_FROM_AFAR = 0.38f
private const val GIANT_IN_SKY = 0.50f
private val airlessTop = Color(0xFF04060F)
private val airlessLow = Color(0xFF2A3350)
private val airlessNight = Color(0xFF111833)
private val highSun = Color(0xFFFFF3C4)
private val lowSun = Color(0xFFFFB169)

/** The sky with what stands in it. */
fun DrawScope.drawSceneSky(
    layout: SceneLayout,
    light: SceneLight,
    art: JourneyArt?
) {
    val sky = Size(layout.size.width, layout.horizonY + 1f)
    val radius = layout.horizonY * 0.15f
    val colors = light.sky
    if (light.isInSpace) {
        drawDeepSpace(layout, art)
        light.sun?.let { drawSun(sky.at(it), radius * SUN_FROM_AFAR, light) }
        return
    }
    if (colors == null) {
        fillSky(sky, airlessTop, lerp(airlessNight, airlessLow, light.brightness))
        drawStars(sky, strength = 1f)
        light.sun?.let {
            drawSun(
                sky.at(it),
                radius * (if (light.giant == null) SUN_WITHOUT_AIR else SUN_FROM_AFAR),
                light
            )
        }
        val giant = light.giant
        if (giant != null && art != null) {
            drawGiant(art, sky.at(giant), sky.height * GIANT_IN_SKY, sky.at(light.sun ?: Offset.Zero))
        }
        light.neighbor?.let { drawNeighbor(art, light.neighborWorld, sky.at(it), radius, strength = 1f) }
        return
    }
    val glow = light.glow * GLOW_IN_SKY
    fillSky(
        sky,
        lerp(lerp(colors.night.top, colors.day.top, light.brightness), colors.glow.top, glow),
        lerp(lerp(colors.night.low, colors.day.low, light.brightness), colors.glow.low, glow)
    )
    drawStars(sky, light.night * (1f - light.haze))
    light.sun?.let { drawSun(sky.at(it), radius, light) }
    // Pale by day, bright at night.
    val strength = MOON_BY_DAY + (1f - MOON_BY_DAY) * light.night
    light.neighbor?.let { drawNeighbor(art, light.neighborWorld, sky.at(it), radius, strength) }
    if (light.haze > 0f) {
        val thick = DUST_IN_SKY * light.haze
        val tone = Tone(light.tint)
        fillSky(sky, tone.of(dustHigh).copy(alpha = thick), tone.of(dustLow).copy(alpha = thick))
    }
}

private fun Size.at(share: Offset) = Offset(share.x * width, share.y * height)

private fun DrawScope.fillSky(
    sky: Size,
    top: Color,
    low: Color
) = drawRect(Brush.verticalGradient(listOf(top, low), startY = 0f, endY = sky.height), size = sky)

private fun DrawScope.drawSun(
    center: Offset,
    radius: Float,
    light: SceneLight
) {
    val color = lerp(highSun, lowSun, light.glow)
    val halo = radius * 3.4f
    val near = 0.55f
    val disc = radius * 0.72f
    val shine = Brush.radialGradient(listOf(color.copy(alpha = near), color.copy(alpha = 0f)), center, halo)
    drawCircle(shine, halo, center)
    drawCircle(color, disc, center)
}

private fun DrawScope.drawNeighbor(
    art: JourneyArt?,
    world: BodyId,
    center: Offset,
    radius: Float,
    strength: Float
) {
    if (art == null) return
    val paint = Paint().apply { alpha = strength }
    drawIntoCanvas { canvas ->
        canvas.withSaveLayer(Rect(center, radius * 2f), paint) {
            drawWorld(art, world, center, radius)
        }
    }
}

private fun DrawScope.drawStars(
    sky: Size,
    strength: Float
) {
    if (strength <= 0f) return
    val dimmest = 0.3f
    val range = 0.6f
    var rng = STAR_SEED
    repeat(STARS) {
        val (x, afterX) = DeterministicRng.nextDouble(rng)
        val (y, afterY) = DeterministicRng.nextDouble(afterX)
        val (glow, next) = DeterministicRng.nextDouble(afterY)
        rng = next
        // Fewer and fainter towards the bright horizon.
        val height = (y * y).toFloat()
        val alpha = (dimmest + glow.toFloat() * range) * (1f - height) * strength
        val spot = Offset(x.toFloat() * sky.width, height * sky.height)
        drawCircle(DeepSpaceIndigoTokens.starTint.copy(alpha = alpha), radius = 0.6f + glow.toFloat(), center = spot)
    }
}
