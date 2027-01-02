package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val starCore = Color(0xFFFFF3CF)
private val starEdge = Color(0xFFFFB24A)
private val cyanArc = Color(0xFF4BE2FF)
private val riftViolet = Color(0xFFC56BFF)
private val skyTop = Color(0xFF060818)
private val skyLow = Color(0xFF151A3A)
private val strangeTop = Color(0xFF1B0618)
private val strangeLow = Color(0xFF06302F)
private val strangeStar = Color(0xFFFFB3A0)
private val strangeCloud = Color(0xFFB23A8E)
private val otherCloud = Color(0xFF2FA58C)

private const val STATION_GLOW_MULT = 0.9f
private const val STATION_GLOW_BASE = 0.22f
private const val STATION_GLOW_WAVE = 0.25f
private const val BEAM_WIDTH_SHARE = 0.08f
private const val TRAVELLER_GLOW_MULT = 0.72f
private const val TRAVELLER_GLOW_ALPHA = 0.32f
private const val WAVE_RINGS = 4
private const val WAVE_STROKE = 2.6f
private const val RIFT_RAYS = 6
private const val RIFT_GLOW_ALPHA = 0.75f
private const val CLOUD_ONE_X = 0.20f
private const val CLOUD_ONE_Y = 0.24f
private const val CLOUD_TWO_X = 0.84f
private const val CLOUD_TWO_Y = 0.68f
private const val CLOUD_ALPHA = 0.38f
private const val STAR_BASE_R = 0.6f
private const val STAR_VAR_R = 1.2f
private const val STAR_BASE_A = 0.3f
private const val STAR_VAR_A = 0.6f
private const val FLASH_REACH_MULT = 4.2f

private class FilmStage(
    size: Size,
    isElsewhere: Boolean
) {
    private val isTall = size.height > size.width
    val short = size.minDimension
    private val height =
        when {
            isTall -> 0.37f
            isElsewhere -> 0.25f
            else -> 0.42f
        }
    val sun = Offset(size.width * (if (isTall) 0.50f else 0.56f), size.height * height)
    val radius = short * 0.095f
    val station = Offset(size.width * 0.16f, size.height * (if (isTall) 0.74f else 0.78f))
    val stationSize = short * 0.18f
}

/** One moment of the Dyson Sphere assembly or 3-act Ignition Finale film. */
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
    val stage = FilmStage(size, isElsewhere)
    val shake =
        if (moment.surge > 0.2f && !isElsewhere) {
            val mag = (moment.surge - 0.2f) * 6f
            Offset(sin(seconds * 52f) * mag, cos(seconds * 61f) * mag)
        } else {
            Offset.Zero
        }
    val sunPos = stage.sun + shake
    drawSky(size, isElsewhere, moment.surge)
    val hasArrived = moment.way >= 1f
    if (!isElsewhere) {
        drawStationOrigin(art, stage.station, stage.stationSize, moment.wave, sunPos)
        drawWave(stage, sunPos, moment.wave, moment.surge, size)
    }
    val parts = if (hasArrived) before + part else before
    val sphere = SphereState(parts, moment.gathered, moment.closed, moment.surge)
    drawSphere(art, sphere, sunPos, stage.radius, seconds) {
        if (!isElsewhere) drawStar(sunPos, stage.radius, moment.blaze, moment.surge)
    }
    if (!hasArrived) drawTraveller(art, part, stage, sunPos, moment.way)
    if (moment.rift > 0f && !isElsewhere) drawRift(sunPos, stage.radius, moment.rift, seconds)
    val flash = moment.flash * moment.flash * 0.85f
    if (flash > 0f) drawGlow(sunPos, stage.radius * FLASH_REACH_MULT, starCore, flash)
    if (moment.white > 0f) drawRect(Color.White, size = size, alpha = moment.white)
    if (moment.darkness > 0f) drawRect(Color.Black, size = size, alpha = moment.darkness)
    if (from.ordinal < 0) return
}

private fun DrawScope.drawStationOrigin(
    art: JourneyArt,
    center: Offset,
    wide: Float,
    wave: Float,
    sun: Offset
) {
    drawGlow(center, wide * STATION_GLOW_MULT, cyanArc, STATION_GLOW_BASE + STATION_GLOW_WAVE * wave)
    val pic = art.constructionStation()
    drawPicture(pic, center, Size(wide, wide * pic.height / pic.width))
    if (wave > 0f && wave < 1f) {
        val strength = sin(wave * PI.toFloat())
        val beam = listOf(starCore.copy(alpha = 0.85f * strength), cyanArc.copy(alpha = 0.2f * strength))
        drawLine(Brush.linearGradient(beam, sun, center), sun, center, wide * BEAM_WIDTH_SHARE)
    }
}

private fun DrawScope.drawStar(
    center: Offset,
    radius: Float,
    blaze: Float,
    surge: Float
) {
    val glow = radius * (3.2f + 7.5f * blaze * blaze)
    val edgeColor = if (surge > 0.35f) riftViolet else starEdge
    val shine = listOf(edgeColor.copy(alpha = 0.55f + 0.45f * blaze), Color.Transparent)
    drawCircle(Brush.radialGradient(shine, center, glow), glow, center)
    val grown = radius * (1f + 0.55f * blaze)
    drawCircle(Brush.radialGradient(listOf(starCore, edgeColor), center, grown), grown, center)
}

private fun DrawScope.drawTraveller(
    art: JourneyArt,
    part: ProjectId,
    stage: FilmStage,
    sun: Offset,
    way: Float
) {
    val eased = way * way * (3f - 2f * way)
    val layer = sphereLayers[part]
    val picture = art.of(layer?.picture ?: JourneyPicture.CORE)
    val last = stage.radius * (layer?.width ?: 2.65f)
    val first = stage.short * 0.09f
    val middle = stage.short * 0.28f
    val near = 4f * eased * (1f - eased)
    val wide = (first + (last - first) * eased) * (1f - near) + middle * near
    val start = stage.station + Offset(stage.stationSize * 0.35f, -stage.stationSize * 0.35f)
    val bend = Offset(start.x + (sun.x - start.x) * 0.22f, sun.y - stage.short * 0.06f)
    val left = 1f - eased
    val center = start * (left * left) + bend * (2f * left * eased) + sun * (eased * eased)
    drawGlow(center, wide * TRAVELLER_GLOW_MULT, cyanArc, TRAVELLER_GLOW_ALPHA)
    val turn = (layer?.tiltDeg ?: 0f) * eased - 16f * near
    rotate(turn, center) { drawPicture(picture, center, Size(wide, wide * picture.height / picture.width)) }
}

private fun DrawScope.drawWave(
    stage: FilmStage,
    sun: Offset,
    wave: Float,
    surge: Float,
    size: Size
) {
    if (wave <= 0f || wave >= 1f) return
    val reach = size.maxDimension * 0.85f
    val ringColor = if (surge > 0.2f) riftViolet else starCore
    for (nth in 0 until WAVE_RINGS) {
        val along = wave * 1.45f - nth * 0.14f
        if (along !in 0f..1f) continue
        val fading = 0.55f * (1f - along)
        drawCircle(ringColor, stage.radius + reach * along, sun, fading, Stroke(WAVE_STROKE))
    }
}

private fun DrawScope.drawRift(
    sun: Offset,
    radius: Float,
    rift: Float,
    seconds: Float
) {
    val reach = radius * (2.5f + 5.5f * rift)
    drawGlow(sun, reach, riftViolet, RIFT_GLOW_ALPHA * rift)
    val whiteStroke = 3f * rift
    val violetStroke = 7f * rift
    for (i in 0 until RIFT_RAYS) {
        val a = i * (PI.toFloat() / 3f) + seconds * 0.6f
        val end = sun + Offset(cos(a), sin(a)) * (reach * (0.7f + 0.3f * sin(seconds * 8f + i)))
        drawLine(Color.White.copy(alpha = 0.85f * rift), sun, end, strokeWidth = whiteStroke)
        drawLine(riftViolet.copy(alpha = 0.65f * rift), sun, end, strokeWidth = violetStroke)
    }
}

private fun DrawScope.drawSky(
    size: Size,
    isElsewhere: Boolean,
    surge: Float
) {
    val colors = if (isElsewhere) listOf(strangeTop, strangeLow) else listOf(skyTop, skyLow)
    drawRect(Brush.verticalGradient(colors, 0f, size.height), size = size)
    if (surge > 0f && !isElsewhere) {
        drawRect(riftViolet, size = size, alpha = 0.18f * surge)
    }
    if (isElsewhere) {
        val wide = size.maxDimension * 0.55f
        drawGlow(Offset(size.width * CLOUD_ONE_X, size.height * CLOUD_ONE_Y), wide, strangeCloud, CLOUD_ALPHA)
        drawGlow(Offset(size.width * CLOUD_TWO_X, size.height * CLOUD_TWO_Y), wide, otherCloud, CLOUD_ALPHA)
    }
    val stars = if (isElsewhere) 200 else 115
    val shift = if (isElsewhere) 57.3f else 0f
    val tint = if (isElsewhere) strangeStar else DeepSpaceIndigoTokens.starTint
    for (nth in 0 until stars) {
        val spot = Offset(noise(nth * 1.9f + shift) * size.width, noise(nth * 2.7f + shift) * size.height)
        val light = noise(nth * 3.3f + shift)
        drawCircle(tint, STAR_BASE_R + STAR_VAR_R * light, spot, STAR_BASE_A + STAR_VAR_A * light)
    }
}
