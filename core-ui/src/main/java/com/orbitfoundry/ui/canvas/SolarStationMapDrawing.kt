package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbitfoundry.ui.scene.JourneyArt
import com.orbitfoundry.ui.scene.drawPicture
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.sin

private val stationCyan = Color(0xFF4BE2FF)
private const val ORBIT_ALPHA = 0.25f
private const val ORBIT_STROKE = 1.2f
private const val DASH_ON = 4f
private const val DASH_OFF = 6f
private const val PULSE_BASE = 0.28f
private const val PULSE_AMP = 0.14f
private const val PULSE_SPEED = 2.5f
private const val GLOW_MULT = 2.0f
private const val SPRITE_MULT = 2.35f
private const val FALLBACK_MULT = 0.7f
private const val HERE_MULT = 1.45f
private const val HERE_STROKE = 2f

/** Draws the Solar Construction Station orbiting near the Sun on the Solar System map. */
internal fun DrawScope.drawSolarStationOnMap(
    art: JourneyArt?,
    view: SkyView,
    news: SkyNews,
    tokens: OrbitColorTokens,
    seconds: Float
) {
    if (!news.stationDeployed) return
    val orbitRadius = (view.station - view.sun).getDistance()
    drawCircle(
        color = stationCyan.copy(alpha = ORBIT_ALPHA),
        radius = orbitRadius,
        center = view.sun,
        style = Stroke(width = ORBIT_STROKE, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH_ON, DASH_OFF)))
    )
    val pos = view.station
    val r = view.stationRadius
    val pulse = PULSE_BASE + PULSE_AMP * sin(seconds * PULSE_SPEED)
    drawCircle(
        brush = Brush.radialGradient(listOf(stationCyan.copy(alpha = pulse), Color.Transparent), pos, r * GLOW_MULT),
        radius = r * GLOW_MULT,
        center = pos
    )
    if (art != null) {
        val pic = art.constructionStation()
        val wide = r * SPRITE_MULT
        drawPicture(pic, pos, Size(wide, wide * pic.height / pic.width))
    } else {
        drawCircle(stationCyan, r * FALLBACK_MULT, pos)
    }
    if (news.atStation) {
        drawCircle(tokens.primaryAccent, r * HERE_MULT, pos, style = Stroke(width = HERE_STROKE))
    }
}
