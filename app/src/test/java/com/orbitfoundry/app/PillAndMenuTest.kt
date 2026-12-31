package com.orbitfoundry.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.luminance
import com.orbitfoundry.app.ui.PillLogic
import com.orbitfoundry.app.ui.PillTarget
import com.orbitfoundry.app.ui.PillTopic
import com.orbitfoundry.app.ui.SceneActions
import com.orbitfoundry.app.ui.buildOptions
import com.orbitfoundry.app.ui.buildSceneView
import com.orbitfoundry.app.ui.hit
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BottleneckAdvisor
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Goal
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.Problem
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SiloInputEvent
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.scene.BuildingPictures
import com.orbitfoundry.ui.scene.DayLight
import com.orbitfoundry.ui.scene.DistrictPlot
import com.orbitfoundry.ui.scene.SceneGeometry
import com.orbitfoundry.ui.scene.SceneLayout
import com.orbitfoundry.ui.scene.SceneView
import com.orbitfoundry.ui.scene.lightOn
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

    /** Low on power, with room for another Solar Array and for everything that is made. */
    private fun shortOfPower(): GameState =
        stocked(5_000.0).act(
            SimInputEvent.OpenDistrict(DistrictId.EARTH_FOUNDRY_ROW),
            build(1, ModuleType.ORE_EXTRACTOR),
            build(4, ModuleType.ALLOY_SMELTER),
            build(5, ModuleType.COMPONENT_FAB)
        ).let {
            val known = it.body(BodyId.EARTH).silo.known
            it.act(SiloInputEvent.AssignSpace(BodyId.EARTH, CommonSilo.evenShares(known)))
        }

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
    fun whatBelongsInTheDistrictComesFirstAndEverythingElseStaysPossible() {
        val state = stocked(5_000.0)
        val quarry = buildOptions(state, BodyId.EARTH, padIndex = 1, suggested = ModuleType.ALLOY_SMELTER)
        val fitting = quarry.takeWhile { it.fits }
        assertEquals(listOf(ModuleType.ORE_EXTRACTOR), fitting.map { it.type })
        assertEquals("then the one that helps the goal", ModuleType.ALLOY_SMELTER, quarry[fitting.size].type)
        assertTrue("and nothing that fits hides further down", quarry.drop(fitting.size).none { it.fits })
        val elsewhere = buildOptions(state, BodyId.EARTH, padIndex = 5, suggested = null)
        assertEquals("the same buildings everywhere", quarry.map { it.type }.toSet(), elsewhere.map { it.type }.toSet())
    }

    @Test
    fun aResourceWithoutSpaceLeadsToTheSiloEvenWithEmptyPockets() {
        val built =
            stocked(5_000.0).act(
                SimInputEvent.OpenDistrict(DistrictId.EARTH_FOUNDRY_ROW),
                build(0, ModuleType.SOLAR_ARRAY),
                build(1, ModuleType.SOLAR_ARRAY),
                build(5, ModuleType.COMPONENT_FAB),
                SiloInputEvent.AssignSpace(
                    BodyId.EARTH,
                    mapOf(ResourceType.ORE to 0.5, ResourceType.ALLOYS to 0.5, ResourceType.COMPONENTS to 0.0)
                )
            )
        val topic = PillLogic.topic(built, BodyId.EARTH)
        assertEquals(Problem.NoSpace(ResourceType.COMPONENTS), (topic as PillTopic.Fix).advice.problem)
        assertEquals(PillTarget.InSilo, PillLogic.target(built.body(BodyId.EARTH), topic))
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
        val carried = view.routes.map { Triple(it.from, it.to, it.resource) }
        assertTrue("$carried", Triple(1, 2, ResourceType.ORE) in carried)
        assertTrue("$carried", Triple(2, null, ResourceType.ALLOYS) in carried)
        assertEquals(setOf(1, 2), view.connectedPads)
        val quarry = view.districts.first { it.id == DistrictId.EARTH_QUARRY }
        assertEquals("EARTH_QUARRY degrees", quarry.temperature?.text)
        val closed = view.districts.first { it.id == DistrictId.EARTH_FOUNDRY_ROW }
        assertNull("a closed district has no temperature", closed.temperature)
    }

    private fun scene(state: GameState): SceneView {
        val temperatures = names.mapValues { "${it.value} degrees" }
        return buildSceneView(OrbitUiState(gameState = state), names, temperatures, BuildingPictures())
    }

    @Test
    fun lampsBringBackTheColorsOfABuildingAtNight() {
        val state = stocked(5_000.0).act(build(1, ModuleType.ORE_EXTRACTOR), build(2, ModuleType.ALLOY_SMELTER))
        val view = scene(state)

        fun at(
            hour: Float,
            activity: Float
        ) = view
            .copy(light = DayLight(hour), buildings = view.buildings.map { it?.copy(activity = activity) })
            .lightOn(1)
            .luminance()
        assertEquals("by day", 1f, at(12f, activity = 1f), 0.01f)
        val dark = DayLight(0f).tint.luminance()
        assertTrue("a small lamp stays on", at(0f, activity = 0f) > dark)
        assertTrue("work needs light", at(0f, activity = 1f) > at(0f, activity = 0f))
        assertTrue("it is still night", at(0f, activity = 1f) < 1f)
    }

    @Test
    fun onlyWhatWasRaisedWithHeliumLooksModernOnEarth() {
        val start = stocked(5_000.0).act(build(1, ModuleType.ORE_EXTRACTOR), build(2, ModuleType.ALLOY_SMELTER))
        val earth = start.body(BodyId.EARTH)
        val pads = earth.pads.map { if (it.index == 1) it.copy(level = 10) else it }
        val rich = ResourceType.entries.associateWith { 1e6 }
        val ready = start.withBody(earth.copy(pads = pads, stockpiles = rich))
        assertEquals(BodyId.EARTH, checkNotNull(scene(ready).buildings[1]).look)
        val raised = scene(ready.act(SimInputEvent.UpgradeModule(BodyId.EARTH, 1)))
        assertEquals(BodyId.MOON, checkNotNull(raised.buildings[1]).look)
        assertEquals(BodyId.EARTH, checkNotNull(raised.buildings[2]).look)
        assertEquals(BodyId.EARTH, raised.silo.look)
    }

    @Test
    fun aTapOnEmptyGroundClosesAnOpenMenu() {
        val view = scene(stocked(5_000.0).act(build(1, ModuleType.ORE_EXTRACTOR)))
        val open = view.copy(selectedPad = 1)
        for (size in listOf(Size(411f, 700f), Size(1280f, 720f), Size(800f, 300f))) {
            val layout = SceneGeometry.layout(BodyId.EARTH, size)

            fun tap(
                view: SceneView,
                at: Offset
            ): String {
                var answer = "nothing"
                val actions =
                    SceneActions(
                        onPad = { answer = "pad $it" },
                        onDistrict = { answer = it.name },
                        onSilo = { answer = "silo" },
                        onQuickUpgrade = {},
                        onSky = { answer = "sky" },
                        onOutside = { answer = "close" },
                        onProject = { answer = "project" },
                        onLaunchShown = {},
                        onZoomedIn = {}
                    )
                actions.hit(layout, view, at, 1f)
                return answer
            }
            for (plot in layout.plots) {
                val bare = bareSpot(layout, plot)
                assertEquals("$size: no menu", plot.id.name, tap(view, bare))
                assertEquals("$size: over a menu", "close", tap(open, bare))
                val inward = if (plot.signEndsHere) -12f else 12f
                val sign = plot.sign + Offset(inward, 0f)
                if (SceneGeometry.padAt(layout, sign, 1f) == null) {
                    assertEquals("$size: the sign", plot.id.name, tap(open, sign))
                }
            }
            assertEquals("$size: another building", "pad 2", tap(open, layout.padCenters[2]))
        }
    }

    private fun bareSpot(
        layout: SceneLayout,
        plot: DistrictPlot
    ): Offset {
        val area = plot.bounds.deflate(1f)
        val spots = (0..STEPS).flatMap { x -> (0..STEPS).map { y -> area.spot(x, y) } }
        return spots.first {
            SceneGeometry.padAt(layout, it, 1f) == null && !SceneGeometry.isSiloAt(layout, it) &&
                !SceneGeometry.isSignAt(plot, it)
        }
    }

    private fun Rect.spot(
        x: Int,
        y: Int
    ) = Offset(left + width * x / STEPS, top + height * y / STEPS)

    private companion object {
        const val STEPS = 12
    }
}
