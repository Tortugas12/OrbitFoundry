package com.orbitfoundry.sim

/** How a world with nights gets through the dark, worked out for a whole day and night. */
data class NightOutlook(
    /** The speed its power allows on average in the dark, up to 1. */
    val speed: Double,
    /** 0 without anything saved for the dark, 1 with both enough batteries and enough spare power by day, on average. */
    val groundwork: Double,
    /** Power that is still there in the dark, without the batteries. */
    val made: Double,
    /** What the batteries add while they last. */
    val fromBatteries: Double,
    val needed: Double
)

/** One hour of light, then one hour of dark, starting with the landing. Unlike on Earth the factory feels it. */
object Nights {
    const val LIGHT_SEC = 3_600.0
    const val DARK_SEC = 3_600.0
    const val CYCLE_SEC = LIGHT_SEC + DARK_SEC

    fun isDark(
        body: BodyState,
        state: GameState
    ): Boolean = Catalog.bodyDef(body.id).hasNights && phaseSec(body, state) >= LIGHT_SEC

    /** Seconds since the last sunrise. */
    fun phaseSec(
        body: BodyState,
        state: GameState
    ): Double = (state.simTimeSec - body.landedAtSec).mod(CYCLE_SEC)

    /** Until the next sunset or sunrise. */
    fun changesInSec(
        body: BodyState,
        state: GameState
    ): Double {
        val phase = phaseSec(body, state)
        return if (phase < LIGHT_SEC) LIGHT_SEC - phase else CYCLE_SEC - phase
    }

    /** True from the first sunset on. */
    fun hasSeenDark(
        body: BodyState,
        state: GameState
    ): Boolean = body.unlocked && Catalog.bodyDef(body.id).hasNights && state.simTimeSec - body.landedAtSec >= LIGHT_SEC

    /** What a solar panel in this district gets, 1 for full sunlight. */
    fun sunAt(
        body: BodyState,
        state: GameState,
        district: DistrictId?
    ): Double {
        val isSunny = district != null && Districts.def(district).isAlwaysSunny
        return if (isSunny || !isDark(body, state)) Catalog.bodyDef(body.id).solarMultiplier else 0.0
    }

    /** The same game in the middle of the day of one world. */
    fun byDay(
        state: GameState,
        bodyId: BodyId
    ): GameState = at(state, bodyId, LIGHT_SEC / 2)

    /** Null for a world without nights. */
    fun outlook(
        body: BodyState,
        state: GameState
    ): NightOutlook? {
        if (!Catalog.bodyDef(body.id).hasNights) return null
        val empty = body.copy(charge = 0.0)
        val day = ThrottleCalculator.computeBodyBudget(empty, byDay(state, body.id))
        val night = ThrottleCalculator.computeBodyBudget(empty, at(state, body.id, LIGHT_SEC + DARK_SEC / 2))
        val missing = (night.powerDemand - night.powerProduced).coerceAtLeast(0.0)
        val spare = day.sparePower.coerceAtLeast(0.0)
        val saved = minOf(day.batteryCapacity, spare * LIGHT_SEC) / DARK_SEC
        val prepared = shareOf(day.batteryCapacity / DARK_SEC, missing) + shareOf(spare * LIGHT_SEC / DARK_SEC, missing)
        return NightOutlook(
            speed = ThrottleCalculator.computeRatio(night.powerProduced + saved, night.powerDemand).coerceAtMost(1.0),
            groundwork = prepared / 2,
            made = night.powerProduced,
            fromBatteries = minOf(saved, missing),
            needed = night.powerDemand
        )
    }

    internal fun slowsDown(
        body: BodyState,
        state: GameState
    ): Boolean = outlook(body, state)?.let { it.speed < 1.0 } == true

    private fun shareOf(
        part: Double,
        whole: Double
    ): Double = if (whole <= 0.0) 1.0 else (part / whole).coerceAtMost(1.0)

    private fun at(
        state: GameState,
        bodyId: BodyId,
        phaseSec: Double
    ): GameState =
        if (Catalog.bodyDef(bodyId).hasNights) {
            state.copy(simTimeSec = state.body(bodyId).landedAtSec + phaseSec)
        } else {
            state
        }
}
