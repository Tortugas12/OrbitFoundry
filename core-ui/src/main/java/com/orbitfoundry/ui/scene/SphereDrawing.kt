package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.ui.canvas.drawWorld
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A ring has the Sun in its hole. Sizes are in radii of the Sun, and the hole's middle in shares of the picture. */
private class Hoop(
    val picture: JourneyPicture,
    val width: Float,
    val hole: Offset,
    val turn: Float
)

/** Everything else goes around the Sun. [start] is an angle. */
private class Orbiter(
    val picture: JourneyPicture,
    val side: Float,
    val start: Float
)

private val hoops =
    mapOf(
        ProjectId.DYSON_COOLING to Hoop(JourneyPicture.COOLING_RING, 5.4f, Offset(0.51f, 0.50f), turn = 28f),
        ProjectId.DYSON_RING to Hoop(JourneyPicture.FOUNDATION_RING, 4.5f, Offset(0.50f, 0.45f), turn = -12f)
    )
private val orbiters =
    mapOf(
        ProjectId.DYSON_COLLECTOR to Orbiter(JourneyPicture.COLLECTOR, 1.45f, start = 0.5f),
        ProjectId.DYSON_SAIL to Orbiter(JourneyPicture.SAIL, 1.40f, start = 2.6f),
        ProjectId.DYSON_STATION to Orbiter(JourneyPicture.STATION, 1.50f, start = 4.7f)
    )
private const val CORE_SIDE = 1.5f
private const val SPHERE_WIDTH = 4.5f
private const val REACH = 3.3f
private const val FLATNESS = 0.42f
private const val TURN_SPEED = 0.16f
private const val FULL_TURN = (2.0 * PI).toFloat()

/** How far the whole of it reaches from the middle of the Sun, in radii of the Sun. */
const val SPHERE_REACH = REACH + 0.7f

/** What there is around the Sun. */
class SphereState(
    val parts: Set<ProjectId>,
    /** From 0 to 1, how close everything has come together. */
    val gathered: Float = 0f,
    /** From 0 to 1, how much of the finished sphere can be seen. */
    val closed: Float = if (ProjectId.DYSON_CORE in parts) 1f else 0f
)

/** The parts of the sphere that are there, and between them the Sun itself, which [drawStar] draws. */
internal fun DrawScope.drawSphere(
    art: JourneyArt,
    sphere: SphereState,
    sun: Offset,
    radius: Float,
    seconds: Float,
    drawStar: DrawScope.() -> Unit
) {
    val alpha = 1f - sphere.closed
    val rings = hoops.filterKeys { it in sphere.parts && alpha > 0f }.values
    val others = orbiters.filterKeys { it in sphere.parts && alpha > 0f }.values
    val (behind, inFront) = others.partition { sin(angleOf(it, seconds, sphere.gathered)) < 0f }
    for (one in behind) drawOrbiter(art, one, sphere, sun, radius, seconds, alpha)
    for (ring in rings) drawHalf(art, ring, sun, radius, isBehind = true, alpha)
    drawStar()
    for (ring in rings.reversed()) drawHalf(art, ring, sun, radius, isBehind = false, alpha)
    for (one in inFront) drawOrbiter(art, one, sphere, sun, radius, seconds, alpha)
    if (sphere.closed > 0f) {
        val picture = art.of(JourneyPicture.SPHERE)
        val wide = radius * SPHERE_WIDTH * (1.25f - 0.25f * sphere.closed)
        drawPicture(picture, sun, Size(wide, wide * picture.height / picture.width), sphere.closed)
    }
}

/** The closer they come, the faster they go around. */
private fun angleOf(
    one: Orbiter,
    seconds: Float,
    gathered: Float
): Float {
    val rush = gathered * gathered * FULL_TURN * 1.5f
    return one.start + seconds * TURN_SPEED + rush
}

private fun placeOf(
    one: Orbiter,
    sun: Offset,
    radius: Float,
    seconds: Float,
    gathered: Float
): Offset {
    val angle = angleOf(one, seconds, gathered)
    val reach = radius * REACH * (1f - 0.55f * gathered)
    return sun + Offset(cos(angle), sin(angle) * FLATNESS) * reach
}

private fun DrawScope.drawOrbiter(
    art: JourneyArt,
    one: Orbiter,
    sphere: SphereState,
    sun: Offset,
    radius: Float,
    seconds: Float,
    alpha: Float
) {
    val picture = art.of(one.picture)
    val center = placeOf(one, sun, radius, seconds, sphere.gathered)
    // What is behind the Sun is farther away.
    val near = 1f + 0.14f * sin(angleOf(one, seconds, sphere.gathered))
    val wide = radius * one.side * near
    drawPicture(picture, center, Size(wide, wide * picture.height / picture.width), alpha)
}

private fun Hoop.place(
    art: JourneyArt,
    sun: Offset,
    radius: Float
): Rect {
    val bitmap = art.of(picture)
    val wide = radius * width
    val tall = wide * bitmap.height / bitmap.width
    return Rect(sun - Offset(wide * hole.x, tall * hole.y), Size(wide, tall))
}

/** The far side of a ring is hidden by the Sun, and the near side hides the Sun. */
private fun DrawScope.drawHalf(
    art: JourneyArt,
    ring: Hoop,
    sun: Offset,
    radius: Float,
    isBehind: Boolean,
    alpha: Float
) {
    val place = ring.place(art, sun, radius)
    rotate(ring.turn, sun) {
        val top = if (isBehind) place.top else sun.y
        val bottom = if (isBehind) sun.y else place.bottom
        clipRect(place.left, top, place.right, bottom) { drawPicture(art.of(ring.picture), place, alpha) }
    }
}

private val starCore = Color(0xFFFFF3CF)
private val starEdge = Color(0xFFFFB24A)
private val skyTop = Color(0xFF060818)
private val skyLow = Color(0xFF151A3A)
private val strangeTop = Color(0xFF1B0618)
private val strangeLow = Color(0xFF06302F)
private val strangeStar = Color(0xFFFFB3A0)
private val strangeCloud = Color(0xFFB23A8E)
private val otherCloud = Color(0xFF2FA58C)

/** Where things stand in the film. Everything in dp. */
private class Stage(
    size: Size,
    isElsewhere: Boolean
) {
    private val isTall = size.height > size.width
    val short = size.minDimension

    /** At the end a card needs the lower half. */
    private val height =
        if (isTall) {
            0.36f
        } else if (isElsewhere) {
            0.24f
        } else {
            0.42f
        }
    val sun = Offset(size.width * (if (isTall) 0.50f else 0.58f), size.height * height)
    val radius = short * 0.095f
    val world = Offset(size.width * 0.13f, size.height * (if (isTall) 0.80f else 0.84f))
    val worldRadius = short * 0.20f
}

/** One moment of the film. [size] is in dp, and [before] is what was at the Sun already. */
fun DrawScope.drawSphereFilm(
    art: JourneyArt,
    part: ProjectId,
    from: BodyId,
    before: Set<ProjectId>,
    moment: SphereMoment,
    size: Size,
    seconds: Float
) {
    val isElsewhere = moment.strange > 0f
    val stage = Stage(size, isElsewhere)
    drawSky(size, isElsewhere)
    val hasArrived = moment.way >= 1f
    if (!isElsewhere) {
        drawWorld(art, from, stage.world, stage.worldRadius, stage.sun)
        drawWave(stage, moment.wave, size)
    }
    val parts = if (hasArrived) before + part else before
    val sphere = SphereState(parts, moment.gathered, moment.closed)
    drawSphere(art, sphere, stage.sun, stage.radius, seconds) {
        if (!isElsewhere) drawStar(stage.sun, stage.radius, moment.blaze)
    }
    if (!hasArrived) drawTraveller(art, part, stage, moment.way, seconds)
    val flash = moment.flash * moment.flash * 0.8f
    val reach = stage.radius * 4f
    if (flash > 0f) drawGlow(stage.sun, reach, starCore, flash)
    if (moment.white > 0f) drawRect(Color.White, size = size, alpha = moment.white)
}

private fun DrawScope.drawStar(
    center: Offset,
    radius: Float,
    blaze: Float
) {
    val glow = radius * (3.2f + 7f * blaze * blaze)
    val shine = listOf(starEdge.copy(alpha = 0.55f + 0.45f * blaze), Color.Transparent)
    drawCircle(Brush.radialGradient(shine, center, glow), glow, center)
    val grown = radius * (1f + 0.5f * blaze)
    drawCircle(Brush.radialGradient(listOf(starCore, starEdge), center, grown), grown, center)
}

/** It starts at its own world and grows or shrinks to the size it has at the Sun. */
private fun DrawScope.drawTraveller(
    art: JourneyArt,
    part: ProjectId,
    stage: Stage,
    way: Float,
    seconds: Float
) {
    val eased = way * way * (3f - 2f * way)
    val hoop = hoops[part]
    val orbiter = orbiters[part]
    val picture = art.of(hoop?.picture ?: orbiter?.picture ?: JourneyPicture.CORE)
    val goal = orbiter?.let { placeOf(it, stage.sun, stage.radius, seconds, gathered = 0f) } ?: stage.sun
    val last = stage.radius * (hoop?.width ?: orbiter?.side ?: CORE_SIDE)
    val first = stage.short * 0.08f
    val middle = stage.short * 0.30f
    // Close to the viewer on the way, and far away at both ends.
    val near = 4f * eased * (1f - eased)
    val wide = (first + (last - first) * eased) * (1f - near) + middle * near
    val start = stage.world + Offset(stage.worldRadius, -stage.worldRadius) * 0.55f
    val bend = Offset(start.x + (goal.x - start.x) * 0.2f, goal.y - stage.short * 0.05f)
    val left = 1f - eased
    val center = start * (left * left) + bend * (2f * left * eased) + goal * (eased * eased)
    val glow = wide * 0.75f
    val shine = 0.35f
    drawGlow(center, glow, starEdge, shine)
    val turn = (hoop?.turn ?: 0f) * eased - 20f * near
    rotate(turn, center) { drawPicture(picture, center, Size(wide, wide * picture.height / picture.width)) }
}

/** Light runs out from the Sun in rings, and a beam reaches the world. */
private fun DrawScope.drawWave(
    stage: Stage,
    wave: Float,
    size: Size
) {
    if (wave <= 0f || wave >= 1f) return
    val rings = 3
    val reach = size.maxDimension * 0.8f
    for (nth in 0 until rings) {
        val along = wave * 1.4f - nth * 0.16f
        if (along !in 0f..1f) continue
        val line = Stroke(2.5f)
        val fading = 0.5f * (1f - along)
        drawCircle(starCore, stage.radius + reach * along, stage.sun, fading, line)
    }
    val strength = sin(wave * PI.toFloat())
    val beam = listOf(starCore.copy(alpha = 0.85f * strength), starEdge.copy(alpha = 0.15f * strength))
    val wide = stage.radius * 0.16f
    drawLine(Brush.linearGradient(beam, stage.sun, stage.world), stage.sun, stage.world, wide)
    val halo = stage.worldRadius * 1.5f
    val shine = 0.45f * strength
    drawGlow(stage.world, halo, starEdge, shine)
}

/** After the flash nothing in the sky is where it was. */
private fun DrawScope.drawSky(
    size: Size,
    isElsewhere: Boolean
) {
    val colors = if (isElsewhere) listOf(strangeTop, strangeLow) else listOf(skyTop, skyLow)
    drawRect(Brush.verticalGradient(colors, 0f, size.height), size = size)
    if (isElsewhere) {
        val wide = size.maxDimension * 0.5f
        val one = Offset(size.width * 0.20f, size.height * 0.25f)
        val other = Offset(size.width * 0.85f, size.height * 0.70f)
        val thick = 0.35f
        drawGlow(one, wide, strangeCloud, thick)
        drawGlow(other, wide, otherCloud, thick)
    }
    val stars = if (isElsewhere) 190 else 110
    val shift = if (isElsewhere) 57.3f else 0f
    val tint = if (isElsewhere) strangeStar else DeepSpaceIndigoTokens.starTint
    for (nth in 0 until stars) {
        val spot = Offset(noise(nth * 1.9f + shift) * size.width, noise(nth * 2.7f + shift) * size.height)
        val light = noise(nth * 3.3f + shift)
        val radius = 0.6f + 1.2f * light
        val alpha = 0.3f + 0.6f * light
        drawCircle(tint, radius, spot, alpha)
    }
}
