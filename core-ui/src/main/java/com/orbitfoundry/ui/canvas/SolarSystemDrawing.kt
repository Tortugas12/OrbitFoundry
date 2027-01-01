package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.ui.scene.JourneyArt
import com.orbitfoundry.ui.scene.JourneyPicture
import com.orbitfoundry.ui.scene.SphereState
import com.orbitfoundry.ui.scene.drawFlyingCargoShip
import com.orbitfoundry.ui.scene.drawPicture
import com.orbitfoundry.ui.scene.drawSphere
import com.orbitfoundry.ui.scene.noise
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val STARS = 130
private const val STAR_SEED = 90_211L
private const val LABEL_GAP = 4f
private const val LINE = 1.2f
private const val PATH_LINE = 2f
private const val FAR_ALPHA = 0.55f
private const val SUN_SIZE = 0.072f
private const val SUN_INSIDE = 0.47f
private const val SPHERE_TALL = 2.6f
private const val BELT_ROCKS = 340
private const val BELT_WIDTH = 0.13f
private const val PATH_STEPS = 40
private const val QUARTER_TURN = 90f
private const val DEGREES = (180.0 / PI).toFloat()
private val sunCore = Color(0xFFFFE6A3)
private val sunEdge = Color(0xFFFFA63D)

/** The radius of each world in shares of the window's shorter side, with the whole system in view. */
private val worldSizes =
    mapOf(
        BodyId.EARTH to 0.040f,
        BodyId.MOON to 0.019f,
        BodyId.MARS to 0.031f,
        BodyId.BELT to 0.027f,
        BodyId.EUROPA to 0.020f
    )
private const val UNKNOWN_SIZE = 0.020f
private const val GIANT_SIZE = 0.056f
private const val SHIP_SIZE = 0.060f

/** A cargo ship on its way. */
class ShipOnMap(
    val id: String,
    val flight: SkyFlight,
    val color: Color
)

/** What the crew knows about the sky, and what flies there. */
class SkyNews(
    val here: BodyId,
    /** Worlds where the crew's flag stands. */
    val landed: Set<BodyId>,
    /** Somebody has had the idea to go there. Earth and the Moon can be seen from home. */
    val known: Set<BodyId>,
    val ships: List<ShipOnMap>,
    /** The ship whose way is shown more clearly. */
    val pickedShip: String? = null,
    /** What is there of the Dyson Sphere. */
    val sphere: Set<ProjectId> = emptySet()
)

/** Where things are on screen right now, in dp. Fingers and screen readers need to know as well. */
class SkyView(
    val camera: SkyCamera,
    val sec: Double
) {
    private val short = minOf(camera.window.width, camera.window.height)

    val sun: Offset = camera.toScreen(Offset.Zero, sec)
    internal val sunRadius: Float = short * SUN_SIZE * camera.growth
    internal val sphereReach: Float = sunRadius * SUN_INSIDE * SPHERE_TALL
    val shipSide: Float = (short * SHIP_SIZE * camera.growth).coerceIn(SMALLEST_SHIP, LARGEST_SHIP)

    /** The giant planet that Europa goes around. Nobody can land there. */
    internal val giant: Offset = camera.toScreen(SkyMap.planet(BodyId.EUROPA, sec), sec)
    internal val giantRadius: Float = short * GIANT_SIZE * camera.growth

    fun center(world: BodyId): Offset = camera.toScreen(SkyMap.place(world, sec), sec)

    fun radius(
        world: BodyId,
        isKnown: Boolean = true
    ): Float = short * (if (isKnown) worldSizes.getValue(world) else UNKNOWN_SIZE) * camera.growth

    /** A ship that waits for room stays beside its goal. */
    fun ship(flight: SkyFlight): Offset {
        val flown = flight.flown(sec)
        if (flown < 1f) return camera.toScreen(flight.at(flown, sec), sec)
        val aside = radius(flight.to) + shipSide / 2f
        return center(flight.to) + Offset(aside, -aside / 2f)
    }

    private companion object {
        const val SMALLEST_SHIP = 26f
        const val LARGEST_SHIP = 64f
    }
}

/** What is written below something on the map. */
sealed interface SkyName {
    data class World(val world: BodyId) : SkyName

    data object Giant : SkyName

    data object Sphere : SkyName

    /** Nobody knows yet what this is. */
    data object Unknown : SkyName
}

/** Everything in dp. [label] is asked to write below each world. */
fun DrawScope.drawSolarSystem(
    art: JourneyArt?,
    view: SkyView,
    news: SkyNews,
    tokens: OrbitColorTokens,
    seconds: Float,
    label: DrawScope.(SkyName, Offset) -> Unit
) {
    drawFarStars(view, tokens)
    for (world in BodyId.entries) drawOrbit(world, view, news, tokens)
    drawSunAndSphere(art, view, news, seconds)
    if (news.sphere.isNotEmpty()) label(SkyName.Sphere, view.sun + Offset(0f, view.sphereReach + LABEL_GAP))
    for (ship in news.ships) drawWay(ship, view, isPicked = ship.id == news.pickedShip, tokens)
    // What is nearer to the viewer lies over what is behind it.
    val worlds = BodyId.entries.sortedBy { view.center(it).y }
    val (behind, inFront) = worlds.partition { view.center(it).y < view.giant.y }
    for (world in behind) drawWorldOnMap(art, world, view, news, tokens, seconds, label)
    if (BodyId.EUROPA in news.known) {
        if (art != null) drawGiant(art, view.giant, view.giantRadius, view.sun)
        label(SkyName.Giant, view.giant + Offset(0f, view.giantRadius + LABEL_GAP))
    }
    for (world in inFront) drawWorldOnMap(art, world, view, news, tokens, seconds, label)
    if (art == null) return
    for (ship in news.ships) drawShip(art, ship, view, seconds)
}

private const val LABEL_BELOW = 1.25f
private const val HERE_RING = 1.35f

private fun DrawScope.drawWorldOnMap(
    art: JourneyArt?,
    world: BodyId,
    view: SkyView,
    news: SkyNews,
    tokens: OrbitColorTokens,
    seconds: Float,
    label: DrawScope.(SkyName, Offset) -> Unit
) {
    val center = view.center(world)
    if (world !in news.known) {
        val radius = view.radius(world, isKnown = false)
        drawCircle(tokens.ringLine, radius, center)
        label(SkyName.Unknown, center + Offset(0f, radius + LABEL_GAP))
    } else if (art != null) {
        drawKnownWorld(art, world, view, news, tokens)
        if (world == BodyId.EARTH) drawSatellite(art, center, view.radius(world), seconds)
        label(SkyName.World(world), center + Offset(0f, view.radius(world) * LABEL_BELOW + LABEL_GAP))
    }
}

private fun DrawScope.drawKnownWorld(
    art: JourneyArt,
    world: BodyId,
    view: SkyView,
    news: SkyNews,
    tokens: OrbitColorTokens
) {
    val center = view.center(world)
    val radius = view.radius(world)
    drawWorld(art, world, center, radius, view.sun)
    if (world == news.here) drawCircle(tokens.primaryAccent, radius * HERE_RING, center, style = Stroke(PATH_LINE))
    if (world in news.landed) drawFlag(art, center - Offset(0f, radius), radius)
}

/** Once something is built around it, the Sun makes room for that. */
private fun DrawScope.drawSunAndSphere(
    art: JourneyArt?,
    view: SkyView,
    news: SkyNews,
    seconds: Float
) {
    if (art == null || news.sphere.isEmpty()) {
        drawSun(view.sun, view.sunRadius)
    } else {
        val radius = view.sunRadius * SUN_INSIDE
        drawSphere(art, SphereState(news.sphere), view.sun, radius, seconds) { drawSun(view.sun, radius) }
    }
}

private fun DrawScope.drawSun(
    sun: Offset,
    radius: Float
) {
    val glow = radius * 3.2f
    val shine = listOf(sunEdge.copy(alpha = 0.55f), Color.Transparent)
    drawCircle(Brush.radialGradient(shine, sun, glow), glow, sun)
    drawCircle(Brush.radialGradient(listOf(sunCore, sunEdge), sun, radius), radius, sun)
}

private fun DrawScope.drawOrbit(
    world: BodyId,
    view: SkyView,
    news: SkyNews,
    tokens: OrbitColorTokens
) {
    val around = SkyMap.moonReach(world)
    when {
        around != null -> {
            // Earth's own path is drawn with Earth.
            if (world == BodyId.EUROPA) {
                drawEllipse(view.sun, SkyMap.reach(world), view, tokens.ringLine.copy(FAR_ALPHA), Stroke(LINE))
            }
            val middle = view.camera.toScreen(SkyMap.planet(world, view.sec), view.sec)
            drawEllipse(middle, around, view, tokens.ringLine, Stroke(LINE))
        }
        world == BodyId.BELT && world in news.known -> drawRockBelt(view, tokens)
        else -> drawEllipse(view.sun, SkyMap.reach(world), view, tokens.ringLine.copy(FAR_ALPHA), Stroke(LINE))
    }
}

/** A circle on the map. [reach] is in units of the map. */
private fun DrawScope.drawEllipse(
    middle: Offset,
    reach: Float,
    view: SkyView,
    color: Color,
    line: Stroke
) {
    val wide = reach * view.camera.unit
    val tall = wide * view.camera.tilt
    drawOval(color, middle - Offset(wide, tall), Size(wide * 2f, tall * 2f), style = line)
}

/** Countless rocks share one orbit. */
private fun DrawScope.drawRockBelt(
    view: SkyView,
    tokens: OrbitColorTokens
) {
    val reach = SkyMap.reach(BodyId.BELT)
    val world = SkyMap.place(BodyId.BELT, view.sec)
    val turned = atan2(world.y, world.x)
    for (nth in 0 until BELT_ROCKS) {
        val angle = turned + noise(nth * 1.3f) * FULL_TURN
        val distance = reach + (noise(nth * 4.7f) * 2f - 1f) * BELT_WIDTH
        val spot = view.camera.toScreen(polar(distance, angle), view.sec)
        val rock = (0.6f + 1.5f * noise(nth * 8.1f)) * view.camera.growth
        val color = tokens.onSurfaceMuted.copy(alpha = 0.30f + 0.45f * noise(nth * 2.9f))
        drawCircle(color, rock, spot)
    }
}

/** Dashes lead to where the ship will meet its goal. What it has already flown is faint. */
private fun DrawScope.drawWay(
    ship: ShipOnMap,
    view: SkyView,
    isPicked: Boolean,
    tokens: OrbitColorTokens
) {
    val flown = ship.flight.flown(view.sec)
    if (flown >= 1f) return
    val dashes = PathEffect.dashPathEffect(floatArrayOf(7f, 6f))
    val wide = if (isPicked) PATH_LINE * 1.6f else PATH_LINE
    val line = Stroke(wide, pathEffect = dashes)
    val behind = if (isPicked) 0.45f else 0.22f
    val ahead = if (isPicked) 1f else 0.75f
    drawPath(way(ship.flight, 0f, flown, view), ship.color, behind, line)
    drawPath(way(ship.flight, flown, 1f, view), ship.color, ahead, line)
    val goal = view.camera.toScreen(ship.flight.goal(view.sec), view.sec)
    val ring = view.radius(ship.flight.to) * 1.1f
    val ringAlpha = ahead * 0.7f
    drawCircle(tokens.onSurfaceMuted, ring, goal, ringAlpha, Stroke(LINE, pathEffect = dashes))
}

private fun way(
    flight: SkyFlight,
    from: Float,
    to: Float,
    view: SkyView
): Path {
    val path = Path()
    for (step in 0..PATH_STEPS) {
        val spot = view.camera.toScreen(flight.at(from + (to - from) * step / PATH_STEPS, view.sec), view.sec)
        if (step == 0) path.moveTo(spot.x, spot.y) else path.lineTo(spot.x, spot.y)
    }
    return path
}

private fun DrawScope.drawShip(
    art: JourneyArt,
    ship: ShipOnMap,
    view: SkyView,
    seconds: Float
) {
    val flight = ship.flight
    val flown = flight.flown(view.sec)
    val center = view.ship(flight)
    val isWaiting = flown >= 1f
    val step = 0.01f
    val before = view.camera.toScreen(flight.at((flown - step).coerceAtLeast(0f), view.sec), view.sec)
    val after = view.camera.toScreen(flight.at((flown + step).coerceAtMost(1f), view.sec), view.sec)
    val way = after - before
    val heading = if (isWaiting) 0f else atan2(way.y, way.x) * DEGREES + QUARTER_TURN
    // It is small when it leaves and when it arrives, as if it came from the ground.
    val grown = if (isWaiting) 1f else (minOf(flown, 1f - flown) * 14f).coerceIn(0.35f, 1f)
    val glow = view.shipSide * 0.75f * grown
    val shine = listOf(ship.color.copy(alpha = 0.55f), Color.Transparent)
    drawCircle(Brush.radialGradient(shine, center, glow), glow, center)
    drawFlyingCargoShip(art, flight.from, center, view.shipSide * grown, heading, seconds.takeIf { !isWaiting })
}

private fun DrawScope.drawFlag(
    art: JourneyArt,
    foot: Offset,
    worldRadius: Float
) {
    val picture = art.of(JourneyPicture.FLAG)
    val height = worldRadius * 1.3f
    val width = height * picture.width / picture.height
    drawPicture(picture, Rect(foot - Offset(0f, height), Size(width, height)))
}

private fun DrawScope.drawSatellite(
    art: JourneyArt,
    earth: Offset,
    earthRadius: Float,
    seconds: Float
) {
    val turn = 2.4f + seconds * 0.35f
    val center = earth + Offset(cos(turn), sin(turn)) * (earthRadius * 1.7f)
    val picture = art.of(JourneyPicture.SATELLITE)
    val width = earthRadius * 0.85f
    val shape = Size(width, width * picture.height / picture.width)
    rotate(turn * DEGREES, center) { drawPicture(picture, center, shape) }
}

/** The stars are so far away that they hardly move with the view. */
private fun DrawScope.drawFarStars(
    view: SkyView,
    tokens: OrbitColorTokens
) {
    val window = view.camera.window
    val middle = view.camera.middle(view.sec)
    var rng = STAR_SEED
    repeat(STARS) {
        val (x, afterX) = DeterministicRng.nextDouble(rng)
        val (y, afterY) = DeterministicRng.nextDouble(afterX)
        val (light, next) = DeterministicRng.nextDouble(afterY)
        rng = next
        val alpha = 0.25f + 0.55f * light.toFloat()
        val dot = 0.6f + 0.9f * light.toFloat()
        val depth = 0.02f + 0.03f * light.toFloat()
        val across = (x.toFloat() - middle.x * depth).mod(1f)
        val down = (y.toFloat() - middle.y * depth).mod(1f)
        drawCircle(tokens.starTint.copy(alpha = alpha), dot, Offset(across * window.width, down * window.height))
    }
}
