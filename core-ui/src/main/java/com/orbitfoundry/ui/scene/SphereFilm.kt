package com.orbitfoundry.ui.scene

/** Dramatic phase of the Dyson Sphere Ignition Finale. */
enum class FinaleAct {
    APPROACH,
    READY_TO_IGNITE,
    TRIUMPH,
    SURGE,
    RIFT
}

/** What can be seen at one moment of the film. Most values go from 0 to 1. */
class SphereMoment(
    /** How far the part has come on its way to the Sun. */
    val way: Float,
    /** Goes out again right after the part has found its place. */
    val flash: Float,
    /** The light that runs out to every world once the part, or the whole sphere, is at work. */
    val wave: Float,
    /** How close / locked everything around the Sun has come together. */
    val gathered: Float,
    /** How much of the ignited finished sphere glow is active. */
    val closed: Float,
    /** The Sun / sphere shines brighter than it should during the overload surge. */
    val blaze: Float,
    /** Nothing but light during the rift flash. */
    val white: Float,
    /** The sky of another universe after the rift. */
    val strange: Float,
    val darkness: Float,
    /** 0..1 intensity of the violet-gold overload surge (Act 2). */
    val surge: Float = 0f,
    /** 0..1 crack/rift expansion right before whiteout. */
    val rift: Float = 0f,
    /** Simulated power readout percentage (0..999) for the finale HUD. */
    val powerPercent: Int = 0,
    /** Current narrative phase for dialogue & UI overlays. */
    val act: FinaleAct = FinaleAct.APPROACH
)

/**
 * A part flies from the Solar Construction Station to the Sun and locks onto the sphere.
 * For the final Sphere Core, the film holds after docking so the player can tap "Ignite Dyson Sphere",
 * then plays the 3-act Triumph -> Overload Surge -> Alien Rift cliffhanger.
 */
class SphereFilm(val isLast: Boolean) {
    val seconds: Float = if (isLast) WHOLE else SHORT

    /** Time at which the Core finishes docking and waits for the player to tap Ignite. */
    val igniteHoldSec: Float = IGNITE_HOLD

    fun at(time: Float): SphereMoment {
        if (!isLast) return shortAt(time)
        val act =
            when {
                time < IGNITE_HOLD -> FinaleAct.APPROACH
                time < IGNITE_START -> FinaleAct.READY_TO_IGNITE
                time < SURGE_START -> FinaleAct.TRIUMPH
                time < WHITE_PEAK -> FinaleAct.SURGE
                else -> FinaleAct.RIFT
            }
        val ignite = share(time, IGNITE_START, IGNITE_FULL)
        val surge = share(time, SURGE_START, WHITE_PEAK)
        val rift = share(time, RIFT_START, WHITE_PEAK)
        val power =
            when {
                time < IGNITE_START -> 0
                time < SURGE_START -> (ignite * 100f).toInt().coerceIn(0, 100)
                time < WHITE_PEAK -> (100f + surge * surge * 899f).toInt().coerceIn(100, 999)
                else -> 0
            }
        return SphereMoment(
            way = share(time, LEAVES, ARRIVES),
            flash =
                maxOf(
                    if (time >= ARRIVES) 1f - share(time, ARRIVES, FLASH_ENDS) else 0f,
                    if (time >= IGNITE_START) 1f - share(time, IGNITE_START, IGNITE_START + IGNITE_FLASH_LEN) else 0f
                ),
            wave = share(time, WAVE_START, SURGE_START),
            gathered = share(time, ARRIVES, IGNITE_HOLD),
            closed = ignite,
            blaze = surge,
            white = share(time, WHITENS, WHITE_PEAK) * (1f - share(time, CLEARS, CLEAR)),
            strange = if (time >= WHITE_PEAK) 1f else 0f,
            darkness = 1f - share(time, 0f, FADE),
            surge = surge,
            rift = rift,
            powerPercent = power,
            act = act
        )
    }

    private fun shortAt(time: Float): SphereMoment {
        val out = share(time, SHORT - FADE, SHORT)
        return SphereMoment(
            way = share(time, LEAVES, ARRIVES),
            flash = if (time >= ARRIVES) 1f - share(time, ARRIVES, FLASH_ENDS) else 0f,
            wave = share(time, ARRIVES, WAVE_ENDS),
            gathered = 0f,
            closed = 0f,
            blaze = 0f,
            white = 0f,
            strange = 0f,
            darkness = maxOf(1f - share(time, 0f, FADE), out)
        )
    }

    private fun share(
        time: Float,
        from: Float,
        to: Float
    ): Float = ((time - from) / (to - from)).coerceIn(0f, 1f)

    companion object {
        const val SHORT = 7.2f
        const val IGNITE_HOLD = 4.5f
        const val IGNITE_START = 4.6f
        const val WHOLE = 32.0f

        private const val FADE = 0.6f
        private const val LEAVES = 0.4f
        private const val ARRIVES = 4.0f
        private const val FLASH_ENDS = 5.6f
        private const val IGNITE_FLASH_LEN = 1.8f
        private const val WAVE_ENDS = 6.6f
        private const val IGNITE_FULL = 8.4f
        private const val WAVE_START = 7.5f
        private const val SURGE_START = 15.5f
        private const val RIFT_START = 20.5f
        private const val WHITENS = 23.0f
        private const val WHITE_PEAK = 24.5f
        private const val CLEARS = 25.2f
        private const val CLEAR = 27.6f
    }
}
