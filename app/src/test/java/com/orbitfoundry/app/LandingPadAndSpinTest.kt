package com.orbitfoundry.app

import androidx.compose.ui.geometry.Size
import com.orbitfoundry.app.ui.shipsOnMap
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameClock
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.canvas.rotationDays
import com.orbitfoundry.ui.canvas.spinPhase
import com.orbitfoundry.ui.scene.SceneGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LandingPadAndSpinTest {
    @Test
    fun landingPadSitsDirectlyAboveSiloOnPhoneAndDesktop() {
        val windows = listOf(Size(390f, 844f), Size(1280f, 800f))
        for (window in windows) {
            for (body in BodyId.entries) {
                val layout = SceneGeometry.layout(body, window)
                assertTrue(
                    "Expected Landing Pad above Silo for $body on $window",
                    layout.landingPad.center.y < layout.silo.top
                )
                assertEquals(
                    "Expected Landing Pad centered horizontally over Silo for $body on $window",
                    layout.silo.center.x,
                    layout.landingPad.center.x,
                    0.5f
                )
            }
        }
    }

    @Test
    fun shipsOnMapHidesUnloadingAndMarksOrbitalQueueWaiting() {
        val now = 500.0
        val unloading =
            ShuttleInFlight(
                id = "unloading",
                source = BodyId.MARS,
                target = BodyId.EARTH,
                padIndex = 0,
                resource = ResourceType.SILICA,
                amount = 500.0,
                remainingSec = 0.0,
                totalSec = 120.0,
                isUnloading = true
            )
        val waiting =
            ShuttleInFlight(
                id = "waiting",
                source = BodyId.MARS,
                target = BodyId.EARTH,
                padIndex = 1,
                resource = ResourceType.SILICA,
                amount = 500.0,
                remainingSec = 0.0,
                totalSec = 120.0,
                isUnloading = false
            )
        val flying =
            ShuttleInFlight(
                id = "flying",
                source = BodyId.MOON,
                target = BodyId.EARTH,
                padIndex = 0,
                resource = ResourceType.HELIUM3,
                amount = 200.0,
                remainingSec = 60.0,
                totalSec = 120.0,
                departedAtSec = now - 60.0
            )

        val mapped = shipsOnMap(listOf(unloading, waiting, flying), now)
        assertEquals(listOf("waiting", "flying"), mapped.map { it.id })

        val waitingShip = mapped.first { it.id == "waiting" }
        assertTrue(waitingShip.isWaiting)
        assertTrue(waitingShip.flight.flown(now) >= 1f)

        val flyingShip = mapped.first { it.id == "flying" }
        assertFalse(flyingShip.isWaiting)
        assertEquals(0.5f, flyingShip.flight.flown(now), 0.01f)
    }

    @Test
    fun planetSpinPhaseMatchesGameDayAndRealLifeRatios() {
        val halfDay = GameClock.DAY_SEC / 2.0
        assertEquals(0.5f, spinPhase(halfDay, rotationDays(BodyId.EARTH)), 0.001f)
        assertEquals(0.0f, spinPhase(GameClock.DAY_SEC, rotationDays(BodyId.EARTH)), 0.001f)
        assertTrue(rotationDays(BodyId.BELT) < rotationDays(BodyId.EARTH))
        assertTrue(rotationDays(BodyId.MOON) > rotationDays(BodyId.EUROPA))
    }
}
