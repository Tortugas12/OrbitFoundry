package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.DysonStation
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.scene.JourneyArt
import com.orbitfoundry.ui.scene.SphereState
import com.orbitfoundry.ui.scene.drawDysonSphere
import kotlin.math.roundToInt
import kotlin.math.sin

private val spaceTop = Color(0xFF050816)
private val spaceBottom = Color(0xFF101830)
private val sunCore = Color(0xFFFFF3CF)
private val sunEdge = Color(0xFFFFA840)
private val dockCyan = Color(0xFF4BE2FF)
private val dockGold = Color(0xFFFFCF6E)
private val barBack = Color(0x88000000)

private const val HASH_MUL = 12.9898f
private const val HASH_SCALE = 43758.5453f
private const val STAR_COUNT = 65
private const val STAR_X_STEP = 1.9f
private const val STAR_Y_STEP = 2.7f
private const val STAR_B_STEP = 3.1f
private const val STAR_BASE_R = 0.7f
private const val STAR_VAR_R = 1.1f
private const val STAR_BASE_A = 0.25f
private const val STAR_VAR_A = 0.55f
private const val SUN_GLOW_MULT = 3.1f
private const val STATION_GLOW_MULT = 0.75f
private const val BERTH_STROKE = 2.2f
private const val BAR_Y_OFFSET = 12f
private const val BAR_HEIGHT = 5f
private const val BAR_WIDTH_SHARE = 0.10f
private const val BERTH_RADIUS_SHARE = 0.038f

/** Live close-up view of the Sun, layered Dyson Sphere under construction, and Solar Station docking berths. */
@Composable
internal fun DysonStationCanvas(
    state: GameState,
    art: JourneyArt?,
    modifier: Modifier = Modifier
) {
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last > 0L) seconds += ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                last = now
            }
        }
    }
    val built = remember(state.journey) { DysonSphere.built(state) }
    val docked = remember(state.shuttles) { DysonStation.dockedShuttles(state) }
    val isConstructing = state.dysonStation.activeBuild != null

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(spaceTop, spaceBottom), 0f, size.height))
        drawStarfield()
        val sun = Offset(size.width * 0.50f, size.height * 0.44f)
        val radius = size.minDimension * 0.16f
        if (art != null) {
            val sphere = SphereState(built, isConstructing = isConstructing)
            drawDysonSphere(art, sphere, sun, radius, seconds) { drawHeroSun(sun, radius) }
            drawStationAndBerths(art, docked, seconds)
        } else {
            drawHeroSun(sun, radius)
        }
    }
}

private fun starHash(seed: Float): Float {
    val raw = (sin(seed * HASH_MUL) * HASH_SCALE) % 1f
    return if (raw < 0f) raw + 1f else raw
}

private fun DrawScope.drawStarfield() {
    for (i in 0 until STAR_COUNT) {
        val x = starHash(i * STAR_X_STEP) * size.width
        val y = starHash(i * STAR_Y_STEP) * size.height
        val bright = starHash(i * STAR_B_STEP)
        drawCircle(
            Color.White,
            STAR_BASE_R + STAR_VAR_R * bright,
            Offset(x, y),
            alpha = STAR_BASE_A + STAR_VAR_A * bright
        )
    }
}

private fun DrawScope.drawHeroSun(
    sun: Offset,
    radius: Float
) {
    val glow = radius * SUN_GLOW_MULT
    drawCircle(Brush.radialGradient(listOf(sunEdge.copy(alpha = 0.55f), Color.Transparent), sun, glow), glow, sun)
    drawCircle(Brush.radialGradient(listOf(sunCore, sunEdge), sun, radius), radius, sun)
}

private fun DrawScope.drawStationAndBerths(
    art: JourneyArt,
    docked: List<ShuttleInFlight>,
    seconds: Float
) {
    val stationCenter = Offset(size.width * 0.17f, size.height * 0.73f)
    val stationW = size.minDimension * 0.40f
    val pic = art.constructionStation()
    val stationH = stationW * pic.height / pic.width
    val pulse = 0.22f + 0.10f * sin(seconds * 2.4f)
    val glowR = stationW * STATION_GLOW_MULT
    drawCircle(
        Brush.radialGradient(listOf(dockCyan.copy(alpha = pulse), Color.Transparent), stationCenter, glowR),
        glowR,
        stationCenter
    )
    drawImage(
        image = pic,
        dstOffset =
            IntOffset(
                (stationCenter.x - stationW / 2f).roundToInt(),
                (stationCenter.y - stationH / 2f).roundToInt()
            ),
        dstSize = IntSize(stationW.roundToInt(), stationH.roundToInt())
    )
    val berthStartX = size.width * 0.72f
    val berthY = size.height * 0.80f
    val gap = size.width * 0.095f
    for (i in 0 until DysonStation.MAX_DOCKING_BERTHS) {
        val bx = berthStartX + (i - 1) * gap
        val ship = docked.getOrNull(i)
        val color = if (ship != null) dockGold else dockCyan.copy(alpha = 0.45f)
        drawCircle(
            color,
            size.minDimension * BERTH_RADIUS_SHARE,
            Offset(bx, berthY),
            style = Stroke(width = BERTH_STROKE)
        )
        if (ship != null) {
            val leftShare = (ship.totalCargo / ship.unloadTotal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
            val barW = size.minDimension * BAR_WIDTH_SHARE
            drawRect(barBack, Offset(bx - barW / 2f, berthY + BAR_Y_OFFSET), Size(barW, BAR_HEIGHT))
            drawRect(dockGold, Offset(bx - barW / 2f, berthY + BAR_Y_OFFSET), Size(barW * leftShare, BAR_HEIGHT))
        }
    }
}
