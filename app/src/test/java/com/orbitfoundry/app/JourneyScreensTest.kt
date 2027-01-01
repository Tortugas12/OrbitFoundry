package com.orbitfoundry.app

import androidx.compose.ui.geometry.Size
import androidx.lifecycle.SavedStateHandle
import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.app.ui.PillLogic
import com.orbitfoundry.app.ui.PillTarget
import com.orbitfoundry.app.ui.PillTopic
import com.orbitfoundry.app.ui.crewLineRes
import com.orbitfoundry.app.ui.evolutionTextOf
import com.orbitfoundry.app.ui.isProjectWaiting
import com.orbitfoundry.app.ui.projectSite
import com.orbitfoundry.app.ui.statusMessageRes
import com.orbitfoundry.app.viewmodel.ClockProvider
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.StatusMessage
import com.orbitfoundry.app.viewmodel.TabEntry
import com.orbitfoundry.app.viewmodel.Voyage
import com.orbitfoundry.platform.gpgs.LocalOnlyGamesAdapter
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveStore
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.CrewLine
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.EvolutionTier
import com.orbitfoundry.sim.Evolutions
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Goal
import com.orbitfoundry.sim.JourneyState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ProjectState
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.ui.scene.LaunchFlight
import com.orbitfoundry.ui.scene.LaunchMoment
import com.orbitfoundry.ui.scene.SceneGeometry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyScreensTest {
    private class OneSave(private val state: GameState) : SaveStore {
        override suspend fun load(): SaveLoadResult = SaveLoadResult.Loaded(state, recoveredFromBackup = false)

        override suspend fun save(state: GameState): SaveWriteResult = SaveWriteResult.Success

        override fun exportJson(state: GameState): String = ""

        override fun importJson(rawJson: String): Result<GameState> = Result.failure(IllegalArgumentException())
    }

    private val rich = ResourceType.entries.associateWith { 1e6 }

    private fun journey(vararg projects: Pair<ProjectId, ProjectState>): GameState {
        val state = SimulationEngine.createInitialState(nowEpochSec = 1L)
        val stocked = state.withBody(state.body(BodyId.EARTH).copy(stockpiles = rich))
        return stocked.copy(journey = JourneyState(projects.toMap()))
    }

    private fun TestScope.game(state: GameState): OrbitViewModel {
        val sound =
            object : SoundPlayer {
                override fun play(
                    cue: SoundCue,
                    muted: Boolean
                ) = Unit
            }
        val haptics =
            object : HapticsPlayer {
                override fun perform(
                    cue: HapticCue,
                    muted: Boolean
                ) = Unit
            }
        val clock =
            object : ClockProvider {
                override fun nowEpochSeconds(): Long = 1L
            }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vm =
            OrbitViewModel(
                savedStateHandle = SavedStateHandle(),
                saveStore = OneSave(state),
                gamesAdapter = LocalOnlyGamesAdapter(),
                soundPlayer = sound,
                hapticsPlayer = haptics,
                clockProvider = clock,
                mainDispatcher = dispatcher
            )
        advanceUntilIdle()
        return vm
    }

    private fun readyToLand() =
        journey(
            ProjectId.SATELLITE to ProjectState(5),
            ProjectId.MOON_LANDING to ProjectState(4)
        )

    @Test
    fun theFirstLandingIsFlownAndEndsOnTheMoon() =
        runTest {
            val vm = game(readyToLand())
            assertEquals(listOf(BodyId.EARTH), TabEntry.available(vm.uiState.value.gameState).mapNotNull { it.world })
            vm.dispatch(SimInputEvent.LaunchProject(ProjectId.MOON_LANDING))
            advanceUntilIdle()
            assertEquals(Voyage(BodyId.EARTH, BodyId.MOON, isFirst = true), vm.uiState.value.voyage)
            assertEquals("still on the way", BodyId.EARTH, vm.uiState.value.selectedBody)
            vm.navigation.finishVoyage()
            assertNull(vm.uiState.value.voyage)
            assertEquals(BodyId.MOON, vm.uiState.value.selectedBody)
            val worlds = TabEntry.available(vm.uiState.value.gameState).mapNotNull { it.world }
            assertEquals(listOf(BodyId.EARTH, BodyId.MOON), worlds)
        }

    @Test
    fun everyLaterTripIsFlownTooButNobodyFliesToWhereTheyAre() =
        runTest {
            val vm = game(readyToLand())
            vm.navigation.travelTo(BodyId.MOON)
            assertNull("not reached yet", vm.uiState.value.voyage)
            vm.dispatch(SimInputEvent.LaunchProject(ProjectId.MOON_LANDING))
            advanceUntilIdle()
            vm.navigation.finishVoyage()
            vm.navigation.selectEntry(TabEntry(GameTab.FACTORY, BodyId.MOON))
            assertNull(vm.uiState.value.voyage)
            vm.navigation.selectEntry(TabEntry(GameTab.FACTORY, BodyId.EARTH))
            assertEquals(Voyage(BodyId.MOON, BodyId.EARTH, isFirst = false), vm.uiState.value.voyage)
            vm.navigation.finishVoyage()
            assertEquals(BodyId.EARTH, vm.uiState.value.selectedBody)
        }

    @Test
    fun aPartOfTheSphereFliesInItsOwnFilm() =
        runTest {
            val start = SimulationEngine.createInitialState()
            val ready = SimulationEngine.step(start, 0.0, listOf(SimInputEvent.EnterCode("SPHERE"))).state
            val vm = game(ready)
            vm.navigation.selectTab(GameTab.RESEARCH)
            vm.dispatch(SimInputEvent.LaunchProject(ProjectId.DYSON_CORE))
            assertEquals(ProjectId.DYSON_CORE, vm.uiState.value.assembly)
            assertNull("no launch on the horizon", vm.uiState.value.launch)
            vm.navigation.travelTo(BodyId.MARS)
            assertNull("nobody leaves during the film", vm.uiState.value.voyage)
            vm.navigation.finishAssembly()
            assertFalse(vm.uiState.value.isFilm)
            assertEquals(GameTab.FACTORY, vm.uiState.value.tab)
        }

    @Test
    fun tabsAppearWhenThereIsSomethingInThem() {
        val start = SimulationEngine.createInitialState()
        assertEquals(listOf(GameTab.FACTORY), GameTab.available(start))
        val idea = journey(ProjectId.BETTER_DRILLING to ProjectState())
        assertEquals(listOf(GameTab.FACTORY, GameTab.RESEARCH), GameTab.available(idea))
        val eye = journey(ProjectId.SATELLITE to ProjectState(delivered = 3, isDone = true))
        assertEquals(GameTab.entries, GameTab.available(eye))
        // A save without the tab that was open leads back to the factory.
        assertEquals(GameTab.FACTORY, OrbitUiState(gameState = start, selectedTab = GameTab.RESEARCH).tab)
    }

    @Test
    fun theGoalLeadsToTheProjectOnceEverythingIsOpen() {
        val deliver = Goal.Deliver(ProjectId.SATELLITE, ResourceType.HULLS, 1.0, 2.0, 0.5)
        val earth = journey().body(BodyId.EARTH)
        for (goal in listOf(deliver, Goal.Launch(ProjectId.SATELLITE))) {
            assertEquals(PillTarget.InResearch, PillLogic.target(earth, PillTopic.Next(goal)))
        }
    }

    @Test
    fun theTabMarksWhatCanBeDoneNow() {
        val open = journey(ProjectId.SATELLITE to ProjectState())
        assertTrue(isProjectWaiting(open))
        assertFalse(isProjectWaiting(open.withBody(open.body(BodyId.EARTH).copy(stockpiles = emptyMap()))))
        assertTrue(isProjectWaiting(journey(ProjectId.SATELLITE to ProjectState(delivered = 3))))
        assertFalse(isProjectWaiting(journey(ProjectId.SATELLITE to ProjectState(delivered = 3, isDone = true))))
    }

    @Test
    fun theHorizonShowsTheRoadBeforeSideProjects() {
        assertNull(projectSite(journey()))
        val side = ProjectId.BETTER_DRILLING to ProjectState(delivered = 1)
        assertEquals(ProjectId.BETTER_DRILLING, projectSite(journey(side))?.project)
        val both = projectSite(journey(side, ProjectId.TEST_ROCKET to ProjectState(delivered = 2)))
        assertEquals(ProjectId.TEST_ROCKET, both?.project)
        assertEquals(2, both?.delivered)
    }

    @Test
    fun aLaunchIsWatchedFromTheFactory() =
        runTest {
            val ready = ProjectState(delivered = Projects.def(ProjectId.SATELLITE).deliveries.size)
            val vm = game(journey(ProjectId.SATELLITE to ready))
            vm.navigation.selectTab(GameTab.RESEARCH)
            vm.dispatch(SimInputEvent.LaunchProject(ProjectId.SATELLITE))
            assertEquals(GameTab.FACTORY, vm.uiState.value.tab)
            assertEquals(ProjectId.SATELLITE, vm.uiState.value.launch?.project)
            assertTrue(CrewLine.SATELLITE_DONE in vm.uiState.value.crewLines)
            vm.launchShown()
            assertNull(vm.uiState.value.launch)
            assertNull("the crew has told it already", vm.uiState.value.statusMessage)
        }

    @Test
    fun aSilentCrewStillWritesTheLogAndALaunchStillHasAnEnd() =
        runTest {
            val ready = ProjectState(delivered = Projects.def(ProjectId.SATELLITE).deliveries.size)
            val quiet = SettingsState(crewSpeaks = false)
            val vm = game(journey(ProjectId.SATELLITE to ready).copy(settings = quiet))
            vm.dispatch(SimInputEvent.LaunchProject(ProjectId.SATELLITE))
            assertTrue(vm.uiState.value.crewLines.isEmpty())
            assertTrue(CrewLine.SATELLITE_DONE in vm.uiState.value.gameState.crew.lines)
            vm.launchShown()
            assertEquals(StatusMessage.LAUNCH_REACHED, vm.uiState.value.statusMessage)
        }

    @Test
    fun anOlderFactoryIsNotGreetedWithEverythingAtOnce() =
        runTest {
            val done = ProjectState(delivered = 3, isDone = true)
            val vm = game(journey(ProjectId.ENGINE_TEST_STAND to done, ProjectId.TEST_ROCKET to done))
            vm.dispatch(SimInputEvent.UpdateSettings(SettingsState()))
            assertTrue(vm.uiState.value.gameState.crew.lines.size > 2)
            assertEquals(2, vm.uiState.value.crewLines.size)
            vm.crewLineShown()
            assertEquals(1, vm.uiState.value.crewLines.size)
        }

    @Test
    fun everythingHasItsWords() {
        for (line in CrewLine.entries) assertTrue(crewLineRes(line) != 0)
        for (message in StatusMessage.entries) assertTrue(statusMessageRes(message) != 0)
        for (type in ModuleType.entries) {
            for (tier in EvolutionTier.entries) {
                for (option in EvolutionOption.entries) {
                    val exists = Evolutions.of(type, tier, option) != null
                    assertEquals("$type $tier $option", exists, evolutionTextOf(type, tier, option) != null)
                }
            }
        }
    }

    @Test
    fun rocketsLeaveOrComeBackDownGently() {
        val steps = (0..100).map { it / 100f }

        fun flight(reached: Boolean) = steps.map { LaunchFlight.pose(LaunchMoment(ProjectId.TEST_ROCKET, reached, it)) }
        val good = flight(reached = true)
        assertTrue("out of sight at the end", good.last().rise > 1f)
        assertTrue(good.zipWithNext { a, b -> b.rise - a.rise }.all { it >= 0f })
        val short = flight(reached = false)
        assertEquals(0f, short.last().rise, 0.001f)
        assertTrue("never out of sight", short.all { it.rise < 1f })
        assertTrue(short.any { it.hasParachute } && short.none { it.hasParachute && it.flame > 0f })
        for (poses in listOf(good, short)) {
            val jumps = poses.zipWithNext { a, b -> kotlin.math.abs(b.rise - a.rise) }
            assertTrue("no jumps", jumps.max() < 0.08f)
        }
        val stand = steps.map { LaunchFlight.pose(LaunchMoment(ProjectId.ENGINE_TEST_STAND, true, it)) }
        assertTrue(stand.all { it.rise == 0f } && stand.any { it.flame == 1f })
    }

    @Test
    fun theProjectSiteStandsInTheSkyAndNeverOnABuilding() {
        val windows = listOf(Size(360f, 540f), Size(411f, 800f), Size(800f, 312f), Size(1280f, 750f), Size(2560f, 700f))
        for (window in windows) {
            val layout = SceneGeometry.layout(BodyId.EARTH, window)
            val site = layout.site
            assertTrue("$window", site.left >= 0f && site.top >= 0f && site.bottom <= layout.horizonY)
            assertNotNull(layout.plots.firstOrNull { it.bounds.top >= site.bottom })
            assertTrue("$window", layout.plots.none { it.bounds.overlaps(site) })
        }
    }
}
