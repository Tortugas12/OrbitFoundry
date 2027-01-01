package com.orbitfoundry.app

import com.orbitfoundry.app.ui.buildSceneView
import com.orbitfoundry.app.ui.farLandings
import com.orbitfoundry.app.ui.sceneLight
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ProjectState
import com.orbitfoundry.sim.Rock
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.ui.scene.BuildingPictures
import com.orbitfoundry.ui.scene.SceneView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeltScreensTest {
    private val names = DistrictId.entries.associateWith { it.name }
    private val nearRocks = Districts.padIndices(DistrictId.BELT_NEAR_ROCKS)

    /** The crew has landed before anything in [events] happens. */
    private fun inTheBelt(vararg events: SimInputEvent): GameState {
        val start = SimulationEngine.createInitialState()
        val landed = SimulationEngine.step(start, 0.0, listOf(SimInputEvent.EnterCode("BELT"))).state
        return SimulationEngine.step(landed, 0.0, events.toList()).state
    }

    private fun scene(
        state: GameState,
        world: BodyId = BodyId.BELT
    ): SceneView {
        val uiState = OrbitUiState(gameState = state, selectedBody = world)
        return buildSceneView(uiState, names, names, BuildingPictures())
    }

    @Test
    fun everyOpenPadAmongTheRocksShowsItsRock() {
        val pad = nearRocks.last()
        val state = inTheBelt(SimInputEvent.BuildModule(BodyId.BELT, pad, ModuleType.TITANIUM_MINER))
        val rocks = scene(state).rocks
        assertEquals("closed districts show none", nearRocks.toSet(), rocks.keys)
        assertTrue(rocks.getValue(pad).isDug)
        assertFalse(rocks.getValue(nearRocks[nearRocks.size - 2]).isDug)
        for (world in BodyId.entries - BodyId.BELT) assertTrue("$world", scene(state, world).rocks.isEmpty())
    }

    @Test
    fun theNextRockComesCloserWhileNobodyDigs() {
        val pad = nearRocks.last()

        fun arrival(driftSec: Double): Float? {
            val state = inTheBelt()
            val belt = state.body(BodyId.BELT)
            val rocks = mapOf(pad to Rock(left = 0.2, driftSec = driftSec))
            return scene(
                state.copy(bodies = state.bodies + (BodyId.BELT to belt.copy(rocks = rocks)))
            ).rocks[pad]?.arrival
        }
        assertEquals(0f, checkNotNull(arrival(0.0)), 0f)
        assertTrue(checkNotNull(arrival(600.0)) > checkNotNull(arrival(300.0)))
        assertNull("a full rock needs no other", scene(inTheBelt()).rocks.getValue(pad).arrival)
    }

    @Test
    fun theProbeStandsBesideTheLanderOnceSomebodyThoughtOfIt() {
        val start = inTheBelt()
        assertNull(scene(start).camp?.project)
        val projects = start.journey.projects + (ProjectId.PROSPECTOR to ProjectState(1))
        val camp = checkNotNull(scene(start.copy(journey = start.journey.copy(projects = projects))).camp)
        assertEquals(ProjectId.PROSPECTOR, camp.project)
        assertTrue(camp.built > 0f && camp.built < 1f)
    }

    @Test
    fun onlyTheBeltFloatsInSpace() {
        val state = inTheBelt()
        for (world in BodyId.entries) {
            assertEquals("$world", world == BodyId.BELT, sceneLight(state.body(world), state).isInSpace)
        }
    }

    @Test
    fun everyWorldBeyondTheMoonHasItsLanding() {
        assertEquals(BodyId.entries.toSet() - BodyId.EARTH - BodyId.MOON, farLandings.keys)
    }
}
