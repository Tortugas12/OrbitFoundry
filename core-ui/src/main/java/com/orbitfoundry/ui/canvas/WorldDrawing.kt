package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameClock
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
private val rimInk = Color(0xFF141C28)
private const val HALO_REACH = 1.4f
private const val HALO_ALPHA = 0.30f
private const val SHADE_ALPHA = 0.60f
private const val LIMB_ALPHA = 0.32f
private const val RIM_STROKE = 1.2f
private const val FULL_TURN_DEG = 360f

/** Real-life sidereal rotation periods in Earth days (1 Earth day = 1 game day). */
private const val EARTH_DAY_RATIO = 1.0
private const val MARS_DAY_RATIO = 24.62 / 24.0
private const val JUPITER_DAY_RATIO = 9.93 / 24.0
private const val BELT_DAY_RATIO = 9.07 / 24.0
private const val EUROPA_DAY_RATIO = 3.551
private const val MOON_DAY_RATIO = 27.322

/** Used where there is no sun in the picture. */
private val fromTopLeft = Offset(-0.76f, -0.65f)

/** A whole world seen from space, spinning around its pinned north-south axis with its night side away from [sun]. */
fun DrawScope.drawWorld(
    art: JourneyArt,
    world: BodyId,
    center: Offset,
    radius: Float,
    sun: Offset? = null,
    sec: Double = 0.0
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
    val map = art.worldMap(world)
    if (map != null) {
        drawSpinningGlobe(map, center, radius, spinPhase(sec, rotationDays(world)))
        drawNight(center, radius, sun)
    } else {
        val degrees = spinPhase(sec, BELT_DAY_RATIO) * FULL_TURN_DEG
        rotate(degrees, center) { drawPicture(art.world(world), Rect(center, radius)) }
    }
}

/** The giant planet that Europa goes around. Nobody can land there, so it is none of the worlds. */
internal fun DrawScope.drawGiant(
    art: JourneyArt,
    center: Offset,
    radius: Float,
    sun: Offset,
    sec: Double = 0.0
) {
    drawHalo(stormShine, center, radius)
    drawSpinningGlobe(art.of(JourneyPicture.JUPITER_MAP), center, radius, spinPhase(sec, JUPITER_DAY_RATIO))
    drawNight(center, radius, sun)
}

fun rotationDays(world: BodyId): Double =
    when (world) {
        BodyId.EARTH -> EARTH_DAY_RATIO
        BodyId.MOON -> MOON_DAY_RATIO
        BodyId.MARS -> MARS_DAY_RATIO
        BodyId.BELT -> BELT_DAY_RATIO
        BodyId.EUROPA -> EUROPA_DAY_RATIO
    }

fun spinPhase(
    sec: Double,
    periodDays: Double
): Float {
    val periodSec = GameClock.DAY_SEC * periodDays
    val wrapped = (sec % periodSec + periodSec) % periodSec
    return (wrapped / periodSec).toFloat()
}

/** Scrolls a seamless 2:1 surface map horizontally inside a circular clip so poles stay pinned upright. */
private fun DrawScope.drawSpinningGlobe(
    map: ImageBitmap,
    center: Offset,
    radius: Float,
    phase: Float
) {
    val bounds = Rect(center, radius)
    val mapWidth = radius * 4f
    val mapHeight = radius * 2f
    val shift = phase * mapWidth
    val startX = center.x - radius + shift - mapWidth
    val top = center.y - radius
    clipPath(Path().apply { addOval(bounds) }) {
        drawPicture(map, Rect(Offset(startX, top), Size(mapWidth, mapHeight)))
        drawPicture(map, Rect(Offset(startX + mapWidth, top), Size(mapWidth, mapHeight)))
        val limb =
            Brush.radialGradient(
                0.62f to Color.Transparent,
                1f to shade.copy(alpha = LIMB_ALPHA),
                center = center,
                radius = radius
            )
        drawCircle(limb, radius, center)
    }
    drawCircle(rimInk, radius, center, style = Stroke(width = RIM_STROKE))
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

private const val FAR_STARS = 130
private const val FAR_STAR_SEED = 90_211L

/** The stars are so far away that they hardly move with the view. */
internal fun DrawScope.drawFarStars(
    view: SkyView,
    tokens: com.orbitfoundry.ui.theme.OrbitColorTokens
) {
    val window = view.camera.window
    val middle = view.camera.middle(view.sec)
    var rng = FAR_STAR_SEED
    repeat(FAR_STARS) {
        val (x, afterX) = com.orbitfoundry.sim.DeterministicRng.nextDouble(rng)
        val (y, afterY) = com.orbitfoundry.sim.DeterministicRng.nextDouble(afterX)
        val (light, next) = com.orbitfoundry.sim.DeterministicRng.nextDouble(afterY)
        rng = next
        val alpha = 0.25f + 0.55f * light.toFloat()
        val dot = 0.6f + 0.9f * light.toFloat()
        val depth = 0.02f + 0.03f * light.toFloat()
        val across = (x.toFloat() - middle.x * depth).mod(1f)
        val down = (y.toFloat() - middle.y * depth).mod(1f)
        drawCircle(tokens.starTint.copy(alpha = alpha), dot, Offset(across * window.width, down * window.height))
    }
}
