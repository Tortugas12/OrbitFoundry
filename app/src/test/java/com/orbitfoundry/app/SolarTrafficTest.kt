package com.orbitfoundry.app

import com.orbitfoundry.app.ui.landedShuttles
import com.orbitfoundry.app.ui.shuttleProgress
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.RouteDestination
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.ui.canvas.DysonShellGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class SolarTrafficTest {
    private val shuttle =
        ShuttleInFlight(
            id = "shuttle_1",
            routeId = "route_1",
            sourceBody = BodyId.EARTH,
            destination = RouteDestination.DysonEscrow,
            resource = ResourceType.ALLOYS,
            amount = 40.0,
            totalDurationSec = 100.0,
            remainingSec = 50.0
        )

    @Test
    fun shuttlesGlideBetweenGameStepsAndStopAtTheirTarget() {
        assertEquals(0.5f, shuttleProgress(shuttle, 0f), 1e-4f)
        assertEquals(0.505f, shuttleProgress(shuttle, 0.5f), 1e-4f)
        // The end of one step is exactly the start of the next, so nothing jumps.
        assertEquals(shuttleProgress(shuttle.copy(remainingSec = 49.0), 0f), shuttleProgress(shuttle, 1f), 1e-6f)
        assertEquals(1f, shuttleProgress(shuttle.copy(remainingSec = 0.0), 1f), 0f)
    }

    @Test
    fun onlyLiveLandingsCountAsArrivals() {
        val flying = SimulationEngine.createInitialState().copy(shuttles = listOf(shuttle))
        val landed = flying.copy(shuttles = emptyList(), simTimeSec = 1.0)
        assertEquals(listOf(shuttle), landedShuttles(flying, landed))
        assertTrue(landedShuttles(flying, landed.copy(simTimeSec = 3_600.0)).isEmpty())
        val otherSystem = landed.copy(currentSystem = landed.currentSystem.copy(index = 1))
        assertTrue(landedShuttles(flying, otherSystem).isEmpty())
        assertTrue(landedShuttles(flying, flying.copy(simTimeSec = 1.0)).isEmpty())
    }

    @Test
    fun shellHasOnePlatePerSegmentAndClosesFromTheEquatorToThePoles() {
        for (total in listOf(0, 1, 37, 100, 250)) {
            assertEquals(total, DysonShellGeometry.panels(total).size)
        }
        val plates = DysonShellGeometry.panels(100)
        assertTrue(plates.all { plate -> plate.corners.all { hypot(it.x, it.y) <= 1.0001f } })

        fun height(index: Int) = kotlin.math.abs(plates[index].corners.map { it.y }.average())
        assertTrue(height(0) < 0.2)
        assertTrue(height(99) > 0.9)
    }
}
