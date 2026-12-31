package com.orbitfoundry.ui.components

/** Where things sit on a power bar, as shares of its length. */
data class PowerReading(
    val made: Float,
    val needed: Float,
    /** Where the action on offer would take both. */
    val nextMade: Float? = null,
    val nextNeeded: Float? = null
) {
    companion object {
        private const val SMALLEST_SCALE = 100.0
        private const val TEN = 10.0
        private val steps = listOf(1.0, 2.5, 5.0)

        /** The end of the scale: 100, 250, 500, 1000 and so on, so that it only changes now and then. */
        fun scaleFor(most: Double): Double {
            var decade = SMALLEST_SCALE
            while (most.isFinite()) {
                steps.firstOrNull { it * decade >= most }?.let { return it * decade }
                decade *= TEN
            }
            return SMALLEST_SCALE
        }

        /** Both in MW, now and after the action on offer. */
        fun of(
            made: Double,
            needed: Double,
            nextMade: Double = made,
            nextNeeded: Double = needed
        ): PowerReading {
            val scale = scaleFor(maxOf(maxOf(made, needed), maxOf(nextMade, nextNeeded)))

            fun share(value: Double) = (value / scale).coerceIn(0.0, 1.0).toFloat()
            return PowerReading(
                made = share(made),
                needed = share(needed),
                nextMade = share(nextMade).takeIf { nextMade != made },
                nextNeeded = share(nextNeeded).takeIf { nextNeeded != needed }
            )
        }
    }
}
