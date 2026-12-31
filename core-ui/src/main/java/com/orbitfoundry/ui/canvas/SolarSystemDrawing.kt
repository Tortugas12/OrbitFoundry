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
enum class SkyPlace(val isReachable: Boolean) {
    EARTH(true),
    MOON(true),
    UNKNOWN(false)
}

data class SkyLabels(
    val earth: String,
    val moon: String,
    val unknown: String
) {
    fun of(place: SkyPlace): String =
        when (place) {
            SkyPlace.EARTH -> earth
            SkyPlace.MOON -> moon
            SkyPlace.UNKNOWN -> unknown
        }
}

private const val STARS = 90
private const val STAR_SEED = 90_211L
private const val FULL_TURN = (2.0 * PI).toFloat()
private val sunCore = Color(0xFFFFE6A3)
private val sunEdge = Color(0xFFFFA63D)

/** Far worlds, by their place on the map and their size. The map says no more about them yet. */
private val farWorlds =
    listOf(
        Offset(0.80f, 0.20f) to 0.045f,
        Offset(0.90f, 0.46f) to 0.030f,
        Offset(0.82f, 0.76f) to 0.060f
    )

/** A cargo ship on its way. [fromEarth] is 0 at Earth and 1 at the Moon. */
data class ShipOnMap(
    val fromEarth: Float,
    val color: Color
)

/** What orbits Earth or flies there. */
private class Home(
    val art: JourneyArt,
    val hasLanded: Boolean,
    val ships: List<ShipOnMap>
)

/** [label] is asked to write below each world. */
fun DrawScope.drawSolarSystem(
    art: JourneyArt?,
    seconds: Float,
    hasLanded: Boolean,
    ships: List<ShipOnMap>,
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
    for ((place, share) in farWorlds) {
        val spot = Offset(place.x * size.width, place.y * size.height)
        val orbitAlpha = 0.45f
        drawCircle(tokens.ringLine.copy(alpha = orbitAlpha), (spot - sun).getDistance(), sun, style = thin)
        drawCircle(tokens.ringLine, share * short, spot)
        val below = Offset(0f, share * short + 4f * density)
        label(SkyPlace.UNKNOWN, spot + below)
    }
    if (art != null) drawHome(earth, sun, seconds, Home(art, hasLanded, ships), tokens, label)
}

private fun DrawScope.drawHome(
    earth: Offset,
    sun: Offset,
    seconds: Float,
    home: Home,
    tokens: OrbitColorTokens,
    label: DrawScope.(SkyPlace, Offset) -> Unit
) {
    val short = size.minDimension
    val gap = 4f * density
    val radius = short * 0.115f
    val moonOrbit = short * 0.31f
    val nearOrbit = short * 0.175f
    val line = Stroke(1.2f * density)
    drawCircle(tokens.background, moonOrbit, earth)
    drawCircle(tokens.ringLine, moonOrbit, earth, style = line)
    drawCircle(tokens.primaryAccent.copy(alpha = 0.6f), nearOrbit, earth, style = line)
    drawWorld(home.art, BodyId.EARTH, earth, radius, sun)
    val moonTurn = -0.7f + seconds * 0.02f
    val moon = earth + Offset(cos(moonTurn), sin(moonTurn)) * moonOrbit
    val moonRadius = short * 0.05f
    drawWorld(home.art, BodyId.MOON, moon, moonRadius, sun)
    val way = moon - earth
    val dot = short * 0.011f
    val rim = dot * 1.7f
    for (ship in home.ships) {
        val gone = radius / moonOrbit + ship.fromEarth * (1f - (radius + moonRadius) / moonOrbit)
        drawCircle(tokens.background, rim, earth + way * gone)
        drawCircle(ship.color, dot, earth + way * gone)
    }
    val flagHeight = moonRadius * 1.3f
    if (home.hasLanded) drawFlag(home.art, moon - Offset(0f, moonRadius), flagHeight)
    val turn = 2.4f + seconds * 0.35f
    val satelliteWidth = short * 0.085f
    drawSatellite(home.art, earth + Offset(cos(turn), sin(turn)) * nearOrbit, satelliteWidth, turn)
    label(SkyPlace.EARTH, earth + Offset(0f, nearOrbit + gap))
    label(SkyPlace.MOON, moon + Offset(0f, moonRadius + gap))
}

private fun DrawScope.drawFlag(
    art: JourneyArt,
    foot: Offset,
    height: Float
) {
    val picture = art.of(JourneyPicture.FLAG)
    val width = height * picture.width / picture.height
    drawPicture(picture, Rect(foot - Offset(0f, height), Size(width, height)))
}

private fun DrawScope.drawSatellite(
    art: JourneyArt,
    center: Offset,
    width: Float,
    turn: Float
) {
    val picture = art.of(JourneyPicture.SATELLITE)
    val fullTurnDegrees = 360f
    val size = Size(width, width * picture.height / picture.width)
    rotate(turn / FULL_TURN * fullTurnDegrees, center) { drawPicture(picture, center, size) }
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
