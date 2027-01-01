package com.orbitfoundry.sim

/**
 * Dust storms on Mars. They dim the sun and keep ships waiting, but they also drive wind turbines, carry heat away and
 * blow in Silica. So a storm asks for another factory than calm weather, and neither ever breaks anything.
 *
 * Every cycle has one storm. When it begins differs from cycle to cycle, always on a whole minute.
 */
object Weather {
    const val CYCLE_SEC = 7_200.0
    const val STORM_SEC = 2_400.0

    /** The first storm comes late, so the crew can settle in. */
    const val FIRST_CALM_SEC = CYCLE_SEC - STORM_SEC

    const val STORM_LIGHT = 0.25
    private const val STORM_WIND = 4.0
    private const val STORM_COOLING = 1.4
    private const val CALM_SIFTING = 0.4
    private const val STORM_SIFTING = 2.2

    /** With a weather mast the crew sets the sieves before the storm is there. */
    private const val READY_SIFTING = 2.75

    private const val EARLIEST_SEC = 1_800.0
    private const val STEP_SEC = 300.0
    private const val STEPS = 11L
    private const val STRIDE = 4L

    fun isStorm(
        body: BodyState,
        state: GameState
    ): Boolean {
        if (!Catalog.bodyDef(body.id).hasStorms) return false
        val since = sinceLanding(body, state)
        return since.mod(CYCLE_SEC) in stormWindow(cycleOf(since))
    }

    /** Until the next storm begins, or until this one is over. */
    fun changesInSec(
        body: BodyState,
        state: GameState
    ): Double {
        val since = sinceLanding(body, state)
        val cycle = cycleOf(since)
        val phase = since.mod(CYCLE_SEC)
        val start = startOf(cycle)
        return when {
            phase < start -> start - phase
            phase < start + STORM_SEC -> start + STORM_SEC - phase
            else -> CYCLE_SEC - phase + startOf(cycle + 1)
        }
    }

    /** True from the first storm on. */
    fun hasSeenStorm(
        body: BodyState,
        state: GameState
    ): Boolean = body.unlocked && Catalog.bodyDef(body.id).hasStorms && sinceLanding(body, state) >= FIRST_CALM_SEC

    /** What the crew can say about the next storm. Without a mast they only see the one that is there. */
    fun hasForecast(state: GameState): Boolean = state.journey.isDone(ProjectId.WEATHER_MAST)

    fun lightFactor(
        body: BodyState,
        state: GameState
    ): Double = if (isStorm(body, state)) STORM_LIGHT else 1.0

    /** What a wind turbine gets, 1 for the steady wind on Earth. */
    fun windAt(
        body: BodyState,
        state: GameState
    ): Double = Catalog.bodyDef(body.id).windMultiplier * if (isStorm(body, state)) STORM_WIND else 1.0

    fun coolingFactor(
        body: BodyState,
        state: GameState
    ): Double = if (isStorm(body, state)) STORM_COOLING else 1.0

    /** How the weather changes the work of a factory of this kind. */
    fun workFactor(
        type: ModuleType?,
        body: BodyState,
        state: GameState
    ): Double =
        when {
            type != ModuleType.SILICA_SIFTER -> 1.0
            !isStorm(body, state) -> CALM_SIFTING
            hasForecast(state) -> READY_SIFTING
            else -> STORM_SIFTING
        }

    private fun sinceLanding(
        body: BodyState,
        state: GameState
    ): Double = (state.simTimeSec - body.landedAtSec).coerceAtLeast(0.0)

    private fun cycleOf(sinceSec: Double): Long = (sinceSec / CYCLE_SEC).toLong()

    private fun stormWindow(cycle: Long): OpenEndRange<Double> = startOf(cycle)..<startOf(cycle) + STORM_SEC

    private fun startOf(cycle: Long): Double =
        if (cycle == 0L) FIRST_CALM_SEC else EARLIEST_SEC + (cycle * STRIDE % STEPS) * STEP_SEC
}
