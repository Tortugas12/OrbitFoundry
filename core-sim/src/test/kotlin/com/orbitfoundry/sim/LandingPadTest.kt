package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LandingPadTest {
    private val delta = 1e-3

    private fun baseState(
        moonStock: Map<ResourceType, Double> = emptyMap(),
        shuttles: List<ShuttleInFlight> = emptyList()
    ): GameState =
        TestStates.populated().let { state ->
            state
                .withBody(TestStates.body(BodyId.EARTH, 0 to ModuleType.SOLAR_ARRAY))
                .withBody(TestStates.body(BodyId.MOON, 0 to ModuleType.SOLAR_ARRAY, stock = moonStock))
                .copy(shuttles = shuttles)
        }

    @Test
    fun `ship unloads over time via Landing Pad conveyor and preserves source identity on return`() {
        val ship =
            ShuttleInFlight(
                id = "shuttle_1",
                source = BodyId.MARS,
                target = BodyId.MOON,
                cargo = mapOf(ResourceType.SILICA to 600.0),
                totalSec = 180.0,
                remainingSec = 0.0,
                padIndex = 1,
                initialCargoTotal = 600.0
            )
        val start = baseState(shuttles = listOf(ship))

        // After 30s (half of 60s unload time), ~300 Silica is unloaded and conveyor rates are active.
        val half = SimulationEngine.step(start, 30.0).state
        val docked = checkNotNull(LandingPads.dockedShuttle(half, BodyId.MOON))
        assertTrue(docked.isUnloading)
        assertEquals(300.0, half.body(BodyId.MOON).stock(ResourceType.SILICA), 1.0)
        assertEquals(300.0, docked.totalCargo, 1.0)
        val rates = LandingPads.unloadRates(half.body(BodyId.MOON), half)
        assertTrue((rates[ResourceType.SILICA] ?: 0.0) > 0.0)

        // After another 35s, unloading finishes and the Mars ship flips to returning with its Mars source intact.
        val returning = SimulationEngine.step(half, 35.0).state
        val back = returning.shuttles.single()
        assertTrue(back.isReturning)
        assertFalse(back.isUnloading)
        assertEquals(BodyId.MARS, back.source)
        assertEquals(ResourceType.SILICA, back.primaryResource)
        assertEquals(600.0, returning.body(BodyId.MOON).stock(ResourceType.SILICA), delta)
    }

    @Test
    fun `second arriving ship waits in orbit until the single Landing Pad berth clears`() {
        val first =
            ShuttleInFlight(
                id = "shuttle_1",
                source = BodyId.EARTH,
                target = BodyId.MOON,
                cargo = mapOf(ResourceType.ALLOYS to 300.0),
                totalSec = 90.0,
                remainingSec = 0.0,
                padIndex = 14,
                initialCargoTotal = 300.0
            )
        val second =
            ShuttleInFlight(
                id = "shuttle_2",
                source = BodyId.MARS,
                target = BodyId.MOON,
                cargo = mapOf(ResourceType.SILICA to 300.0),
                totalSec = 180.0,
                remainingSec = 0.0,
                padIndex = 14,
                initialCargoTotal = 300.0
            )
        val start = baseState(shuttles = listOf(first, second))

        // First ship occupies the Landing Pad; second waits in orbit.
        val mid = SimulationEngine.step(start, 20.0).state
        assertEquals("shuttle_1", LandingPads.dockedShuttle(mid, BodyId.MOON)?.id)
        assertEquals(listOf("shuttle_2"), LandingPads.waitingShuttles(mid, BodyId.MOON).map { it.id })
        assertTrue(MissionPlanner.padShipStatus(mid, BodyId.MARS, 14) is PadShipStatus.WaitingToLand)

        // Once the first finishes unloading (~45s later), the second docks on the Landing Pad.
        val next = SimulationEngine.step(SimulationEngine.step(mid, 45.0).state, 5.0).state
        assertEquals("shuttle_2", LandingPads.dockedShuttle(next, BodyId.MOON)?.id)
        assertTrue(LandingPads.waitingShuttles(next, BodyId.MOON).isEmpty())
    }

    @Test
    fun `mixed cargo unloads what fits and reports full-silo blocked resources`() {
        val start = baseState()
        val alloySpace = CommonSilo.spaceFor(start.body(BodyId.MOON).silo, ResourceType.ALLOYS)
        val ship =
            ShuttleInFlight(
                id = "shuttle_3",
                source = BodyId.EARTH,
                target = BodyId.MOON,
                cargo = mapOf(ResourceType.ALLOYS to 200.0, ResourceType.COMPONENTS to 200.0),
                totalSec = 90.0,
                remainingSec = 0.0,
                padIndex = 14,
                initialCargoTotal = 400.0
            )
        val fullAlloys =
            start
                .withBody(start.body(BodyId.MOON).copy(stockpiles = mapOf(ResourceType.ALLOYS to alloySpace)))
                .copy(shuttles = listOf(ship))

        val after = SimulationEngine.step(fullAlloys, 80.0).state
        val docked = LandingPads.dockedShuttle(after, BodyId.MOON)
        assertNotNull(docked)
        assertEquals(200.0, after.body(BodyId.MOON).stock(ResourceType.COMPONENTS), 1.0)
        assertEquals(200.0, docked!!.effectiveCargo[ResourceType.ALLOYS] ?: 0.0, 1.0)
        assertEquals(listOf(ResourceType.ALLOYS), LandingPads.blockedResources(after.body(BodyId.MOON), docked))
        val status = MissionPlanner.padShipStatus(after, BodyId.EARTH, 14) as PadShipStatus.Unloading
        assertEquals(listOf(ResourceType.ALLOYS), status.blockedResources)
    }
}
