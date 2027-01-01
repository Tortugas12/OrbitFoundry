package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.orbitfoundry.sim.BodyId

/** The light on a world at one moment. */
interface SceneLight {
    /** 1 by day, 0 at night. */
    val brightness: Float

    /** The colors of dawn and dusk. Only air can glow. */
    val glow: Float

    /** What the light does to every color on the ground. White changes nothing. */
    val tint: Color

    /** Null while it is below the horizon. This and [neighbor] are shares of the sky, from its top left corner. */
    val sun: Offset?

    /** Where the [neighborWorld] stands. */
    val neighbor: Offset?

    val neighborWorld: BodyId

    /** Where the giant planet stands that this world goes around. */
    val giant: Offset?
        get() = null

    /** Null without air: such a sky is always black. */
    val sky: SkyColors?

    /** Dust in the air, from 0 to 1. */
    val haze: Float
        get() = 0f

    /** Nothing but stars around the factory, above it and below. */
    val isInSpace: Boolean
        get() = false

    val night: Float
        get() = 1f - brightness

    /** The land is only drawn anew when this changes, so it takes steps too small to notice. */
    fun inSteps(): Int = (brightness * STEPS).toInt() + (haze * STEPS).toInt() * (STEPS + 1)

    private companion object {
        const val STEPS = 32
    }
}

/**
 * The Moon has no air, so there is no dawn and its sky is always black. Earth never moves there. [phase] goes from 0 at
 * sunrise over [SUNSET] to 1 at the next sunrise. It is fully dark exactly while solar panels stand still.
 */
data class LunarLight(val phase: Float) : SceneLight {
    override val brightness: Float =
        if (phase >= SUNSET) 0f else minOf(phase / DAWN, (SUNSET - phase) / DUSK).coerceAtMost(1f)

    override val glow: Float
        get() = 0f

    override val tint: Color
        get() = lerp(EARTHSHINE, Color.White, brightness)

    override val sun: Offset?
        get() = if (phase >= SUNSET) null else DayLight.arc(phase / SUNSET)

    override val neighbor: Offset
        get() = EARTH_SPOT

    override val neighborWorld: BodyId
        get() = BodyId.EARTH

    override val sky: SkyColors?
        get() = null

    companion object {
        const val SUNSET = 0.5f
        private const val DUSK = 0.02f

        /** Quick, so that the sun is up by the time the first crew lands. */
        private const val DAWN = 0.002f
        private val EARTHSHINE = Color(0xFF55659B)
        private val EARTH_SPOT = Offset(0.86f, 0.30f)
    }
}
