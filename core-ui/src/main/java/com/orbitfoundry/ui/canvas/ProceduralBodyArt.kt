package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.hypot

private const val MOON_CRATER_COUNT = 7
private const val MOON_CRATER_SEED = 44109L

private val EARTH_OCEAN_LIGHT = Color(0xFF3B82F6)
private val EARTH_OCEAN_DARK = Color(0xFF1D4ED8)
private val EARTH_HALO = Color(0xFF38BDF8)
private val EARTH_RIM = Color(0xFF7DD3FC)
private val MOON_LIGHT_DARK_THEME = Color(0xFFD1D9E6)
private val MOON_LIGHT_LIGHT_THEME = Color(0xFFC5CEDB)
private val MOON_DARK_DARK_THEME = Color(0xFF7B879B)
private val MOON_DARK_LIGHT_THEME = Color(0xFF8B97AB)
private val MOON_CRATER_FILL = Color(0xFF525D70)
private val MOON_RIM = Color(0xFFE2E8F0)
private val TERMINATOR_SHADOW = Color(0xFF040712)

/**
 * Procedural multi-layer Compose Canvas art for the planets.
 * Uses zero bundled raster assets, adapts to all 3 themes, and freezes cleanly when [animPhase] is 0f.
 */
fun DrawScope.drawProceduralBody(
    bodyId: BodyId,
    center: Offset,
    radius: Float,
    unlocked: Boolean,
    tokens: OrbitColorTokens,
    animPhase: Float = 0f,
    sunCenter: Offset? = null
) {
    val lightDir = computeLightDirection(center, sunCenter)
    val lockedAlpha = 0.40f
    val alphaScale = if (unlocked) 1f else lockedAlpha
    drawBodyHalo(bodyId, center, radius, unlocked, tokens)

    val spherePath =
        Path().apply {
            addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
        }
    clipPath(spherePath) {
        when (bodyId) {
            BodyId.EARTH -> drawEarthSurface(center, radius, alphaScale, tokens, animPhase)
            BodyId.MOON -> drawMoonSurface(center, radius, alphaScale, tokens)
        }
        drawTerminatorShading(center, radius, lightDir, tokens, alphaScale)
    }
    drawRimHighlight(bodyId, center, radius, unlocked, tokens)
}

private fun computeLightDirection(
    center: Offset,
    sunCenter: Offset?
): Offset {
    val defaultDir = Offset(-0.65f, -0.55f)
    if (sunCenter == null) return defaultDir
    val dx = sunCenter.x - center.x
    val dy = sunCenter.y - center.y
    val len = hypot(dx, dy)
    return if (len > 1f) Offset(dx / len, dy / len) else defaultDir
}

private fun DrawScope.drawBodyHalo(
    bodyId: BodyId,
    center: Offset,
    radius: Float,
    unlocked: Boolean,
    tokens: OrbitColorTokens
) {
    if (!unlocked) return
    val haloColor =
        when (bodyId) {
            BodyId.EARTH -> EARTH_HALO
            BodyId.MOON -> tokens.onSurfaceMuted
        }
    val innerAlpha = if (tokens.isDark) 0.34f else 0.22f
    val haloRadius = radius * 1.48f
    drawCircle(
        brush =
            Brush.radialGradient(
                colors = listOf(haloColor.copy(alpha = innerAlpha), Color.Transparent),
                center = center,
                radius = haloRadius
            ),
        radius = haloRadius,
        center = center
    )
}

private fun DrawScope.drawEarthSurface(
    center: Offset,
    radius: Float,
    alpha: Float,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val gradOffset = radius * 0.25f
    val gradRadius = radius * 1.3f
    drawCircle(
        brush =
            Brush.radialGradient(
                colors = listOf(EARTH_OCEAN_LIGHT.copy(alpha = alpha), EARTH_OCEAN_DARK.copy(alpha = alpha)),
                center = Offset(center.x - gradOffset, center.y - gradOffset),
                radius = gradRadius
            ),
        radius = radius,
        center = center
    )
    val landColor = tokens.balanced.copy(alpha = 0.78f * alpha)
    val landOneTopLeft = Offset(center.x - radius * 0.62f, center.y - radius * 0.42f)
    val landOneSize = Size(radius * 0.78f, radius * 0.52f)
    drawOval(color = landColor, topLeft = landOneTopLeft, size = landOneSize)

    val landTwoColor = landColor.copy(alpha = 0.68f * alpha)
    val landTwoTopLeft = Offset(center.x + radius * 0.05f, center.y + radius * 0.02f)
    val landTwoSize = Size(radius * 0.64f, radius * 0.46f)
    drawOval(color = landTwoColor, topLeft = landTwoTopLeft, size = landTwoSize)

    val drift = (animPhase * radius * 0.9f) % (radius * 1.4f) - radius * 0.7f
    val cloudAlpha = (if (tokens.isDark) 0.42f else 0.55f) * alpha
    val cloudColor = Color.White.copy(alpha = cloudAlpha)
    val cloudOneStart = Offset(center.x - radius * 0.5f + drift, center.y - radius * 0.28f)
    val cloudOneEnd = Offset(center.x + radius * 0.22f + drift, center.y - radius * 0.22f)
    val cloudOneWidth = (radius * 0.11f).coerceAtLeast(1.5f)
    drawLine(
        color = cloudColor,
        start = cloudOneStart,
        end = cloudOneEnd,
        strokeWidth = cloudOneWidth,
        cap = StrokeCap.Round
    )

    val cloudTwoColor = cloudColor.copy(alpha = cloudAlpha * 0.8f)
    val cloudTwoStart = Offset(center.x - radius * 0.35f - drift * 0.6f, center.y + radius * 0.30f)
    val cloudTwoEnd = Offset(center.x + radius * 0.32f - drift * 0.6f, center.y + radius * 0.26f)
    val cloudTwoWidth = (radius * 0.09f).coerceAtLeast(1.2f)
    drawLine(
        color = cloudTwoColor,
        start = cloudTwoStart,
        end = cloudTwoEnd,
        strokeWidth = cloudTwoWidth,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawMoonSurface(
    center: Offset,
    radius: Float,
    alpha: Float,
    tokens: OrbitColorTokens
) {
    val lightRegolith = if (tokens.isDark) MOON_LIGHT_DARK_THEME else MOON_LIGHT_LIGHT_THEME
    val darkRegolith = if (tokens.isDark) MOON_DARK_DARK_THEME else MOON_DARK_LIGHT_THEME
    val gradOffset = radius * 0.3f
    val gradRadius = radius * 1.35f
    drawCircle(
        brush =
            Brush.radialGradient(
                colors = listOf(lightRegolith.copy(alpha = alpha), darkRegolith.copy(alpha = alpha)),
                center = Offset(center.x - gradOffset, center.y - gradOffset),
                radius = gradRadius
            ),
        radius = radius,
        center = center
    )
    var rng = MOON_CRATER_SEED
    val craterFill = MOON_CRATER_FILL.copy(alpha = 0.42f * alpha)
    val craterRim = Color.White.copy(alpha = 0.26f * alpha)
    repeat(MOON_CRATER_COUNT) {
        val (rx, s1) = DeterministicRng.nextDouble(rng)
        val (ry, s2) = DeterministicRng.nextDouble(s1)
        val (rr, s3) = DeterministicRng.nextDouble(s2)
        rng = s3
        val cx = center.x + ((rx.toFloat() - 0.5f) * 1.25f) * radius
        val cy = center.y + ((ry.toFloat() - 0.5f) * 1.25f) * radius
        val cr = radius * (0.09f + rr.toFloat() * 0.14f)
        val rimShift = cr * 0.14f
        val rimWidth = (cr * 0.18f).coerceAtLeast(1f)
        drawCircle(color = craterFill, radius = cr, center = Offset(cx, cy))
        drawCircle(
            color = craterRim,
            radius = cr,
            center = Offset(cx + rimShift, cy + rimShift),
            style = Stroke(width = rimWidth)
        )
    }
}

private fun DrawScope.drawTerminatorShading(
    center: Offset,
    radius: Float,
    lightDir: Offset,
    tokens: OrbitColorTokens,
    alpha: Float
) {
    val shadowShift = radius * 0.55f
    val shadowCenter = Offset(center.x - lightDir.x * shadowShift, center.y - lightDir.y * shadowShift)
    val shadowAlpha = (if (tokens.isDark) 0.62f else 0.36f) * alpha
    val lightShift = radius * 0.38f
    val gradCenter = Offset(center.x + lightDir.x * lightShift, center.y + lightDir.y * lightShift)
    val gradRadius = radius * 1.45f
    val shadowRadius = radius * 1.15f
    drawCircle(
        brush =
            Brush.radialGradient(
                colors = listOf(Color.Transparent, TERMINATOR_SHADOW.copy(alpha = shadowAlpha)),
                center = gradCenter,
                radius = gradRadius
            ),
        radius = shadowRadius,
        center = shadowCenter
    )
}

private fun DrawScope.drawRimHighlight(
    bodyId: BodyId,
    center: Offset,
    radius: Float,
    unlocked: Boolean,
    tokens: OrbitColorTokens
) {
    val rimColor =
        when (bodyId) {
            BodyId.EARTH -> EARTH_RIM
            BodyId.MOON -> MOON_RIM
        }
    val rimAlpha =
        when {
            !unlocked -> 0.25f
            tokens.isDark -> 0.65f
            else -> 0.55f
        }
    val strokeWidth = (radius * 0.06f).coerceIn(1.2f, 3f)
    drawCircle(
        color = rimColor.copy(alpha = rimAlpha),
        radius = radius,
        center = center,
        style = Stroke(width = strokeWidth)
    )
}
