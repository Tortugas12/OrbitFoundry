package com.orbitfoundry.app

import com.orbitfoundry.app.ui.PillLogic
import com.orbitfoundry.app.ui.PillTarget
import com.orbitfoundry.app.ui.PillTopic
import com.orbitfoundry.app.ui.buildOptions
import com.orbitfoundry.app.ui.buildSceneView
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BottleneckAdvisor
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Goal
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.scene.SceneView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PillAndMenuTest {
    private val names = DistrictId.entries.associateWith { it.name }

    private fun stocked(amount: Double): GameState {
        val state = SimulationEngine.createInitialState()
        return state.withBody(
            state.body(BodyId.EARTH).copy(stockpiles = ResourceType.entries.associateWith { amount })
        )
    }

    private fun GameState.act(vararg events: SimInputEvent): GameState =
        SimulationEngine.step(this, 0.0, events.toList()).state

    private fun build(
        pad: Int,
        type: ModuleType
    ) = SimInputEvent.BuildModule(BodyId.EARTH, pad, type)

    /** Low on power, with room for another Solar Array. */
    private fun shortOfPower(): GameState =
        stocked(5_000.0).act(
            SimInputEvent.OpenDistrict(DistrictId.EARTH_FOUNDRY_ROW),
            build(1, ModuleType.ORE_EXTRACTOR),
            build(4, ModuleType.ALLOY_SMELTER),
            build(5, ModuleType.COMPONENT_FAB)
        )

    @Test
    fun theFirstGoalLeadsToAFreePadWhereTheBuildingFits() {
        val state = SimulationEngine.createInitialState()
        val body = state.body(BodyId.EARTH)
        val topic = PillLogic.topic(state, BodyId.EARTH)
        assertEquals(PillTopic.Next(Goal.BuildFirst(ModuleType.ORE_EXTRACTOR)), topic)
        val target = PillLogic.target(body, checkNotNull(topic)) as PillTarget.AtPad
        assertTrue(target.padIndex in body.freePads().map { it.index })
        assertEquals(ModuleType.ORE_EXTRACTOR, PillLogic.suggestedBuild(topic))
        val first = buildOptions(state, BodyId.EARTH, target.padIndex, ModuleType.ORE_EXTRACTOR).first()
        assertTrue(first.isSuggested && first.fits && first.affordable)
    }

    @Test
    fun aProblemWithAnAffordableFixComesBeforeTheGoalAndLeadsToThatFix() {
        val state = shortOfPower()
        val topic = PillLogic.topic(state, BodyId.EARTH)
        assertTrue("$topic", topic is PillTopic.Fix)
        assertNotNull(PillLogic.target(state.body(BodyId.EARTH), checkNotNull(topic)))
    }

    @Test
    fun aProblemThePlayerCannotFixYetLeavesTheGoalInView() {
        val broke = shortOfPower().let { it.withBody(it.body(BodyId.EARTH).copy(stockpiles = emptyMap())) }
        assertNotNull(BottleneckAdvisor.findProblem(broke.body(BodyId.EARTH), broke))
        assertTrue(PillLogic.topic(broke, BodyId.EARTH) is PillTopic.Next)
    }

    @Test
    fun theMenuOffersOnlyWhatIsKnownAndNeverTheSameBuildingAgain() {
        val state = stocked(5_000.0)
        val options = buildOptions(state, BodyId.EARTH, padIndex = 0, suggested = null)
        val standing = state.body(BodyId.EARTH).pads[0].activeType
        assertFalse(options.any { it.type == ModuleType.LAUNCH_PAD })
        assertFalse(options.any { it.type == standing })
        assertTrue("every option shows what it would do", options.all { it.effect != null })
    }

    @Test
    fun heatMarksItsDistrictOnceAndLeavesTheOthersAlone() {
        val hot =
            stocked(1e9).act(
                SimInputEvent.OpenDistrict(DistrictId.EARTH_FOUNDRY_ROW),
                build(4, ModuleType.ALLOY_SMELTER),
                build(5, ModuleType.COMPONENT_FAB),
                build(6, ModuleType.HULL_SHIPYARD)
            )
        val view = scene(hot)
        val marked = view.districts.filter { it.status != StatusHealth.BALANCED }.map { it.id }
        assertEquals(listOf(DistrictId.EARTH_FOUNDRY_ROW), marked)
    }

    @Test
    fun theSceneShowsWhatWorksAndWhatIsCarried() {
        val state = stocked(5_000.0).act(build(1, ModuleType.ORE_EXTRACTOR), build(2, ModuleType.ALLOY_SMELTER))
        val view = scene(state)
        assertEquals(Districts.padCount(BodyId.EARTH), view.buildings.size)
        assertTrue(checkNotNull(view.buildings[1]).activity > 0f)
        assertTrue(view.flows.any { it.fromPad == 1 && it.toPad == 2 })
        val quarry = view.districts.first { it.id == DistrictId.EARTH_QUARRY }
        assertEquals("EARTH_QUARRY degrees", quarry.temperature?.text)
        val closed = view.districts.first { it.id == DistrictId.EARTH_FOUNDRY_ROW }
        assertNull("a closed district has no temperature", closed.temperature)
    }

    private fun scene(state: GameState): SceneView {
        val temperatures = names.mapValues { "${it.value} degrees" }
        return buildSceneView(OrbitUiState(gameState = state), names, temperatures, emptyMap())
    }
}
