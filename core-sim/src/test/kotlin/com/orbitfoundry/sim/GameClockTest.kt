package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameClockTest {
    private val exact = 1e-6

    @Test
    fun `a new game begins on the morning of the first day`() {
        val start = GameClock.of(SimulationEngine.createInitialState().simTimeSec)
        assertEquals(1L, start.day)
        assertEquals(8.0, start.hour, exact)
    }

    @Test
    fun `an hour of play is one day`() {
        val later = GameClock.of(3_600.0 * 11)
        assertEquals(12L, later.day)
        assertEquals(8.0, later.hour, exact)
    }

    @Test
    fun `the day changes at midnight`() {
        val midnight = 3_600.0 * 16 / 24
        assertEquals(1L, GameClock.of(midnight - 1.0).day)
        assertTrue(GameClock.of(midnight - 1.0).hour > 23.9)
        assertEquals(2L, GameClock.of(midnight + 1.0).day)
        assertTrue(GameClock.of(midnight + 1.0).hour < 0.1)
    }

    @Test
    fun `the clock goes on while the player is away, for up to twelve hours`() {
        val state = SimulationEngine.createInitialState()
        val threeHours = OfflineCatchUpEngine.simulateOffline(state, 3L * 3_600L).state
        val aWeek = OfflineCatchUpEngine.simulateOffline(state, 7L * 86_400L).state
        assertEquals(4L, GameClock.of(threeHours.simTimeSec).day)
        assertEquals(13L, GameClock.of(aWeek.simTimeSec).day)
    }

    @Test
    fun `the time of day changes nothing in the factory`() {
        val state = TestStates.populated()
        val earth = state.body(BodyId.EARTH)
        val night = state.copy(simTimeSec = state.simTimeSec + GameClock.DAY_SEC / 2.0)
        assertEquals(
            BodyProductionStep.computeNetRatesPerSec(earth, state),
            BodyProductionStep.computeNetRatesPerSec(earth, night)
        )
    }
}
