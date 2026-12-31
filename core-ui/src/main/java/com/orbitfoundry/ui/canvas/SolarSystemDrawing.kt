package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
import com.orbitfoundry.ui.scene.JourneyArt
import com.orbitfoundry.ui.scene.JourneyPicture
import com.orbitfoundry.ui.scene.drawPicture
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What can be labelled on the map. */
enum class SkyPlace {
    EARTH,
    MOON,
    MARS,
    UNKNOWN
}

private const val STARS = 90
private const val STAR_SEED = 90_211L
private const val MOON_ORBIT = 0.31f
private const val NEAR_ORBIT = 0.175f
private const val LABEL_GAP = 4f
private const val FULL_TURN = (2.0 * PI).toFloat()
private val sunCore = Color(0xFFFFE6A3)
private val sunEdge = Color(0xFFFFA63D)

private val marsPlace = Offset(0.80f, 0.20f)
private const val EARTH_SIZE = 0.115f
private const val NEAR_ORBIT_ALPHA = 0.6f
private const val FAR_ORBIT_ALPHA = 0.45f
private const val MARS_SIZE = 0.065f

/** Far worlds, by their place on the map and their size. The map says no more about them yet. */
private val farWorlds =
    listOf(
        Offset(0.90f, 0.46f) to 0.030f,
        Offset(0.82f, 0.76f) to 0.060f
    )
private const val UNKNOWN_MARS_SIZE = 0.045f

/** A cargo ship on its way. [flown] goes from 0 to 1. */
data class ShipOnMap(
    val from: BodyId,
    val to: BodyId,
    val flown: Float,
    val color: Color
)

/** What the crew knows about the sky, and what flies there. */
data class SkyNews(
    /** Worlds where the crew's flag stands. */
    val landed: Set<BodyId>,
    /** Somebody has had the idea to go there. */
    val knowsMars: Boolean,
    val ships: List<ShipOnMap>
)

/** Where a world is drawn. */
private class Spot(
    val center: Offset,
    val radius: Float
)

/** [label] is asked to write below each world. */
fun DrawScope.drawSolarSystem(
    art: JourneyArt?,
    seconds: Float,
    news: SkyNews,
    tokens: OrbitColorTokens,
    label: DrawScope.(SkyPlace, Offset) -> Unit
) {
    drawFarStars(tokens)
    val short = size.minDimension
    val sun = Offset(-short * 0.10f, size.height * 0.5f)
    val earth = Offset(size.width * 0.44f, size.height * 0.52f)
    val glow = short * 0.55f
    drawCircle(Brush.radialGradient(listOf(sunEdge.copy(alpha = 0.55f), Color.Transparent), sun, glow), glow, sun)
    val sunRadius = short * 0.24f
    drawCircle(Brush.radialGradient(listOf(sunCore, sunEdge), sun, sunRadius), sunRadius, sun)
    val thin = Stroke(1.2f * density)
    drawCircle(tokens.ringLine, (earth - sun).getDistance(), sun, style = thin)
    val unknown = if (news.knowsMars) farWorlds else farWorlds + (marsPlace to UNKNOWN_MARS_SIZE)
    for ((place, share) in unknown) {
        val spot = Offset(place.x * size.width, place.y * size.height)
        drawOrbit(spot, sun, tokens)
        drawCircle(tokens.ringLine, share * short, spot)
        label(SkyPlace.UNKNOWN, spot + Offset(0f, share * short + LABEL_GAP * density))
    }
    val mars = Spot(Offset(marsPlace.x * size.width, marsPlace.y * size.height), MARS_SIZE * short)
    if (news.knowsMars) drawOrbit(mars.center, sun, tokens)
    if (art == null) return
    val moonTurn = -0.7f + seconds * 0.02f
    val moon = Spot(earth + Offset(cos(moonTurn), sin(moonTurn)) * (short * MOON_ORBIT), short * 0.05f)
    val worlds = mapOf(BodyId.EARTH to Spot(earth, short * EARTH_SIZE), BodyId.MOON to moon, BodyId.MARS to mars)
    drawHome(art, worlds, sun, tokens)
    if (news.knowsMars) {
        drawWorld(art, BodyId.MARS, mars.center, mars.radius, sun)
        label(SkyPlace.MARS, mars.center + Offset(0f, mars.radius + LABEL_GAP * density))
    }
    for (ship in news.ships) drawShip(ship, worlds, tokens)
    for (spot in news.landed.map { worlds.getValue(it) }) {
        drawFlag(art, spot.center - Offset(0f, spot.radius), spot.radius)
    }
    drawSatellite(art, earth, seconds)
    label(SkyPlace.EARTH, earth + Offset(0f, short * NEAR_ORBIT + LABEL_GAP * density))
    label(SkyPlace.MOON, moon.center + Offset(0f, moon.radius + LABEL_GAP * density))
}

private fun DrawScope.drawOrbit(
    world: Offset,
    sun: Offset,
    tokens: OrbitColorTokens
) {
    val line = Stroke(1.2f * density)
    val color = tokens.ringLine.copy(alpha = FAR_ORBIT_ALPHA)
    drawCircle(color, (world - sun).getDistance(), sun, style = line)
}

/** Earth and the Moon with their orbits. */
private fun DrawScope.drawHome(
    art: JourneyArt,
    worlds: Map<BodyId, Spot>,
    sun: Offset,
    tokens: OrbitColorTokens
) {
    val short = size.minDimension
    val earth = worlds.getValue(BodyId.EARTH)
    val line = Stroke(1.2f * density)
    drawCircle(tokens.background, short * MOON_ORBIT, earth.center)
    drawCircle(tokens.ringLine, short * MOON_ORBIT, earth.center, style = line)
    drawCircle(tokens.primaryAccent.copy(alpha = NEAR_ORBIT_ALPHA), short * NEAR_ORBIT, earth.center, style = line)
    for (world in listOf(BodyId.EARTH, BodyId.MOON)) {
        val spot = worlds.getValue(world)
        drawWorld(art, world, spot.center, spot.radius, sun)
    }
}

/** From the edge of one world to the edge of the other. */
private fun DrawScope.drawShip(
    ship: ShipOnMap,
    worlds: Map<BodyId, Spot>,
    tokens: OrbitColorTokens
) {
    val from = worlds.getValue(ship.from)
    val to = worlds.getValue(ship.to)
    val way = to.center - from.center
    val distance = way.getDistance().coerceAtLeast(1f)
    val gone = (from.radius + ship.flown * (distance - from.radius - to.radius)) / distance
    val dot = size.minDimension * 0.011f
    val edge = dot * 1.7f
    drawCircle(tokens.background, edge, from.center + way * gone)
    drawCircle(ship.color, dot, from.center + way * gone)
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
    seconds: Float
) {
    val turn = 2.4f + seconds * 0.35f
    val center = earth + Offset(cos(turn), sin(turn)) * (size.minDimension * NEAR_ORBIT)
    val picture = art.of(JourneyPicture.SATELLITE)
    val fullTurnDegrees = 360f
    val width = size.minDimension * 0.085f
    val shape = Size(width, width * picture.height / picture.width)
    rotate(turn / FULL_TURN * fullTurnDegrees, center) { drawPicture(picture, center, shape) }
}

private fun DrawScope.drawFarStars(tokens: OrbitColorTokens) {
    var rng = STAR_SEED
    repeat(STARS) {
        val (x, afterX) = DeterministicRng.nextDouble(rng)
        val (y, afterY) = DeterministicRng.nextDouble(afterX)
        val (light, next) = DeterministicRng.nextDouble(afterY)
        rng = next
        val alpha = 0.25f + 0.55f * light.toFloat()
        val dot = (0.6f + 0.9f * light.toFloat()) * density
        drawCircle(
            tokens.starTint.copy(alpha = alpha),
            dot,
            Offset(x.toFloat() * size.width, y.toFloat() * size.height)
        )
    }
}
