package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Holds the plan's pacing: about a day per step, and one to two weeks of two hours a day to the first jump. */
class PacingTest {
    private fun play(sessionsPerDay: Int): Map<String, Double> {
        val player = CasualPlayer(seed = 42L, sessionsPerDay = sessionsPerDay)
        player.playUntilJumpReady(maxDays = 30)
        return player.firstReachedDay
    }

    @Test
    fun twoHoursADayReachTheFirstJumpInOneToTwoWeeks() {
        for (sessions in listOf(1, 2, 4)) {
            val jumpDay = play(sessions).getValue("DYSON_100")
            assertTrue("$sessions sessions a day took $jumpDay days", jumpDay in 7.0..14.5)
        }
    }

    @Test
    fun claimingEveryBoostShuttleStillLeavesDaysOfPlay() {
        for (sessions in listOf(1, 2, 4)) {
            val player = CasualPlayer(seed = 42L, sessionsPerDay = sessions, claimsBoosts = true)
            player.playUntilJumpReady(maxDays = 30)
            val jumpDay = player.firstReachedDay.getValue("DYSON_100")
            assertTrue("$sessions sessions a day took $jumpDay days", jumpDay in 5.0..14.5)
        }
    }

    @Test
    fun aClaimedBoostShuttleReturnsAfterTwentyMinutes() {
        val waiting = SimulationEngine.createInitialState()
        val ready = waiting.copy(overdrive = OverdriveState(boostShuttleReady = true))
        var state = SimulationEngine.step(ready, 0.0, listOf(SimInputEvent.ClaimBoostShuttle)).state
        repeat(19) { state = SimulationEngine.step(state, 60.0).state }
        assertEquals(false, state.overdrive.boostShuttleReady)
        assertEquals(true, SimulationEngine.step(state, 60.0).state.overdrive.boostShuttleReady)
    }

    @Test
    fun theMoonOpensInTheFirstHourAndNoStepTakesLongerThanThreeDays() {
        for (sessions in listOf(1, 2)) {
            val days = play(sessions)
            assertTrue("the Moon opened on day ${days["MOON"]}", days.getValue("MOON") <= 1.0 / 24.0)
            val gaps = days.entries.zipWithNext { a, b -> "${a.key} to ${b.key}" to b.value - a.value }
            assertEquals("every step is reached", BodyId.entries.size + 4, gaps.size)
            for ((step, gap) in gaps) {
                assertTrue("$step took $gap days with $sessions sessions a day", gap <= 3.0)
            }
        }
    }
}
