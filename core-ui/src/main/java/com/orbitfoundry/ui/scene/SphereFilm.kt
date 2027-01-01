package com.orbitfoundry.ui.scene

/** What can be seen at one moment of the film. Everything goes from 0 to 1. */
class SphereMoment(
    /** How far the part has come on its way to the Sun. */
    val way: Float,
    /** Goes out again right after the part has found its place. */
    val flash: Float,
    /** The light that runs out to every world once the part, or the whole sphere, is at work. */
    val wave: Float,
    /** How close everything around the Sun has come together. */
    val gathered: Float,
    /** How much of the finished sphere there is. */
    val closed: Float,
    /** The Sun shines brighter than it should. */
    val blaze: Float,
    /** Nothing but light. */
    val white: Float,
    /** The sky of another universe. */
    val strange: Float,
    val darkness: Float
)

/** A part flies to the Sun and finds its place. With the last one the sphere closes, and then something goes wrong. */
class SphereFilm(val isLast: Boolean) {
    val seconds: Float = if (isLast) WHOLE else SHORT

    fun at(time: Float): SphereMoment {
        val out = if (isLast) 0f else share(time, SHORT - FADE, SHORT)
        return SphereMoment(
            way = share(time, LEAVES, ARRIVES),
            flash = if (time >= ARRIVES) 1f - share(time, ARRIVES, FLASH_ENDS) else 0f,
            wave = if (isLast) share(time, CLOSED, BLAZES) else share(time, ARRIVES, WAVE_ENDS),
            gathered = last(time, GATHERS, CLOSED),
            closed = last(time, CLOSES, CLOSED),
            blaze = last(time, BLAZES, WHITE),
            white = last(time, WHITENS, WHITE) * (1f - share(time, CLEARS, CLEAR)),
            strange = if (isLast && time >= WHITE) 1f else 0f,
            darkness = maxOf(1f - share(time, 0f, FADE), out)
        )
    }

    private fun last(
        time: Float,
        from: Float,
        to: Float
    ): Float = if (isLast) share(time, from, to) else 0f

    private fun share(
        time: Float,
        from: Float,
        to: Float
    ): Float = ((time - from) / (to - from)).coerceIn(0f, 1f)

    private companion object {
        const val SHORT = 7f
        const val WHOLE = 16f
        const val FADE = 0.6f
        const val LEAVES = 0.4f
        const val ARRIVES = 4.4f
        const val FLASH_ENDS = 6f
        const val WAVE_ENDS = 6.4f
        const val GATHERS = 4.8f
        const val CLOSES = 6.2f
        const val CLOSED = 7.4f
        const val BLAZES = 9.6f
        const val WHITENS = 11.4f
        const val WHITE = 12.4f
        const val CLEARS = 13f
        const val CLEAR = 15f
    }
}
