package com.orbitfoundry.app

import androidx.compose.ui.graphics.luminance
import com.orbitfoundry.app.ui.buildSceneView
import com.orbitfoundry.app.ui.projectSite
import com.orbitfoundry.app.ui.sceneLight
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ProjectState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.sim.Weather
import com.orbitfoundry.ui.scene.BuildingPictures
import com.orbitfoundry.ui.scene.MarsLight
import com.orbitfoundry.ui.scene.SceneView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MarsScreensTest {
    private val names = DistrictId.entries.associateWith { it.name }

    private fun onMars(): GameState =
        SimulationEngine
            .step(SimulationEngine.createInitialState(), 0.0, listOf(SimInputEvent.EnterCode("MARS")))
            .state

    private fun GameState.minutesAfterLanding(minutes: Double): GameState =
        copy(simTimeSec = body(BodyId.MARS).landedAtSec + minutes * 60)

    private fun haze(state: GameState): Float = sceneLight(state.body(BodyId.MARS), state).haze

    private fun scene(
        state: GameState,
        world: BodyId
    ): SceneView {
        val uiState = OrbitUiState(gameState = state, selectedBody = world)
        return buildSceneView(uiState, names, names, BuildingPictures())
    }

    @Test
    fun aStormGathersAndSettlesWithoutAJump() {
        val start = onMars()
        val storm = Weather.FIRST_CALM_SEC / 60
        assertEquals(0f, haze(start.minutesAfterLanding(storm - 1)), 0f)
        assertEquals(1f, haze(start.minutesAfterLanding(storm + 5)), 0f)
        assertEquals(0f, haze(start.minutesAfterLanding(storm + Weather.STORM_SEC / 60 + 1)), 0f)
        val seconds = (-5..45).map { haze(start.minutesAfterLanding(storm + it / 60.0)) }
        for ((one, next) in seconds.zipWithNext()) assertTrue("$one to $next", abs(one - next) < 0.06f)
    }

    @Test
    fun aStormDimsTheLandButEverythingCanStillBeSeen() {
        val calm = MarsLight(12f).tint.luminance()
        val storm = MarsLight(12f, haze = 1f).tint.luminance()
        assertTrue("$storm is dimmer than $calm", storm < calm)
        for (hour in 0..23) assertTrue("at $hour", MarsLight(hour.toFloat(), haze = 1f).tint.luminance() > 0.15f)
    }

    @Test
    fun theWeatherMastRisesWithEveryDelivery() {
        val start = onMars()
        val known = start.journey.projects - ProjectId.WEATHER_MAST

        fun mast(progress: ProjectState?): Float? {
            val projects = progress?.let { known + (ProjectId.WEATHER_MAST to it) } ?: known
            val state = start.copy(journey = start.journey.copy(projects = projects))
            val camp = checkNotNull(scene(state, BodyId.MARS).camp)
            return camp.built.takeIf { camp.project == ProjectId.WEATHER_MAST }
        }
        assertNull("nobody has thought of it yet", mast(null))
        assertEquals(0f, checkNotNull(mast(ProjectState(0))), 0f)
        assertTrue(checkNotNull(mast(ProjectState(1))) > 0f)
    }

    @Test
    fun onlyMarsWorkStandsOnMarsAndOnlyEarthWorkOnEarth() {
        val state = onMars()
        val project = projectSite(state)
        val atHome = scene(state, BodyId.EARTH).camp
        assertEquals("the lander stands at home unless a project needs the room", project == null, atHome != null)
        assertNull("nothing from Mars is built there", atHome?.project)
        assertEquals("the best lander flies everywhere", BodyId.MARS, scene(state, BodyId.MOON).camp?.newest)
        val mast = mapOf(ProjectId.WEATHER_MAST to ProjectState(1))
        val site = projectSite(state.copy(journey = state.journey.copy(projects = state.journey.projects + mast)))
        assertTrue("the mast is not built on Earth", site?.project != ProjectId.WEATHER_MAST)
    }
}
