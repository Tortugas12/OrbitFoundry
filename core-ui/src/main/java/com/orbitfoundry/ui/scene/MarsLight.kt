package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.orbitfoundry.sim.BodyId

/** A day on Mars is almost as long as one on Earth, but its sunsets are blue. [haze] is 1 in a dust storm. */
data class MarsLight(
    val hour: Float,
    override val haze: Float = 0f
) : SceneLight {
    private val day = DayLight(hour)

    /** Dark enough in a storm for the lamps to come on. */
    override val brightness: Float = day.brightness * (1f - STORM_DARK * haze)

    override val glow: Float
        get() = day.glow * (1f - haze)

    override val tint: Color
        get() = lerp(lerp(NIGHT_TINT, Color.White, day.brightness), STORM_TINT, haze * STORM_ON_LAND)

    override val sun: Offset?
        get() = day.sun

    /** Its two moons are too small to see from here. */
    override val neighbor: Offset?
        get() = null

    override val neighborWorld: BodyId
        get() = BodyId.EARTH

    override val sky: SkyColors
        get() = SkyColors.MARS

    private companion object {
        const val STORM_DARK = 0.4f
        const val STORM_ON_LAND = 0.6f
        val NIGHT_TINT = Color(0xFF8078A8)
        val STORM_TINT = Color(0xFFC98E68)
    }
}
