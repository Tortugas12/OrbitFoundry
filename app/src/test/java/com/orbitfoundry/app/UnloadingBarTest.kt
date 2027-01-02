package com.orbitfoundry.app

import com.orbitfoundry.app.ui.shipsNear
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.sim.SimulationEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class UnloadingBarTest {
    @Test
    fun unloadingShipStartsFullAndDrainsToEmpty() {
        val base = SimulationEngine.createInitialState()
        val fullShuttle =
            ShuttleInFlight(
                id = "s1",
                source = BodyId.MARS,
                target = BodyId.EARTH,
                padIndex = 0,
                resource = ResourceType.SILICA,
                amount = 1_000.0,
                remainingSec = 0.0,
                totalSec = 120.0,
                isUnloading = true,
                initialCargoTotal = 1_000.0
            )
        val fullState = base.copy(shuttles = listOf(fullShuttle))
        val fullView = shipsNear(fullState.body(BodyId.EARTH), fullState).first { it.id == "s1" }
        assertEquals(1.0f, fullView.loadProgress ?: -1f, 0.001f)
        assertEquals("1K / 1K", fullView.progressLabel)

        val quarterLeft = fullShuttle.copy(amount = 250.0)
        val quarterState = base.copy(shuttles = listOf(quarterLeft))
        val quarterView = shipsNear(quarterState.body(BodyId.EARTH), quarterState).first { it.id == "s1" }
        assertEquals(0.25f, quarterView.loadProgress ?: -1f, 0.001f)
        assertEquals("250 / 1K", quarterView.progressLabel)
    }
}
