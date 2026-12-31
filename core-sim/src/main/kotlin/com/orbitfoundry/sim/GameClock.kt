package com.orbitfoundry.sim

import kotlin.math.floor

/** The time on Earth in the game. */
data class GameTime(
    /** The first day is day 1. */
    val day: Long,
    /** From 0 up to, but not including, 24. */
    val hour: Double
)

/** One hour of play is one day in the game. Only the sky and the calendar follow it, never the factory. */
object GameClock {
    const val DAY_SEC = 3_600.0
    const val HOURS_PER_DAY = 24.0
    private const val FIRST_HOUR = 8.0

    fun of(simTimeSec: Double): GameTime {
        val days = simTimeSec.coerceAtLeast(0.0) / DAY_SEC + FIRST_HOUR / HOURS_PER_DAY
        val whole = floor(days)
        return GameTime(day = whole.toLong() + 1L, hour = (days - whole) * HOURS_PER_DAY)
    }
}
