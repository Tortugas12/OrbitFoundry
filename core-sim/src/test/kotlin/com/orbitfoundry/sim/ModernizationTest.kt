package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** From level 11 on, buildings on Earth are rebuilt with Helium-3 from the Moon. */
class ModernizationTest {
    private val helium = ResourceType.HELIUM3
    private val extractor = ModuleType.ORE_EXTRACTOR
    private val plenty = ResourceType.entries.associateWith { 1e7 }
    private val raise = SimInputEvent.UpgradeModule(BodyId.EARTH, 1)

    private fun withExtractor(
        level: Int,
        stock: Map<ResourceType, Double> = plenty
    ): GameState {
        val body = TestStates.body(BodyId.EARTH, 1 to extractor, stock = stock)
        return TestStates.stateWith(
            body.copy(pads = body.pads.map { if (it.index == 1) it.copy(level = level) else it })
        )
    }

    private fun earth(state: GameState) = state.body(BodyId.EARTH)

    @Test
    fun `Helium-3 is asked for on Earth from level 11 on, and never on the Moon`() {
        for (level in 1..Catalog.MAX_LEVEL) {
            val onEarth = Modernization.costForLevel(extractor, level, BodyId.EARTH)
            val plain = Catalog.moduleCostForLevel(extractor, level)
            assertEquals("level $level", level > 10, helium in onEarth)
            assertEquals(level > 10, helium in Modernization.siloCostForLevel(level, BodyId.EARTH))
            assertEquals("the rest stays the same", plain, onEarth - helium)
            assertEquals(plain, Modernization.costForLevel(extractor, level, BodyId.MOON))
        }
    }

    @Test
    fun `without Helium-3 a building stops at level 10`() {
        val state = withExtractor(level = 10, stock = plenty - helium)
        val (after, events) = TestStates.send(state, raise)
        assertEquals(10, earth(after).pads[1].level)
        assertTrue(events.contains(SimEmittedEvent.ActionRejected(RejectionReason.INSUFFICIENT_RESOURCES)))
    }

    @Test
    fun `the first upgrade with Helium-3 makes a building modern`() {
        val before = withExtractor(level = 9)
        assertFalse(Modernization.isModern(earth(before).pads[1], BodyId.EARTH))
        val old = TestStates.send(before, raise).state
        assertFalse(Modernization.isModern(earth(old).pads[1], BodyId.EARTH))
        val modern = TestStates.send(old, raise).state
        assertTrue(Modernization.isModern(earth(modern).pads[1], BodyId.EARTH))
        assertEquals(1e7 - 100.0, earth(modern).stock(helium), 1e-6)
    }

    @Test
    fun `a modern building stays modern when it moves, and gives everything back`() {
        val modern = TestStates.send(withExtractor(level = 10), raise).state
        val moved = TestStates.send(modern, SimInputEvent.MoveModule(BodyId.EARTH, 1, 2)).state
        assertTrue(Modernization.isModern(earth(moved).pads[2], BodyId.EARTH))
        val gone = TestStates.send(moved, SimInputEvent.DismantleModule(BodyId.EARTH, 2)).state
        assertEquals(1e7, earth(gone).stock(helium), 1e-6)
        assertFalse(Modernization.isModern(earth(gone).pads[2], BodyId.EARTH))
    }

    @Test
    fun `the silo becomes modern the same way, and a save remembers it`() {
        val state = withExtractor(level = 1)
        val silo = earth(state).silo.copy(level = 10)
        val before = state.withBody(earth(state).copy(silo = silo))
        assertFalse(Modernization.isModern(earth(before)))
        val after = TestStates.send(before, SiloInputEvent.Upgrade(BodyId.EARTH)).state
        assertEquals(11, earth(after).silo.level)
        assertTrue(Modernization.isModern(earth(after)))
    }

    @Test
    fun `everything on the Moon is modern`() {
        val moon = TestStates.body(BodyId.MOON, 0 to extractor)
        assertTrue(Modernization.isModern(moon))
        assertTrue(Modernization.isModern(moon.pads[0], BodyId.MOON))
    }

    @Test
    fun `before the landing nobody is sent after Helium-3`() {
        val state = withExtractor(level = 10, stock = plenty - helium)
        assertFalse(Modernization.isWithinReach(state, raise))
        assertTrue(Modernization.isWithinReach(withExtractor(level = 5), raise))
        val advice = BottleneckAdvisor.advise(earth(state), state)?.action ?: return assertNull(null)
        assertFalse(helium in ActionProcessor.costOf(state, advice))
    }
}
