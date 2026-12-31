package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheatCodesTest {
    private val start = SimulationEngine.createInitialState()

    private fun GameState.enter(code: String): GameState {
        val result = TestStates.send(this, SimInputEvent.EnterCode(code))
        assertNull(code, TestStates.rejection(result))
        assertTrue(code, SimEmittedEvent.CodeWorked in result.emittedEvents)
        // Whatever a code makes has to survive being saved.
        assertEquals(code, result.state, SaveCodec.decode(SaveCodec.encode(result.state)))
        return result.state
    }

    @Test
    fun `a new game lands on the Moon in one go`() {
        val result = TestStates.send(start, SimInputEvent.EnterCode(" moon "))
        assertTrue(SimEmittedEvent.WorldReached(BodyId.MOON) in result.emittedEvents)
        val state = start.enter("MOON")
        assertTrue(state.body(BodyId.MOON).unlocked)
        val earth = state.body(BodyId.EARTH)
        assertEquals(DistrictId.entries.filter { it.bodyId == BodyId.EARTH }.toSet(), earth.openDistricts)
        assertTrue("Earth is built", earth.freePads().isEmpty())
        val budget = ThrottleCalculator.computeBodyBudget(earth, state)
        val speeds = earth.openDistricts.associateWith { budget.throttleFor(it) }
        assertTrue("Earth runs: $speeds", speeds.values.all { it > 0.6 })
        val rates = BodyProductionStep.computeNetRatesPerSec(earth, state)
        assertTrue("$rates", rates.isNotEmpty())
    }

    @Test
    fun `the Moon rocket stands ready and still has to be launched`() {
        val ready = start.enter("LIFTOFF")
        assertFalse(ready.body(BodyId.MOON).unlocked)
        assertTrue(Projects.isReadyToLaunch(ready, ProjectId.MOON_LANDING))
        val landed = TestStates.send(ready, SimInputEvent.LaunchProject(ProjectId.MOON_LANDING)).state
        assertTrue(landed.body(BodyId.MOON).unlocked)
    }

    @Test
    fun `the way to space still lies ahead of the spaceport`() {
        val state = start.enter("SPACEPORT")
        assertFalse(state.journey.isDone(ProjectId.ENGINE_TEST_STAND))
        assertTrue(state.journey.isKnown(ProjectId.ENGINE_TEST_STAND))
    }

    @Test
    fun `fusion can be used right away`() {
        val state = start.enter("FUSION")
        val pad = state.body(BodyId.EARTH).pads.first { it.activeType == ModuleType.SOLAR_ARRAY }
        val converted = TestStates.send(state, SimInputEvent.ConvertToFusion(BodyId.EARTH, pad.index))
        assertNull(TestStates.rejection(converted))
    }

    @Test
    fun `Mars and the robots can be reached in one go`() {
        val mars = start.enter("MARS")
        assertTrue(BodyId.entries.all { mars.body(it).unlocked })
        assertTrue("the Moon is built", mars.body(BodyId.MOON).freePads().isEmpty())
        assertEquals(1, mars.body(BodyId.MARS).builtPads().size)
        val robots = start.enter("ROBOTS")
        for (world in BodyId.entries) assertTrue(Catalog.isAvailable(ModuleType.ROBOT_HUB, world, robots))
        assertTrue(robots.body(BodyId.EARTH).stock(ResourceType.SILICA) > 0.0)
        assertTrue(robots.enter("LEVEL 25").body(BodyId.MOON).builtPads().all { it.level == Catalog.MAX_LEVEL })
    }

    @Test
    fun `levels go up and down as if they had been paid for`() {
        val low = start.enter("LEVEL 3")
        val pad = low.body(BodyId.EARTH).pads.first()
        val bought =
            (2..3).fold(start.withBody(start.body(BodyId.EARTH).copy(stockpiles = plenty))) { state, _ ->
                TestStates.send(state, SimInputEvent.UpgradeModule(BodyId.EARTH, 0)).state
            }
        assertEquals(bought.body(BodyId.EARTH).pads.first(), pad)
        assertEquals(3, low.body(BodyId.EARTH).silo.level)
        assertEquals(pad, low.enter("level20").enter("LEVEL3").body(BodyId.EARTH).pads.first())
        val top = start.enter("MOON").enter("LEVEL25")
        for (id in listOf(BodyId.EARTH, BodyId.MOON)) {
            assertTrue(top.body(id).builtPads().all { it.level == Catalog.MAX_LEVEL })
        }
    }

    @Test
    fun `silos fill up and an hour goes by`() {
        val full = start.enter("FILL").body(BodyId.EARTH)
        assertEquals(CommonSilo.spaceFor(full.silo, ResourceType.ORE), full.stock(ResourceType.ORE), 1e-6)
        assertEquals(start.simTimeSec + 3_600.0, start.enter("HOUR").simTimeSec, 1e-6)
    }

    @Test
    fun `anything else changes nothing`() {
        for (code in listOf("", "BELT", "LEVEL", "LEVEL 0", "LEVEL 26", "10")) {
            val result = TestStates.send(start, SimInputEvent.EnterCode(code))
            assertEquals(code, RejectionReason.UNKNOWN_CODE, TestStates.rejection(result))
            assertEquals(code, SimulationEngine.step(start, 0.0).state, result.state)
        }
    }

    private companion object {
        val plenty = ResourceType.entries.associateWith { 1e6 }
    }
}
