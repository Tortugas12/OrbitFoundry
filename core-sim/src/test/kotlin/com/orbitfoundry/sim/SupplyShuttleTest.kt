package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupplyShuttleTest {
    private fun flying(
        kind: SupplyKind,
        state: GameState = TestStates.populated()
    ) = state.copy(supply = SupplyState(SupplyFlight(1L, kind, kind.flightSec), 0.0, 1L))

    private fun stock(state: GameState) = state.body(BodyId.EARTH).stockpiles

    @Test
    fun `a catch gives exactly what it shows and the next shuttle is not far off`() {
        for (kind in SupplyKind.entries) {
            val before = flying(kind)
            val result = TestStates.send(before, SimInputEvent.CatchSupplyShuttle)
            val caught = result.emittedEvents.filterIsInstance<SimEmittedEvent.SupplyCaught>().single()
            assertTrue("$kind", caught.rewards.isNotEmpty())
            for (resource in ResourceType.entries) {
                val gained = (stock(result.state)[resource] ?: 0.0) - (stock(before)[resource] ?: 0.0)
                assertEquals("$kind $resource", caught.rewards[resource] ?: 0.0, gained, 1e-6)
            }
            assertNull(result.state.supply.flight)
            assertTrue(result.state.supply.nextSpawnSec in 240.0..420.0)
            val again = TestStates.send(result.state, SimInputEvent.CatchSupplyShuttle)
            assertEquals(RejectionReason.SHUTTLE_GONE, TestStates.rejection(again))
        }
    }

    @Test
    fun `better loads fly faster and pass less often`() {
        val state = TestStates.populated()
        val worth = SupplyKind.entries.map { SupplyShuttles.rewardFor(state, it).delivered.values.sum() }
        assertEquals(worth.sorted(), worth)
        assertTrue(worth.distinct().size == worth.size)
        assertEquals(listOf(3, 2, 1), SupplyKind.entries.map { it.passes })
        val pace = SupplyKind.entries.map { it.flightSec / it.passes }
        assertEquals(pace.sortedDescending(), pace)
        val new = SimulationEngine.createInitialState()
        for (kind in SupplyKind.entries) assertTrue(SupplyShuttles.rewardFor(new, kind).delivered.isNotEmpty())
    }

    @Test
    fun `a missed shuttle costs nothing`() {
        val before = flying(SupplyKind.GOLDEN)
        var missed = before
        var without = before.copy(supply = SupplyState())
        repeat(15) {
            missed = SimulationEngine.step(missed, 1.0).state
            without = SimulationEngine.step(without, 1.0).state
        }
        assertNull(missed.supply.flight)
        assertEquals(stock(without), stock(missed))
    }

    @Test
    fun `a shuttle waits while the player is away`() {
        val flying = flying(SupplyKind.COMMON)
        assertEquals(flying.supply, OfflineCatchUpEngine.simulateOffline(flying, 43_200L).state.supply)
        val waiting = TestStates.populated()
        assertEquals(waiting.supply, OfflineCatchUpEngine.simulateOffline(waiting, 43_200L).state.supply)
    }

    @Test
    fun `a full store takes only what fits`() {
        val state = TestStates.populated()
        val earth = state.body(BodyId.EARTH)
        val cap = CommonSilo.spaceFor(earth.silo, ResourceType.ORE)
        val full = state.withBody(earth.copy(stockpiles = ResourceType.entries.associateWith { cap }))
        val result = TestStates.send(flying(SupplyKind.GOLDEN, full), SimInputEvent.CatchSupplyShuttle)
        assertTrue(result.emittedEvents.filterIsInstance<SimEmittedEvent.SupplyCaught>().single().wasCapped)
        assertTrue(stock(result.state).values.all { it <= cap })
    }

    @Test
    fun `all three kinds turn up in an evening`() {
        var state = TestStates.populated()
        val seen = mutableMapOf<SupplyKind, Int>()
        repeat(200) {
            while (state.supply.flight == null) state = SimulationEngine.step(state, 60.0).state
            seen.merge(checkNotNull(state.supply.flight).kind, 1, Int::plus)
            state = TestStates.send(state, SimInputEvent.CatchSupplyShuttle).state
        }
        assertEquals(SupplyKind.entries.toSet(), seen.keys)
        assertTrue("$seen", seen.getValue(SupplyKind.COMMON) > seen.getValue(SupplyKind.LOADED))
        assertTrue("$seen", seen.getValue(SupplyKind.LOADED) > seen.getValue(SupplyKind.GOLDEN))
    }
}
