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

    private fun isModern(
        pad: Pad,
        world: BodyId
    ) = Modernization.lookOf(pad, world) == BodyId.MOON

    private fun isModern(body: BodyState) = Modernization.lookOf(body) == BodyId.MOON

    @Test
    fun `from level 11 on every world takes what the newer ones have, one after the other`() {
        val silica = ResourceType.SILICA
        val titanium = ResourceType.TITANIUM
        for (level in 1..Catalog.MAX_LEVEL) {
            val plain = Catalog.moduleCostForLevel(extractor, level)
            for (world in BodyId.entries) {
                val wanted =
                    when {
                        level <= 10 || world == BodyId.BELT -> null
                        world == BodyId.EARTH && level <= 14 -> helium
                        world == BodyId.EARTH && level <= 18 -> silica
                        world == BodyId.MOON && level <= 14 -> silica
                        else -> titanium
                    }
                val cost = Modernization.costForLevel(extractor, level, world)
                assertEquals("$world level $level", setOfNotNull(wanted), cost.keys - plain.keys)
                assertEquals("the rest stays the same", plain, cost - helium - silica - titanium)
                val silo = Modernization.siloCostForLevel(level, world).keys - CommonSilo.costForLevel(level).keys
                assertEquals(setOfNotNull(wanted), silo)
            }
        }
    }

    @Test
    fun `with Silica a building looks like those on Mars, on Earth and on the Moon`() {
        val moon = TestStates.body(BodyId.MOON, 1 to extractor, stock = plenty, level = 10)
        val onMoon = TestStates.send(TestStates.stateWith(moon), SimInputEvent.UpgradeModule(BodyId.MOON, 1)).state
        assertEquals(BodyId.MARS, Modernization.lookOf(onMoon.body(BodyId.MOON).pads[1], BodyId.MOON))
        val before = withExtractor(level = 13)
        val fourteen = TestStates.send(before, raise).state
        assertEquals(BodyId.MOON, Modernization.lookOf(earth(fourteen).pads[1], BodyId.EARTH))
        val fifteen = TestStates.send(fourteen, raise).state
        assertEquals(BodyId.MARS, Modernization.lookOf(earth(fifteen).pads[1], BodyId.EARTH))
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
        assertFalse(isModern(earth(before).pads[1], BodyId.EARTH))
        val old = TestStates.send(before, raise).state
        assertFalse(isModern(earth(old).pads[1], BodyId.EARTH))
        val modern = TestStates.send(old, raise).state
        assertTrue(isModern(earth(modern).pads[1], BodyId.EARTH))
        assertEquals(1e7 - 100.0, earth(modern).stock(helium), 1e-6)
    }

    @Test
    fun `a modern building stays modern when it moves, and gives everything back`() {
        val modern = TestStates.send(withExtractor(level = 10), raise).state
        val moved = TestStates.send(modern, SimInputEvent.MoveModule(BodyId.EARTH, 1, 2)).state
        assertTrue(isModern(earth(moved).pads[2], BodyId.EARTH))
        val gone = TestStates.send(moved, SimInputEvent.DismantleModule(BodyId.EARTH, 2)).state
        assertEquals(1e7, earth(gone).stock(helium), 1e-6)
        assertFalse(isModern(earth(gone).pads[2], BodyId.EARTH))
    }

    @Test
    fun `the silo becomes modern the same way, and a save remembers it`() {
        val state = withExtractor(level = 1)
        val silo = earth(state).silo.copy(level = 10)
        val before = state.withBody(earth(state).copy(silo = silo))
        assertFalse(isModern(earth(before)))
        val after = TestStates.send(before, SiloInputEvent.Upgrade(BodyId.EARTH)).state
        assertEquals(11, earth(after).silo.level)
        assertTrue(isModern(earth(after)))
    }

    @Test
    fun `everything on the Moon is modern`() {
        val moon = TestStates.body(BodyId.MOON, 0 to extractor)
        assertTrue(isModern(moon))
        assertTrue(isModern(moon.pads[0], BodyId.MOON))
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
