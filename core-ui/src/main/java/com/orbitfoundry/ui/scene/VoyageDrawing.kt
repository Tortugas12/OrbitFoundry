package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.ui.canvas.drawProceduralBody
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private const val CRAFT_SIZE = 2.6f
private const val ROCKET_NOZZLE = 0.93f
private const val LANDER_NOZZLE = 0.86f
private const val BOOSTER_STAGE = 2
private const val FULL_TURN = (2.0 * PI).toFloat()
private val spaceTop = Color(0xFF04060F)
private val spaceLow = Color(0xFF131A36)
private val flagCloth = Color(0xFFF08A3C)
private val pole = Color(0xFFE6EAF1)
private val sparkColors = listOf(Color(0xFFFFD23F), Color(0xFF7DF3FF), Color(0xFFFF8FC7), Color(0xFFF1F4F8))

/** Where the crew's own ship stands: on a Launch Pad, or on the spot of the very first launch or landing. */
fun crewShipPlace(
    layout: SceneLayout,
    pad: Int?
): Rect = shipPlace(layout, pad, CRAFT_SIZE)

/** It takes a rocket to leave Earth. Everywhere else the lander is strong enough. */
private fun craftFrom(world: BodyId): Pair<List<ArtPart>, Float> =
    if (world == BodyId.EARTH) ProjectArt.moonRocket to ROCKET_NOZZLE else ProjectArt.lander to LANDER_NOZZLE

/** The ship of a liftoff or a landing, in scene dp. [world] is the one that the shot shows. */
fun DrawScope.drawCrewShip(
    film: VoyageFilm,
    moment: VoyageMoment,
    world: BodyId,
    ground: Rect,
    seconds: Float
) {
    val isLeaving = moment.stage == VoyageStage.LIFTOFF
    val (parts, nozzleShare) = if (isLeaving) craftFrom(world) else ProjectArt.lander to LANDER_NOZZLE
    val high = film.height(moment)
    val flame = film.flame(moment)
    val craft = ground.translate(Offset(0f, -high * ground.bottom))
    val (table, flying) = parts.partition { it.staysOnGround }
    for (part in table) drawPart(part, ground, part.color, isBuilt = true, ghost = part.color)
    val nearGround = (1f - high * 5f).coerceIn(0f, 1f) * flame
    if (nearGround > 0f) {
        val cloud = if (world == BodyId.EARTH) rocketSteam else moonDustCloud
        drawSteam(1f - nearGround / 2f, ground.bottomCenter, ground.width, cloud)
    }
    if (flame > 0f) {
        val nozzle = Offset(craft.center.x, craft.top + craft.height * nozzleShare)
        val glow = craft.width * 0.8f
        val jet = Size(craft.width * 0.18f, craft.height * 0.55f * flame)
        drawGlow(nozzle, glow, flagCloth, flame / 2f)
        drawJet(nozzle, jet.width, jet.height, seconds)
    }
    for (part in flying) drawPart(part, craft, part.color, isBuilt = true, ghost = part.color)
}

/** The way through space: the old world falls back, the new one comes closer. [size] is in dp. */
fun DrawScope.drawCrossing(
    from: BodyId,
    to: BodyId,
    moment: VoyageMoment,
    size: Size,
    seconds: Float
) {
    val part = moment.progress
    val eased = part * part * (3f - 2f * part)
    val short = size.minDimension
    drawRect(Brush.verticalGradient(listOf(spaceTop, spaceLow), 0f, size.height), size = size)
    drawPassingStars(size, eased)
    val sun = Offset(-size.width, -size.height)
    val tokens = DeepSpaceIndigoTokens
    val left = Offset(size.width * (0.16f - 0.18f * eased), size.height * (0.88f + 0.10f * eased))
    val leftRadius = short * (0.34f - 0.22f * eased)
    drawProceduralBody(from, left, leftRadius, unlocked = true, tokens = tokens, sunCenter = sun)
    val goal = Offset(size.width * (0.84f - 0.06f * eased), size.height * (0.18f + 0.06f * eased))
    val goalRadius = short * (0.07f + 0.26f * eased)
    drawProceduralBody(to, goal, goalRadius, unlocked = true, tokens = tokens, sunCenter = sun)
    val start = Offset(size.width * 0.34f, size.height * 0.66f)
    val end = Offset(size.width * 0.60f, size.height * 0.42f)
    val spot = Offset(start.x + (end.x - start.x) * eased, start.y + (end.y - start.y) * eased)
    val side = short * (0.24f - 0.08f * eased)
    val way = 48f
    rotate(way, spot) { drawTraveller(from, part, spot, side, seconds) }
}

/** Halfway the rocket drops its boosters, and later the lander goes on by itself. */
private fun DrawScope.drawTraveller(
    from: BodyId,
    part: Float,
    spot: Offset,
    side: Float,
    seconds: Float
) {
    val dropped = 0.35f
    val alone = 0.70f
    val frame = Rect(spot - Offset(side / 2f, side / 2f), Size(side, side))
    val (parts, rocketNozzle) = craftFrom(from)
    val isRocket = from == BodyId.EARTH && part < alone
    val nozzleShare = if (isRocket) rocketNozzle else LANDER_NOZZLE
    val nozzle = Offset(frame.center.x, frame.top + frame.height * nozzleShare)
    val jet = Size(side * 0.14f, side * 0.5f)
    drawJet(nozzle, jet.width, jet.height, seconds)
    if (!isRocket) {
        for (piece in ProjectArt.lander) drawPart(piece, frame, piece.color, isBuilt = true, ghost = piece.color)
        return
    }
    val falling = ((part - dropped) / (alone - dropped)).coerceIn(0f, 1f)
    for (piece in parts.filter { !it.staysOnGround }) {
        val isBooster = piece.stage == BOOSTER_STAGE
        val direction = if (piece.corners.first().x < 0.5f) -1f else 1f
        val shift = if (isBooster) Offset(direction * falling * side * 0.5f, falling * side * 1.6f) else Offset.Zero
        val strength = if (isBooster) 1f - falling else 1f
        val color = piece.color.copy(alpha = strength)
        drawPart(piece, frame.translate(shift), color, isBuilt = true, ghost = piece.color)
    }
}

private fun DrawScope.drawPassingStars(
    size: Size,
    eased: Float
) {
    val stars = 90
    for (nth in 0 until stars) {
        val depth = 0.25f + 0.75f * noise(nth * 3.1f)
        val shift = eased * depth * 0.22f
        val x = (noise(nth * 1.7f) - shift + 1f) % 1f
        val y = (noise(nth * 2.3f) + shift) % 1f
        val color = DeepSpaceIndigoTokens.starTint.copy(alpha = 0.25f + 0.6f * depth)
        val radius = 0.5f + 1.1f * depth
        drawCircle(color, radius, Offset(x * size.width, y * size.height))
    }
}

/** The lander on its feet, and the flag beside it. [flag] goes from 0 to 1 while it is put up. */
internal fun DrawScope.drawCamp(
    ground: Rect,
    flag: Float,
    tint: Tone
) {
    for (part in ProjectArt.lander) drawPart(part, ground, tint.of(part.color), isBuilt = true, ghost = part.color)
    drawFlag(ground, flag, tint, seconds = 0f)
}

/** Put up next to the lander on a first visit. */
fun DrawScope.drawFlag(
    ground: Rect,
    raised: Float,
    seconds: Float
) = drawFlag(ground, raised, Tone(Color.White), seconds)

private fun DrawScope.drawFlag(
    ground: Rect,
    raised: Float,
    tint: Tone,
    seconds: Float
) {
    if (raised <= 0f) return
    val foot = Offset(ground.right + ground.width * 0.22f, ground.bottom)
    val height = ground.height * 0.85f
    val top = foot - Offset(0f, height)
    val thick = (ground.width * 0.025f).coerceAtLeast(1.2f)
    drawLine(tint.of(pole), foot, top, thick, StrokeCap.Round)
    // Without air it would hang down, so a rod holds it out.
    val cloth = Size(ground.width * 0.48f, ground.height * 0.30f)
    val clothTop = foot.y - height * raised
    val corner = Offset(foot.x, clothTop.coerceAtMost(foot.y - cloth.height))
    val shine = 0.10f * sin(seconds * 2f)
    drawRect(lerp(tint.of(flagCloth), Color.White, shine.coerceAtLeast(0f)), corner, cloth)
    val starRadius = cloth.height * 0.26f
    val star = corner + Offset(cloth.width / 2f, cloth.height / 2f)
    drawCircle(tint.of(Color.White), starRadius, star)
}

/** Fireworks over the horizon. [seconds] have passed since they started. */
fun DrawScope.drawFireworks(
    layout: SceneLayout,
    seconds: Float
) {
    val every = 0.7f
    val life = 1.8f
    val newest = floor(seconds / every).toInt()
    for (nth in (newest - 2).coerceAtLeast(0)..newest) {
        val age = (seconds - nth * every) / life
        if (age !in 0f..1f) continue
        val x = 0.12f + 0.76f * noise(nth * 5.3f)
        val y = 0.15f + 0.45f * noise(nth * 7.9f)
        val center = Offset(x * layout.size.width, y * layout.horizonY)
        val reach = layout.horizonY * 0.30f
        drawBurst(center, reach, age, sparkColors[nth % sparkColors.size])
    }
}

private fun DrawScope.drawBurst(
    center: Offset,
    reach: Float,
    age: Float,
    color: Color
) {
    val rays = 18
    val out = 1f - (1f - age) * (1f - age)
    for (ray in 0 until rays) {
        val angle = ray * FULL_TURN / rays
        val length = reach * (0.75f + 0.25f * (ray % 2)) * out
        val spot = center + Offset(cos(angle), sin(angle)) * length + Offset(0f, reach * 0.35f * age * age)
        val spark = reach * 0.035f
        drawCircle(color.copy(alpha = 1f - age), spark, spot)
    }
}
