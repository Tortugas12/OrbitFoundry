package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.ui.scene.JourneyArt
import com.orbitfoundry.ui.scene.JourneyPicture
import com.orbitfoundry.ui.scene.drawPicture

private val air = Color(0xFF38BDF8)
private val moonshine = Color(0xFFB6C2D9)
private val thinAir = Color(0xFFE08A5B)
private val rockShine = Color(0xFFB9A48E)
private val iceShine = Color(0xFFBFE9F7)
private val stormShine = Color(0xFFE8C79B)
private val shade = Color(0xFF040712)
private const val HALO_REACH = 1.4f
private const val HALO_ALPHA = 0.30f
private const val SHADE_ALPHA = 0.60f

/** Used where there is no sun in the picture. */
private val fromTopLeft = Offset(-0.76f, -0.65f)

/** A whole world seen from space, with the side that faces away from the [sun] in the dark. */
fun DrawScope.drawWorld(
    art: JourneyArt,
    world: BodyId,
    center: Offset,
    radius: Float,
    sun: Offset? = null
) {
    val glow =
        when (world) {
            BodyId.EARTH -> air
            BodyId.MOON -> moonshine
            BodyId.MARS -> thinAir
            BodyId.BELT -> rockShine
            BodyId.EUROPA -> iceShine
        }
    drawHalo(glow, center, radius)
    drawPicture(art.world(world), Rect(center, radius))
    // A rock isn't round, and its picture has its own shade.
    if (world != BodyId.BELT) drawNight(center, radius, sun)
}

/** The giant planet that Europa goes around. Nobody can land there, so it is none of the worlds. */
internal fun DrawScope.drawGiant(
    art: JourneyArt,
    center: Offset,
    radius: Float,
    sun: Offset
) {
    drawHalo(stormShine, center, radius)
    drawPicture(art.of(JourneyPicture.JUPITER), Rect(center, radius))
    drawNight(center, radius, sun)
}

private fun DrawScope.drawHalo(
    glow: Color,
    center: Offset,
    radius: Float
) {
    val halo = radius * HALO_REACH
    val shine = Brush.radialGradient(listOf(glow.copy(alpha = HALO_ALPHA), Color.Transparent), center, halo)
    drawCircle(shine, halo, center)
}

private fun DrawScope.drawNight(
    center: Offset,
    radius: Float,
    sun: Offset?
) {
    val toSun = if (sun == null) fromTopLeft else (sun - center) / (sun - center).getDistance().coerceAtLeast(1f)
    val lit = center + toSun * (radius * 0.45f)
    val reach = radius * 1.45f
    val darkness =
        Brush.radialGradient(
            0.45f to Color.Transparent,
            1f to shade.copy(SHADE_ALPHA),
            center = lit,
            radius = reach
        )
    clipPath(Path().apply { addOval(Rect(center, radius)) }) { drawCircle(darkness, radius, center) }
}
