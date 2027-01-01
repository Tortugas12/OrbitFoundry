package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.sin

private val cream = Color(0xFFEBDCC0)
private val sand = Color(0xFFD3AE84)
private val rust = Color(0xFFA96F4E)
private val storm = Color(0xFFC4593C)
private val haze = Color(0xFFE8C79B)
private val dark = Color(0xFF05060F)
private const val STEPS = 24

/** One belt of clouds: where it lies between the poles at -1 and 1, and how tall it is. */
private class Band(
    val y: Float,
    val height: Float,
    val color: Color,
    val waves: Float
)

private val bands =
    listOf(
        Band(-0.84f, 0.20f, rust, 2f),
        Band(-0.52f, 0.12f, sand, 5f),
        Band(-0.27f, 0.24f, rust, 7f),
        Band(0.06f, 0.07f, sand, 9f),
        Band(0.30f, 0.20f, rust, 6f),
        Band(0.58f, 0.13f, sand, 4f),
        Band(0.86f, 0.20f, rust, 2f)
    )

/** The giant planet with its belts of clouds and its storm. The side away from the [sun] is dark. */
internal fun DrawScope.drawGiant(
    center: Offset,
    radius: Float,
    sun: Offset
) {
    val halo = radius * 1.25f
    val glow = haze.copy(alpha = 0.22f)
    drawCircle(Brush.radialGradient(listOf(glow, Color.Transparent), center, halo), halo, center)
    val disc = Path().apply { addOval(Rect(center, radius)) }
    clipPath(disc) {
        drawCircle(cream, radius, center)
        for (band in bands) drawBand(band, center, radius)
        drawStorm(center, radius)
        val toSun = (sun - center) / (sun - center).getDistance().coerceAtLeast(1f)
        val lit = center + toSun * (radius * 0.5f)
        val reach = radius * 1.5f
        val night = dark.copy(alpha = 0.78f)
        val dusk = 0.4f
        val shadow = Brush.radialGradient(dusk to Color.Transparent, 1f to night, center = lit, radius = reach)
        drawCircle(shadow, radius, center)
    }
}

/** The edges of a belt are wavy, and it is a little lighter in the middle. */
private fun DrawScope.drawBand(
    band: Band,
    center: Offset,
    radius: Float
) {
    val wave = radius * 0.018f
    val layers = listOf(1f to 0.55f, 0.6f to 0.45f)
    for ((share, alpha) in layers) {
        val half = band.height * share * radius / 2f
        val middle = center.y + band.y * radius
        val path = Path()
        for (step in 0..STEPS) {
            val x = center.x - radius + 2f * radius * step / STEPS
            val y = middle - half + wave * sin(step * band.waves / STEPS * FULL_TURN)
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        for (step in STEPS downTo 0) {
            val x = center.x - radius + 2f * radius * step / STEPS
            path.lineTo(x, middle + half + wave * sin(step * band.waves / STEPS * FULL_TURN + 1f))
        }
        path.close()
        drawPath(path, band.color, alpha)
    }
}

private fun DrawScope.drawStorm(
    planet: Offset,
    radius: Float
) {
    val center = planet + Offset(radius * 0.34f, radius * 0.37f)
    val wide = radius * 0.20f
    val faint = 0.8f
    val rings = listOf(1.35f to cream, 1f to storm, 0.5f to rust)
    for ((share, color) in rings) {
        val size = Size(wide * 2f * share, wide * 1.1f * share)
        drawOval(color, center - Offset(size.width / 2f, size.height / 2f), size, faint)
    }
}
