package com.orbitfoundry.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.app.ui.newestWorld
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.ui.canvas.SkyCamera
import com.orbitfoundry.ui.canvas.SkyFlight
import com.orbitfoundry.ui.canvas.SkyMap
import com.orbitfoundry.ui.canvas.SkyView
import com.orbitfoundry.ui.scene.SceneGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Solar System map: where worlds are, how ships get there, and what is on screen. */
class SkyMapTest {
    private val windows = listOf(Size(838f, 656f), Size(411f, 371f), Size(1_400f, 700f))
    private val times = listOf(0.0, 777.0, 5_000.0, 123_456.0, 9_876_543.0)
    private val ways = BodyId.entries.flatMap { a -> (BodyId.entries - a).map { a to it } }

    private fun assertClose(
        what: String,
        expected: Offset,
        actual: Offset,
        within: Float = 0.02f
    ) = assertTrue("$what: $expected, $actual", (expected - actual).getDistance() <= within)

    @Test
    fun everyShipMeetsItsGoalWhereThatWillBe() {
        for ((from, to) in ways) {
            for (launch in times) {
                val arrival = launch + Shipping.FLIGHT_SEC
                val flight = SkyFlight(from, to, launch, arrival)
                assertClose("$from starts", SkyMap.place(from, launch), flight.at(flight.flown(launch), launch))
                assertClose("$to is met", SkyMap.place(to, arrival), flight.at(flight.flown(arrival), arrival))
            }
        }
    }

    @Test
    fun shipsFlyInCurvesAndNeverIntoTheSun() {
        for ((from, to) in ways) {
            for (launch in times) {
                val flight = SkyFlight(from, to, launch, launch + Shipping.FLIGHT_SEC)
                val way = (0..100).map { flight.at(it / 100f, launch) }
                assertTrue("$from to $to", way.all { it.getDistance() > 0.45f && it.getDistance() < SkyMap.edge })
                val middle = (way.first() + way.last()) / 2f
                assertTrue("$from to $to is bent", (way[50] - middle).getDistance() > 0.01f)
                assertTrue("no jumps", way.zipWithNext().all { (a, b) -> (a - b).getDistance() < 0.2f })
            }
        }
    }

    @Test
    fun worldsMoveWhileAShipIsOnItsWay() {
        for (world in BodyId.entries) {
            val moved = SkyMap.place(world, 1_000.0) - SkyMap.place(world, 1_000.0 + Shipping.FLIGHT_SEC)
            assertTrue("$world", moved.getDistance() > 0.1f)
        }
    }

    @Test
    fun everyWorldIsInTheWindowOnceTheMapShowsEverything() {
        for (window in windows) {
            for (sec in times) {
                val view = SkyView(SkyCamera.whole(window), sec)
                for (world in BodyId.entries) {
                    val spot = view.center(world)
                    assertTrue("$world in $window", spot.x in 0f..window.width && spot.y in 0f..window.height)
                }
            }
        }
    }

    @Test
    fun theMapOpensNearTheCrew() {
        for (window in windows) {
            for (world in BodyId.entries) {
                val spot = SkyView(SkyCamera.startingAt(world, window, 500.0), 500.0).center(world)
                assertTrue("$world in $window", spot.x in 0f..window.width && spot.y in 0f..window.height)
            }
        }
    }

    @Test
    fun zoomingKeepsWhatIsUnderTheFingersAndSpreadsWorlds() {
        val window = windows.first()
        val start = SkyCamera.whole(window)
        val earth = start.toScreen(SkyMap.place(BodyId.EARTH, 0.0), 0.0)
        val closer = start.zoom(4f, earth, 0.0)
        assertClose("Earth stays", earth, closer.toScreen(SkyMap.place(BodyId.EARTH, 0.0), 0.0), within = 1f)
        val before = SkyView(start, 0.0)
        val after = SkyView(closer, 0.0)
        val apart = { view: SkyView -> (view.center(BodyId.EARTH) - view.center(BodyId.MOON)).getDistance() }
        val grown = after.radius(BodyId.EARTH) / before.radius(BodyId.EARTH)
        assertTrue(apart(after) > 1.5f * grown * apart(before))
        assertEquals("zooming out again ends where it began", start.unit, closer.zoom(0.001f, earth, 0.0).unit, 0.01f)
        assertTrue(closer.zoom(0.001f, earth, 0.0).isWhole)
    }

    @Test
    fun closeUpTheViewKeepsUpWithItsWorld() {
        val window = windows.first()
        val center = Offset(window.width / 2f, window.height / 2f)
        val start = SkyCamera.whole(window)
        val mars = start.toScreen(SkyMap.place(BodyId.MARS, 0.0), 0.0)
        val close = start.zoom(6f, mars, 0.0).pan(center - mars, 0.0)
        assertEquals(BodyId.MARS, close.anchor)
        val later = close.toScreen(SkyMap.place(BodyId.MARS, 600.0), 600.0)
        assertClose("Mars", close.toScreen(SkyMap.place(BodyId.MARS, 0.0), 0.0), later, within = 1f)
    }

    @Test
    fun theFarthestWorldDecidesWhichShipTheCrewFlies() {
        val start = SimulationEngine.createInitialState()
        assertEquals(BodyId.EARTH, newestWorld(start))
        val inTheBelt = SimulationEngine.step(start, 0.0, listOf(SimInputEvent.EnterCode("BELT"))).state
        assertEquals(BodyId.BELT, newestWorld(inTheBelt))
    }

    @Test
    fun cargoNeverLandsOnTheCrewsShip() {
        for (world in BodyId.entries) {
            for (size in listOf(Size(1_280f, 656f), Size(411f, 700f), Size(1_600f, 900f))) {
                val layout = SceneGeometry.layout(world, size)
                // The flag stands right of the lander, and on a phone a project behind the flag.
                val camp = layout.site.copy(right = layout.site.right + layout.site.width * 1.2f)
                assertFalse("$world in $size", camp.overlaps(layout.cargoSite))
            }
        }
    }
}
