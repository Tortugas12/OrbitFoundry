package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.sin

private const val STREAKS = 54
private const val CLOUDS = 6
private const val VEIL = 0.10f
private const val STREAK_ALPHA = 0.42f
private const val CLOUD_ALPHA = 0.20f
private const val GUST = 0.006f
private const val STREAK_WIDTH = 1.4f
private const val FLATNESS = 0.45f
private val blownDust = Color(0xFFF0C08F)
private val cloudDust = Color(0xFFD9925C)

/** Dust that blows over the land. Thin enough that everything can still be seen and tapped. */
internal fun DrawScope.drawStorm(
    layout: SceneLayout,
    light: SceneLight,
    seconds: Float
) {
    val size = layout.size
    val haze = light.haze
    val tone = Tone(light.tint)
    val dust = tone.of(cloudDust)
    drawRect(dust.copy(alpha = VEIL * haze), size = size)
    for (nth in 0 until CLOUDS) {
        val radius = size.width * (0.20f + 0.16f * noise(nth * 3.7f))
        val across = (noise(nth * 1.9f) + seconds * (0.030f + 0.025f * noise(nth * 5.1f))) % 1f
        val middle = Offset(across * (size.width + 2f * radius) - radius, size.height * (0.12f + 0.16f * nth))
        val brush =
            Brush.radialGradient(
                listOf(dust.copy(alpha = CLOUD_ALPHA * haze), Color.Transparent),
                middle,
                radius
            )
        scale(1f, FLATNESS, middle) { drawCircle(brush, radius, middle) }
    }
    val streak = tone.of(blownDust)
    for (nth in 0 until STREAKS) {
        val along = (noise(nth * 2.3f) + seconds * (0.22f + 0.30f * noise(nth * 7.7f))) % 1f
        val length = size.width * (0.03f + 0.07f * noise(nth * 4.1f))
        val x = along * (size.width + 2f * length) - length
        val gust = sin(seconds * 1.3f + nth) * size.height * GUST
        val y = noise(nth * 9.1f) * size.height + gust
        // Each one fades in and out on its way.
        val alpha = STREAK_ALPHA * haze * sin(along * PI).toFloat()
        drawLine(streak.copy(alpha = alpha), Offset(x, y), Offset(x + length, y), STREAK_WIDTH, StrokeCap.Round)
    }
}
