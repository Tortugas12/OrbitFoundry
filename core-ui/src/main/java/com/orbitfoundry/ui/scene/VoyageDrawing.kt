package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.ui.canvas.drawWorld
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private const val CRAFT_SIZE = 2.6f

/** Where the nose points on the way through space, in degrees. */
private const val WAY = 48f
private const val FULL_TURN = (2.0 * PI).toFloat()
private val spaceTop = Color(0xFF04060F)
private val spaceLow = Color(0xFF131A36)
private val engineGlow = Color(0xFFF08A3C)
private val sparkColors = listOf(Color(0xFFFFD23F), Color(0xFF7DF3FF), Color(0xFFFF8FC7), Color(0xFFF1F4F8))

/** Where the crew's own ship stands: on a Launch Pad, or on the spot of the very first launch or landing. */
fun crewShipPlace(
    layout: SceneLayout,
    pad: Int?
): Rect = shipPlace(layout, pad, CRAFT_SIZE, layout.site)

/** Where the crew comes from and where it goes. */
data class Trip(
    val from: BodyId,
    val to: BodyId,
    /** The farthest world the crew has reached. Its ship is the best one and flies every trip. */
    val newest: BodyId
)

/** The ship of a liftoff or a landing, in scene dp. */
fun DrawScope.drawCrewShip(
    art: JourneyArt,
    film: VoyageFilm,
    moment: VoyageMoment,
    trip: Trip,
    ground: Rect,
    seconds: Float
) {
    val isLeaving = moment.stage == VoyageStage.LIFTOFF
    val pieces = if (isLeaving) ProjectArt.craft(trip.from, trip.newest) else ProjectArt.lander(trip.newest)
    val high = film.height(moment)
    val flame = film.flame(moment)
    val craft = ground.translate(Offset(0f, -high * ground.bottom))
    val (table, flying) = pieces.partition { it.staysOnGround }
    for (piece in table) drawPiece(art, piece, ground)
    val nearGround = (1f - high * 5f).coerceIn(0f, 1f) * flame
    if (nearGround > 0f) {
        val cloud = cloudOn(if (isLeaving) trip.from else trip.to)
        drawSteam(1f - nearGround / 2f, ground.bottomCenter, ground.width, cloud)
    }
    if (flame > 0f) {
        val engine = craft.spot(0.5f, 0.85f)
        val glow = craft.width * 0.8f
        drawGlow(engine, glow, engineGlow, flame / 2f)
        drawJets(art, flying, craft, flame, seconds)
    }
    for (piece in flying) drawPiece(art, piece, craft)
}

/** The way through space: the old world falls back, the new one comes closer. [size] is in dp. */
fun DrawScope.drawCrossing(
    art: JourneyArt,
    trip: Trip,
    moment: VoyageMoment,
    size: Size,
    seconds: Float
) {
    val part = moment.progress
    val eased = smooth(part)
    val short = size.minDimension
    drawRect(Brush.verticalGradient(listOf(spaceTop, spaceLow), 0f, size.height), size = size)
    drawPassingStars(size, eased)
    val sun = Offset(-size.width, -size.height)
    val left = Offset(size.width * (0.16f - 0.18f * eased), size.height * (0.88f + 0.10f * eased))
    val leftRadius = short * (0.34f - 0.22f * eased)
    drawWorld(art, trip.from, left, leftRadius, sun)
    val goal = Offset(size.width * (0.84f - 0.06f * eased), size.height * (0.18f + 0.06f * eased))
    val goalRadius = short * (0.07f + 0.26f * eased)
    drawWorld(art, trip.to, goal, goalRadius, sun)
    val start = Offset(size.width * 0.34f, size.height * 0.66f)
    val end = Offset(size.width * 0.60f, size.height * 0.42f)
    val spot = Offset(start.x + (end.x - start.x) * eased, start.y + (end.y - start.y) * eased)
    val side = short * (0.24f - 0.08f * eased)
    val frame = Rect(spot - Offset(side / 2f, side / 2f), Size(side, side))
    drawTraveller(art, trip, part, frame, seconds)
}

/**
 * Early on the rocket drops its boosters. Then the lander slides out of its nose and the empty rocket falls behind.
 * Before the landing the lander turns upright, just as it comes down in the next shot.
 */
private fun DrawScope.drawTraveller(
    art: JourneyArt,
    trip: Trip,
    part: Float,
    frame: Rect,
    seconds: Float
) {
    val lander = ProjectArt.lander(trip.newest)
    val turning = 1f - smooth((part - 0.72f) / 0.26f)
    if (trip.from != BodyId.EARTH) {
        rotate(WAY * turning, frame.center) { drawLander(art, lander, frame, 1f, seconds) }
        return
    }
    val loose = ((part - 0.34f) / 0.38f).coerceIn(0f, 1f)
    val rocket = ProjectArt.craft(trip.from, trip.newest).filter { !it.staysOnGround }
    val tip = rocket.minOf { it.place(art, frame).top }
    rotate(WAY, frame.center) {
        if (loose < 1f) drawEmptyRocket(art, rocket, frame, part, loose, seconds)
        val flash = (1f - loose) * loose * 1.8f
        val spot = Offset(frame.center.x, tip + frame.height * 0.3f)
        val glow = frame.width * 0.7f
        if (loose > 0f) drawGlow(spot, glow, Color.White, flash)
    }
    if (loose <= 0f) return
    val out = smooth(loose)
    val small = 0.40f + 0.60f * out
    val side = frame.width * small
    val ahead = (tip + frame.height * 0.45f - frame.center.y) * (1f - out)
    val middle = frame.center + Offset(0f, ahead)
    val place = Rect(middle - Offset(side / 2f, side / 2f), Size(side, side))
    rotate(WAY * turning, frame.center) { drawLander(art, lander, place, out, seconds) }
}

private fun DrawScope.drawLander(
    art: JourneyArt,
    lander: List<ArtPiece>,
    place: Rect,
    thrust: Float,
    seconds: Float
) {
    val strength = 0.7f * thrust
    drawJets(art, lander, place, strength, seconds)
    val alpha = (thrust * APPEARS).coerceAtMost(1f)
    for (piece in lander) drawPiece(art, piece, place, alpha)
}

/** [loose] goes from 0 to 1 from the moment the lander has left it. */
private fun DrawScope.drawEmptyRocket(
    art: JourneyArt,
    rocket: List<ArtPiece>,
    frame: Rect,
    part: Float,
    loose: Float,
    seconds: Float
) {
    val (boosters, others) = rocket.partition { it.isBooster }
    val falling = ((part - 0.12f) / 0.22f).coerceIn(0f, 1f)
    val behind = frame.translate(Offset(0f, loose * loose * frame.height * 2.2f))
    val thrust = 0.8f * (1f - loose * 4f).coerceAtLeast(0f)
    if (thrust > 0f) drawJets(art, if (falling > 0f) others else others + boosters, behind, thrust, seconds)
    val strength = 1f - loose * loose
    for (piece in others) drawPiece(art, piece, behind, strength)
    for (piece in boosters) {
        val side = if (piece.isMirrored) 1f else -1f
        val shift = Offset(side * falling * frame.width * 0.5f, falling * frame.height * 1.6f)
        drawPiece(art, piece, frame.translate(shift), alpha = 1f - falling)
    }
}

/** Starts and ends gently. */
private fun smooth(part: Float): Float {
    val along = part.coerceIn(0f, 1f)
    val eased = along * along * (3f - 2f * along)
    return eased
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

/** Where the crew lands: its lander, the flag beside it, and what the crew builds next to it. */
data class Camp(
    val world: BodyId,
    /** The weather mast on Mars or the probe in the Belt. Null before anybody has thought of it. */
    val project: ProjectId? = null,
    /** How much of it is there, from 0 to 1. */
    val built: Float = 0f,
    /** The farthest world the crew has reached. Its lander is the one that stands here. */
    val newest: BodyId = world,
    /** Not while the crew is flying it. */
    val hasLander: Boolean = true
)

private const val ROOM_FOR_PROJECT = 0.6f

/** The lander is there after a fifth of its way out of the rocket. */
private const val APPEARS = 5f

/** Whether anything fits between the lander and the left edge of the scene. */
internal fun hasRoomBesideLander(ground: Rect): Boolean = ground.left >= ground.width * ROOM_FOR_PROJECT

internal fun DrawScope.drawCamp(
    art: JourneyArt,
    camp: Camp,
    ground: Rect,
    tint: Color
) {
    camp.project?.let {
        // On a phone the lander stands at the edge, so there it goes behind the flag.
        val aside = if (hasRoomBesideLander(ground)) -0.72f else 1.10f
        val place = ground.translate(Offset(ground.width * aside, 0f))
        drawUnfinished(art, ProjectArt.picture(it), place, camp.built, tint)
    }
    val filter = ColorFilter.tint(tint, BlendMode.Modulate)
    if (camp.hasLander) for (piece in ProjectArt.lander(camp.newest)) drawPiece(art, piece, ground, filter = filter)
    if (camp.world != BodyId.EARTH) drawFlag(art, ground, filter = filter)
}

/** Put up next to the lander on a first visit. [raised] goes from 0 to 1 meanwhile. */
fun DrawScope.drawFlag(
    art: JourneyArt,
    ground: Rect,
    raised: Float = 1f,
    filter: ColorFilter? = null
) {
    if (raised <= 0f) return
    val picture = art.of(JourneyPicture.FLAG)
    val foot = Offset(ground.right + ground.width * 0.02f, ground.bottom)
    // It overshoots a little before it stands.
    val left = 1f - raised
    val tall = ground.height * 0.64f * (1f - left * left * left + 0.25f * raised * left)
    val wide = tall * picture.width / picture.height
    drawPicture(picture, Rect(Offset(foot.x, foot.y - tall), Size(wide, tall)), filter = filter)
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
