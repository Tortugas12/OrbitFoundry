package com.orbitfoundry.ui.scene

/** Something that was just built or raised, and for how long already. */
data class GrowthMoment(
    /** Null for the common silo. */
    val pad: Int?,
    val seconds: Float
) {
    /** From 0 to 1 while the building swells and flashes. */
    val burst: Float
        get() = (seconds / BURST_SEC).coerceIn(0f, 1f)

    companion object {
        const val DURATION_MS = 3_000
        private const val BURST_SEC = 0.65f
    }
}
