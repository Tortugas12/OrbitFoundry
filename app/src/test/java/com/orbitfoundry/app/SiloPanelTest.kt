package com.orbitfoundry.app

import com.orbitfoundry.app.ui.SpaceDraft
import com.orbitfoundry.app.ui.SpaceSplit
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.components.PowerReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiloPanelTest {
    private val near = 1e-9

    private val ore = ResourceType.ORE
    private val alloys = ResourceType.ALLOYS
    private val components = ResourceType.COMPONENTS

    private fun assertSplit(
        actual: Map<ResourceType, Double>,
        vararg expected: Pair<ResourceType, Double>
    ) {
        for ((resource, share) in expected) assertEquals("$resource in $actual", share, actual.getValue(resource), near)
        assertEquals(1.0, actual.values.sum(), near)
    }

    @Test
    fun theOthersGiveUpTheirEmptySpaceFirst() {
        val shares = mapOf(ore to 0.6, alloys to 0.4, components to 0.0)
        val filled = mapOf(ore to 0.1, alloys to 0.4)
        assertSplit(SpaceSplit.moved(shares, filled, components, 0.5), ore to 0.1, alloys to 0.4, components to 0.5)
        val both = SpaceSplit.moved(shares, mapOf(ore to 0.4, alloys to 0.1), components, 0.25)
        assertSplit(both, ore to 0.5, alloys to 0.25)
        val more = SpaceSplit.moved(shares, filled, components, 0.75)
        assertSplit(more, ore to 0.05, alloys to 0.2, components to 0.75)
    }

    @Test
    fun theOthersGrowWhenOneShrinks() {
        val shares = mapOf(ore to 0.5, alloys to 0.3, components to 0.2)
        assertSplit(SpaceSplit.moved(shares, emptyMap(), ore, 0.0), ore to 0.0, alloys to 0.6, components to 0.4)
        val alone = mapOf(ore to 1.0, alloys to 0.0, components to 0.0)
        assertSplit(SpaceSplit.moved(alone, emptyMap(), ore, 0.4), alloys to 0.3, components to 0.3)
    }

    @Test
    fun lockedSpaceStays() {
        val shares = mapOf(ore to 0.5, alloys to 0.3, components to 0.2)
        val moved = SpaceSplit.moved(shares, emptyMap(), components, 1.0, setOf(ore))
        assertSplit(moved, ore to 0.5, alloys to 0.0, components to 0.5)
        assertEquals(shares, SpaceSplit.moved(shares, emptyMap(), ore, 0.9, setOf(ore)))
        assertEquals(shares, SpaceSplit.moved(shares, emptyMap(), ore, 0.9, setOf(alloys, components)))
        assertSplit(SpaceSplit.evened(shares, setOf(ore)), ore to 0.5, alloys to 0.25, components to 0.25)
    }

    @Test
    fun aSplitAlwaysUsesAllTheSpaceThereIs() {
        var shares = ResourceType.entries.associateWith { 1.0 / ResourceType.entries.size }
        for (step in 0..200) {
            val resource = ResourceType.entries[step % ResourceType.entries.size]
            val filled = ResourceType.entries.associateWith { (step * 13 + it.ordinal * 29) % 50 / 100.0 }
            shares = SpaceSplit.moved(shares, filled, resource, (step * 37 % 101) / 100.0)
            assertTrue("$shares", shares.values.all { it in 0.0..1.0 })
            assertEquals(1.0, shares.values.sum(), near)
        }
    }

    @Test
    fun aDraftIsOnlyADraft() {
        val saved = mapOf(ore to 0.5, alloys to 0.5, components to 0.0)
        val filled = mapOf(ore to 0.4, alloys to 0.1)
        val draft = SpaceDraft(saved)
        // One drag there and back leaves everything as it was.
        for (share in listOf(0.3, 0.9, 1.0, 0.2, 0.0)) draft.move(components, share, filled)
        assertFalse(draft.isChanged)
        draft.move(components, 0.6, filled)
        draft.letGo()
        assertTrue(draft.isChanged)
        draft.restore()
        assertEquals(saved, draft.shares)
    }

    @Test
    fun thePowerScaleGrowsInSteps() {
        val ends = listOf(0.0, 100.0, 101.0, 260.0, 501.0, 3_000.0).map { PowerReading.scaleFor(it) }
        assertEquals(listOf(100.0, 100.0, 250.0, 500.0, 1_000.0, 5_000.0), ends)
        assertEquals("never hangs", 100.0, PowerReading.scaleFor(Double.POSITIVE_INFINITY), near)
    }

    @Test
    fun thePowerBarShowsWhereAnActionLeads() {
        val now = PowerReading.of(made = 80.0, needed = 40.0)
        assertEquals(0.8f, now.made, 0.001f)
        assertEquals(0.4f, now.needed, 0.001f)
        assertNull("nothing on offer", now.nextMade ?: now.nextNeeded)
        val next = PowerReading.of(made = 80.0, needed = 40.0, nextMade = 80.0, nextNeeded = 200.0)
        assertNull(next.nextMade)
        assertEquals("both fit on one scale", 0.8f, next.nextNeeded ?: 0f, 0.001f)
        assertEquals(0.32f, next.made, 0.001f)
    }
}
