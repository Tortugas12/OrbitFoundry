package com.orbitfoundry.app

import com.orbitfoundry.app.ui.projectSite
import com.orbitfoundry.app.ui.researchOrder
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.ui.scene.SphereFilm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SphereTest {
    private fun enter(code: String): GameState {
        val start = SimulationEngine.createInitialState()
        return SimulationEngine.step(start, 0.0, listOf(SimInputEvent.EnterCode(code))).state
    }

    private fun moments(film: SphereFilm) = (0..(film.seconds * 20).toInt()).map { film.at(it / 20f) }

    @Test
    fun everyFilmBeginsInTheDarkAndThePartArrivesBeforeAnythingElseHappens() {
        for (film in listOf(SphereFilm(isLast = false), SphereFilm(isLast = true))) {
            assertEquals(1f, film.at(0f).darkness, 0f)
            for (moment in moments(film).filter { it.way < 1f }) {
                assertEquals(0f, moment.wave + moment.gathered + moment.closed + moment.blaze, 0f)
            }
            assertEquals(1f, film.at(film.seconds).way, 0f)
        }
    }

    @Test
    fun onlyTheLastPartClosesTheSphereAndChangesTheSky() {
        val short = SphereFilm(isLast = false)
        assertTrue(moments(short).all { it.closed == 0f && it.white == 0f && it.strange == 0f })
        assertEquals("it ends in the dark", 1f, short.at(short.seconds).darkness, 0f)
        val end = SphereFilm(isLast = true).let { it.at(it.seconds) }
        assertEquals(1f, end.closed, 0f)
        assertEquals(1f, end.strange, 0f)
        assertEquals("the card needs something behind it", 0f, end.darkness + end.white, 0f)
    }

    @Test
    fun theSkyOnlyChangesBehindTheLight() {
        val steps = moments(SphereFilm(isLast = true))
        for ((before, after) in steps.zipWithNext()) {
            if (before.strange != after.strange) assertEquals(1f, after.white, 0f)
        }
    }

    @Test
    fun researchBeginsWithWhatCanBeWorkedOn() {
        val order = researchOrder(enter("DYSON").journey)
        assertEquals(ProjectId.entries.toSet(), order.toSet())
        val journey = enter("DYSON").journey
        val open = order.takeWhile { journey.isKnown(it) && !journey.isDone(it) }
        assertTrue("$open", ProjectId.DYSON_RING in open)
        assertTrue("done ones come last", order.dropWhile { !journey.isDone(it) }.all { journey.isDone(it) })
    }

    @Test
    fun everyWorldShowsThePartItIsBuilding() {
        val begun = enter("DYSON")
        assertEquals(ProjectId.DYSON_RING, projectSite(begun, BodyId.BELT)?.project)
        assertNull("nothing to build there yet", projectSite(begun, BodyId.MARS))
        val last = enter("SPHERE")
        val site = projectSite(last)
        assertEquals(ProjectId.DYSON_CORE, site?.project)
        assertEquals(true, site?.isInOrbit)
        assertEquals(Projects.def(ProjectId.DYSON_CORE).deliveries.size, site?.delivered)
        assertEquals(DysonSphere.parts.toSet() - ProjectId.DYSON_CORE, DysonSphere.built(last))
    }
}
