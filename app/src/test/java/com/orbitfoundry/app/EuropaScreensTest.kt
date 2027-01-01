package com.orbitfoundry.app

import com.orbitfoundry.app.ui.buildSceneView
import com.orbitfoundry.app.ui.likes
import com.orbitfoundry.app.ui.sceneLight
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.sim.ActionPreview
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ProjectState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.canvas.SkyMap
import com.orbitfoundry.ui.components.ThermometerReading
import com.orbitfoundry.ui.scene.BuildingPictures
import com.orbitfoundry.ui.scene.BuildingSprites
import com.orbitfoundry.ui.scene.DistrictView
import com.orbitfoundry.ui.scene.SceneView
import com.orbitfoundry.ui.scene.projectsWithPicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EuropaScreensTest {
    private val names = DistrictId.entries.associateWith { it.name }
    private val world = BodyId.EUROPA
    private val field = DistrictId.EUROPA_ICE_FIELD
    private val pads = Districts.padIndices(field)

    /** The crew has landed before anything in [events] happens. */
    private fun onEuropa(vararg events: SimInputEvent): GameState {
        val start = SimulationEngine.createInitialState()
        val landed = SimulationEngine.step(start, 0.0, listOf(SimInputEvent.EnterCode("EUROPA"))).state
        return SimulationEngine.step(landed, 0.0, events.toList()).state
    }

    private fun build(
        nth: Int,
        type: ModuleType
    ) = SimInputEvent.BuildModule(world, pads[nth], type)

    private fun scene(state: GameState): SceneView =
        buildSceneView(OrbitUiState(gameState = state, selectedBody = world), names, names, BuildingPictures())

    private fun sign(state: GameState): DistrictView = scene(state).districts.single { it.id == field }

    private fun zone(state: GameState) = checkNotNull(sign(state).temperature).reading.zone

    @Test
    fun theSignTellsThatADrillIsFreezing() {
        val frozen = onEuropa(build(1, ModuleType.ICE_DRILL))
        assertEquals(StatusHealth.FROZEN, sign(frozen).status)
        assertTrue("the zone has a cold end", zone(frozen).start > 0f)
        val warm =
            onEuropa(
                build(1, ModuleType.ICE_DRILL),
                build(2, ModuleType.ALLOY_SMELTER),
                build(3, ModuleType.COMPONENT_FAB)
            )
        assertEquals(StatusHealth.BALANCED, sign(warm).status)
    }

    @Test
    fun theColdBothersNobodyWithoutADrill() {
        val state = onEuropa()
        assertEquals(StatusHealth.BALANCED, sign(state).status)
        assertEquals(0f, zone(state).start, 0f)
        assertEquals(0f, ThermometerReading.of(BodyId.EARTH, 70.0).zone.start, 0f)
    }

    @Test
    fun warmthIsGoodNewsForAFrozenDrill() {
        val state = onEuropa(build(1, ModuleType.ICE_DRILL))
        val effect = checkNotNull(ActionPreview.of(state, world, build(2, ModuleType.ALLOY_SMELTER)))
        val change = effect.temperature.getValue(field)
        assertTrue(change.after > change.before)
        assertTrue(effect.likes(field, change))
        val bare = onEuropa()
        val other = checkNotNull(ActionPreview.of(bare, world, build(2, ModuleType.ALLOY_SMELTER)))
        assertTrue(!other.likes(field, other.temperature.getValue(field)))
    }

    @Test
    fun theSubmarineWaitsBesideTheLanderOnceSomebodyThoughtOfIt() {
        val start = onEuropa()
        assertNull(scene(start).camp?.project)
        val projects = start.journey.projects + (ProjectId.SUBMARINE to ProjectState(1))
        val camp = checkNotNull(scene(start.copy(journey = start.journey.copy(projects = projects))).camp)
        assertEquals(ProjectId.SUBMARINE, camp.project)
    }

    @Test
    fun onlyEuropaHasAGiantPlanetInItsSky() {
        val state = onEuropa()
        for (body in BodyId.entries) {
            assertEquals("$body", body == world, sceneLight(state.body(body), state).giant != null)
        }
        assertNotNull("it goes around that planet", SkyMap.moonReach(world))
    }

    @Test
    fun everyProjectHasAPicture() {
        assertEquals(ProjectId.entries.toSet(), projectsWithPicture)
    }

    @Test
    fun everyWorldHasAPictureForWhatCanBeBuiltThere() {
        for (body in BodyId.entries) assertTrue(BuildingSprites.resIdFor(body, ModuleType.SUPERCONDUCTOR) != 0)
        for (type in ModuleType.entries) assertTrue("$type", BuildingSprites.resIdFor(world, type) != 0)
    }
}
