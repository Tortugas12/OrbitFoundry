package com.orbitfoundry.app

import com.orbitfoundry.app.ui.SpaceSplit
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.components.PowerReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiloPanelTest {
    private val near = 1e-9

    @Test
    fun unusedSpaceGoesFirst() {
        val shares = mapOf(ResourceType.ORE to 0.4, ResourceType.ALLOYS to 0.3, ResourceType.COMPONENTS to 0.0)
        val moved = SpaceSplit.moved(shares, ResourceType.COMPONENTS, 0.3)
        assertEquals(shares + (ResourceType.COMPONENTS to 0.3), moved)
    }

    @Test
    fun theOthersGiveWayInStepWithWhatTheyHave() {
        val shares = mapOf(ResourceType.ORE to 0.6, ResourceType.ALLOYS to 0.4, ResourceType.COMPONENTS to 0.0)
        val moved = SpaceSplit.moved(shares, ResourceType.COMPONENTS, 0.5)
        assertEquals(0.3, moved.getValue(ResourceType.ORE), near)
        assertEquals(0.2, moved.getValue(ResourceType.ALLOYS), near)
    }

    @Test
    fun aSplitNeverHoldsMoreThanThereIs() {
        var shares = ResourceType.entries.associateWith { 1.0 / ResourceType.entries.size }
        for (step in 0..200) {
            val resource = ResourceType.entries[step % ResourceType.entries.size]
            shares = SpaceSplit.moved(shares, resource, (step * 37 % 101) / 100.0)
            assertTrue("$shares", shares.values.all { it in 0.0..1.0 } && shares.values.sum() <= 1.0 + near)
        }
    }

    @Test
    fun givingSpaceBackLeavesItUnused() {
        val moved = SpaceSplit.moved(mapOf(ResourceType.ORE to 0.5, ResourceType.ALLOYS to 0.5), ResourceType.ORE, 0.0)
        assertEquals(0.5, moved.values.sum(), near)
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
