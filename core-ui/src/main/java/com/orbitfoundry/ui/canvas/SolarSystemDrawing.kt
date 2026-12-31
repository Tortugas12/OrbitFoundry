package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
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
    val hasLanded: Boolean,
    val ships: List<ShipOnMap>
)

/** [label] is asked to write below each world. */
fun DrawScope.drawSolarSystem(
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
    drawHome(earth, sun, seconds, Home(hasLanded, ships), tokens, label)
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
    drawProceduralBody(BodyId.EARTH, earth, radius, unlocked = true, tokens = tokens, sunCenter = sun)
    val moonTurn = -0.7f + seconds * 0.02f
    val moon = earth + Offset(cos(moonTurn), sin(moonTurn)) * moonOrbit
    val moonRadius = short * 0.05f
    drawProceduralBody(BodyId.MOON, moon, moonRadius, unlocked = true, tokens = tokens, sunCenter = sun)
    val way = moon - earth
    val dot = short * 0.011f
    val rim = dot * 1.7f
    for (ship in home.ships) {
        val gone = radius / moonOrbit + ship.fromEarth * (1f - (radius + moonRadius) / moonOrbit)
        drawCircle(tokens.background, rim, earth + way * gone)
        drawCircle(ship.color, dot, earth + way * gone)
    }
    if (home.hasLanded) drawFlag(moon - Offset(0f, moonRadius), moonRadius, tokens)
    val turn = 2.4f + seconds * 0.35f
    val satelliteReach = short * 0.022f
    drawTinySatellite(earth + Offset(cos(turn), sin(turn)) * nearOrbit, satelliteReach, turn, tokens)
    label(SkyPlace.EARTH, earth + Offset(0f, nearOrbit + gap))
    label(SkyPlace.MOON, moon + Offset(0f, moonRadius + gap))
}

private fun DrawScope.drawFlag(
    foot: Offset,
    height: Float,
    tokens: OrbitColorTokens
) {
    val top = foot - Offset(0f, height)
    val pole = 1.5f * density
    val cloth = Size(height * 0.7f, height * 0.45f)
    drawLine(tokens.onBackground, foot, top, pole)
    drawRect(tokens.secondaryAccent, top, cloth)
}

private fun DrawScope.drawTinySatellite(
    center: Offset,
    reach: Float,
    turn: Float,
    tokens: OrbitColorTokens
) {
    val fullTurnDegrees = 360f
    rotate(turn / FULL_TURN * fullTurnDegrees, center) {
        val wing = Size(reach * 0.8f, reach * 0.7f)
        val left = Offset(-reach * 1.3f, -wing.height / 2f)
        val right = Offset(reach * 0.5f, -wing.height / 2f)
        drawRect(tokens.holdingCargo, center + left, wing)
        drawRect(tokens.holdingCargo, center + right, wing)
        val body = Size(reach, reach)
        drawRect(tokens.secondaryAccent, center - Offset(reach / 2f, reach / 2f), body)
    }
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
