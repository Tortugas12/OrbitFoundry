package com.orbitfoundry.sim

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** [remainingSec] counts down to the end of an active storm, or to the start of the next one. */
data class StormForecast(
    val active: Boolean,
    val remainingSec: Double
)

/** Special rules that make each body play differently. Everything here is a pure function of the game state. */
object BodyRules {
    const val STORM_SOLAR_FACTOR = 0.4
    const val STORM_SILICA_BONUS = 0.5
    const val STORM_WINDOW_SEC = 7_200.0
    const val STORM_DURATION_SEC = 1_200.0
    const val VEIN_OUTPUT_BONUS = 1.0
    const val VEIN_REFILL_SEC = 43_200.0

    private const val MINUTE_SEC = 60.0
    private const val VEIN_MIN_SEC = 7_200.0
    private const val VEIN_RANGE_SEC = 10_800.0
    private const val WINDOW_SALT = 1_000_003L
    private const val SLOT_SALT = 7_919L

    /** Share of the interval that Mars spends in a storm. A zero-length interval asks about that instant. */
    fun stormFraction(
        bodyId: BodyId,
        state: GameState,
        intervalSec: Double
    ): Double {
        if (bodyId != BodyId.MARS) return 0.0
        val from = state.simTimeSec
        if (intervalSec <= 0.0) return if (marsForecast(state).active) 1.0 else 0.0
        val to = from + intervalSec
        var overlap = 0.0
        for (window in windowIndex(from)..windowIndex(to)) {
            val start = stormStart(state, window)
            overlap += max(0.0, min(to, start + STORM_DURATION_SEC) - max(from, start))
        }
        return overlap / intervalSec
    }

    fun marsForecast(state: GameState): StormForecast {
        val now = state.simTimeSec
        val window = windowIndex(now)
        val start = stormStart(state, window)
        val end = start + STORM_DURATION_SEC
        return when {
            now < start -> StormForecast(active = false, remainingSec = start - now)
            now < end -> StormForecast(active = true, remainingSec = end - now)
            else -> StormForecast(active = false, remainingSec = stormStart(state, window + 1L) - now)
        }
    }

    fun solarFactor(stormFraction: Double): Double = 1.0 - stormFraction * (1.0 - STORM_SOLAR_FACTOR)

    /** Storms blow in extra dust, which is raw material for Silica. */
    fun stormOutputFactor(
        type: ModuleType,
        stormFraction: Double
    ): Double = if (type == ModuleType.SILICA_REFINERY) 1.0 + stormFraction * STORM_SILICA_BONUS else 1.0

    fun minesVein(
        bodyId: BodyId,
        type: ModuleType?
    ): Boolean =
        bodyId == BodyId.ASTEROID_BELT && (type == ModuleType.TITANIUM_MINER || type == ModuleType.ORE_EXTRACTOR)

    /** How long a level 1 miner at full output takes to use up the vein under this slot. */
    fun veinCapacitySec(
        state: GameState,
        slotIndex: Int
    ): Double {
        val (roll, _) = DeterministicRng.nextDouble(state.currentSystem.seed + slotIndex * SLOT_SALT)
        return VEIN_MIN_SEC + roll * VEIN_RANGE_SEC
    }

    fun veinRemainingSec(
        body: BodyState,
        state: GameState,
        slotIndex: Int
    ): Double = (veinCapacitySec(state, slotIndex) - (body.veinUsedSec[slotIndex] ?: 0.0)).coerceAtLeast(0.0)

    fun veinRemainingFraction(
        body: BodyState,
        state: GameState,
        slotIndex: Int
    ): Double = veinRemainingSec(body, state, slotIndex) / veinCapacitySec(state, slotIndex)

    private fun windowIndex(timeSec: Double): Long = floor(timeSec / STORM_WINDOW_SEC).toLong()

    /** Storms start on a whole minute, so 1-minute offline ticks see exactly what 1-second ticks see. */
    private fun stormStart(
        state: GameState,
        window: Long
    ): Double {
        val (roll, _) = DeterministicRng.nextDouble(state.currentSystem.seed + window * WINDOW_SALT)
        val latestOffset = STORM_WINDOW_SEC - STORM_DURATION_SEC
        return window * STORM_WINDOW_SEC + floor(roll * latestOffset / MINUTE_SEC) * MINUTE_SEC
    }
}
