package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** How bright it is on Earth and where the sun and the Moon stand. [hour] is the time of day in the game. */
data class DayLight(val hour: Float) {
    /** 1 by day, 0 at night. */
    val brightness: Float = ramp(DAWN, hour) * (1f - ramp(DUSK, hour))

    val night: Float
        get() = 1f - brightness

    /** Strongest in the middle of dawn and of dusk, 0 by day and at night. */
    val glow: Float
        get() = 4f * brightness * night

    /** What the light does to every color on the ground. White changes nothing. */
    val tint: Color
        get() = lerp(lerp(NIGHT_TINT, Color.White, brightness), GLOW_TINT, glow * GLOW_ON_LAND)

    /** The land is only drawn anew when this changes, so it takes steps too small to notice. */
    fun inSteps(): Int = (brightness * STEPS).toInt()

    /** Null while it is below the horizon. Both are shares of the sky, from its top left corner. */
    val sun: Offset?
        get() = arc((hour - DAWN.start) / (DUSK.endInclusive - DAWN.start))

    /** It rises before dusk and sets after dawn, so it can be seen by day too. */
    val moon: Offset?
        get() {
            val sinceRise = (hour - MOONRISE + FULL_DAY) % FULL_DAY
            return arc(sinceRise / ((MOONSET - MOONRISE + FULL_DAY) % FULL_DAY))
        }

    companion object {
        private val DAWN = 5.5f..7.5f
        private val DUSK = 18.5f..20.5f
        private const val FULL_DAY = 24f
        private const val MOONRISE = 16f
        private const val MOONSET = 10f
        private const val STEPS = 32
        private const val GLOW_ON_LAND = 0.55f
        private const val MARGIN = 0.03f
        private const val HEIGHT = 0.74f
        private const val FLATNESS = 0.6f
        private val NIGHT_TINT = Color(0xFF7484C4)
        private val GLOW_TINT = Color(0xFFF0B79A)

        /** From 0 to 1 while [at] goes through [hours], gently at both ends. */
        private fun ramp(
            hours: ClosedFloatingPointRange<Float>,
            at: Float
        ): Float {
            val part = ((at - hours.start) / (hours.endInclusive - hours.start)).coerceIn(0f, 1f)
            return (1f - cos(part * PI).toFloat()) / 2f
        }

        private fun arc(part: Float): Offset? {
            if (part <= 0f || part >= 1f) return null
            val height = HEIGHT * sin(part * PI).toFloat().pow(FLATNESS)
            return Offset(MARGIN + part * (1f - 2f * MARGIN), 1f - height)
        }
    }
}
