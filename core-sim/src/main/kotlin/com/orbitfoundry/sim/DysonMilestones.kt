package com.orbitfoundry.sim

import kotlin.math.ceil

/** A share of the Dyson Sphere that, once built, helps the rest of this star system. The bonus ends with the jump. */
enum class DysonMilestone(val percent: Int) {
    FIRST_LIGHT(10),
    POWER_BEAMS(25),
    HALF_SHELL(50),
    STELLAR_FURNACE(75);

    fun segmentsNeeded(totalSegments: Int): Int = ceil(totalSegments * percent / PERCENT).toInt()

    fun isReached(dyson: DysonState): Boolean = dyson.segmentsCompleted >= segmentsNeeded(dyson.totalSegments)

    private companion object {
        const val PERCENT = 100.0
    }
}

object DysonMilestones {
    const val SOLAR_BONUS = 0.50
    const val POWER_BEAM_OUTPUT_BONUS = 0.15
    const val PAYLOAD_BONUS = 0.50
    const val FURNACE_OUTPUT_BONUS = 0.25

    fun next(dyson: DysonState): DysonMilestone? = DysonMilestone.entries.firstOrNull { !it.isReached(dyson) }

    fun reachedBetween(
        before: DysonState,
        after: DysonState
    ): List<DysonMilestone> = DysonMilestone.entries.filter { it.isReached(after) && !it.isReached(before) }

    fun solarMultiplier(dyson: DysonState): Double = bonus(dyson, DysonMilestone.FIRST_LIGHT, SOLAR_BONUS)

    fun outputMultiplier(dyson: DysonState): Double =
        bonus(dyson, DysonMilestone.POWER_BEAMS, POWER_BEAM_OUTPUT_BONUS) *
            bonus(dyson, DysonMilestone.STELLAR_FURNACE, FURNACE_OUTPUT_BONUS)

    fun payloadMultiplier(dyson: DysonState): Double = bonus(dyson, DysonMilestone.HALF_SHELL, PAYLOAD_BONUS)

    private fun bonus(
        dyson: DysonState,
        milestone: DysonMilestone,
        amount: Double
    ): Double = if (milestone.isReached(dyson)) 1.0 + amount else 1.0
}
