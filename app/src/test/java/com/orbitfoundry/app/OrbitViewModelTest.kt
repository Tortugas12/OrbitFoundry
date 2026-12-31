package com.orbitfoundry.app

import androidx.lifecycle.SavedStateHandle
import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.app.ui.stepBack
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.ClockProvider
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.SaveNotice
import com.orbitfoundry.app.viewmodel.StatusMessage
import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveStore
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.JourneyState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ProjectState
import com.orbitfoundry.sim.SaveCodec
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.sim.SupplyFlight
import com.orbitfoundry.sim.SupplyKind
import com.orbitfoundry.sim.SupplyState
import com.orbitfoundry.sim.ThemeId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrbitViewModelTest {
    private class FakeSaveStore(
        var saved: GameState? = null,
        private val loadDelayMs: Long = 0L
    ) : SaveStore {
        var failWrites = false
        var loadResult: SaveLoadResult? = null
        var writes = 0

        override suspend fun load(): SaveLoadResult {
            delay(loadDelayMs)
            loadResult?.let { return it }
            return saved?.let { SaveLoadResult.Loaded(it, recoveredFromBackup = false) } ?: SaveLoadResult.NotFound
        }

        override suspend fun save(state: GameState): SaveWriteResult {
            if (failWrites) return SaveWriteResult.Failure("disk full")
            saved = state
            writes += 1
            return SaveWriteResult.Success
        }

        override fun exportJson(state: GameState): String = SaveCodec.encode(state)

        override fun importJson(rawJson: String): Result<GameState> =
            try {
                Result.success(SaveCodec.decode(rawJson))
            } catch (serEx: SerializationException) {
                Result.failure(serEx)
            } catch (argEx: IllegalArgumentException) {
                Result.failure(argEx)
            }
    }

    private class FakeGamesAdapter(
        var signIn: GamesSignInState = GamesSignInState.LocalOnly,
        var cloudState: GameState? = null,
        private val latencyMs: Long = 0L
    ) : GamesServicesAdapter {
        var uploaded: GameState? = null
        var downloadFails = false
        val unlocked = mutableListOf<String>()

        override suspend fun signInSilently(): GamesSignInState = signIn

        override suspend fun uploadSnapshot(state: GameState): CloudSyncResult {
            delay(latencyMs)
            uploaded = state
            return CloudSyncResult.Synced
        }

        override suspend fun downloadSnapshot(): CloudFetchResult =
            if (downloadFails) {
                CloudFetchResult.Error("offline")
            } else {
                cloudState?.let { CloudFetchResult.Found(it) } ?: CloudFetchResult.Empty
            }

        override suspend fun unlockAchievement(achievementKey: String) {
            unlocked.add(achievementKey)
        }
    }

    private class FakeClock(var epochSec: Long = 10_000L) : ClockProvider {
        override fun nowEpochSeconds(): Long = epochSec
    }

    private class NoOpSound : SoundPlayer {
        val played = mutableListOf<SoundCue>()

        override fun play(
            cue: SoundCue,
            muted: Boolean
        ) {
            if (!muted) played.add(cue)
        }
    }

    private class NoOpHaptics : HapticsPlayer {
        val performed = mutableListOf<HapticCue>()

        override fun perform(
            cue: HapticCue,
            muted: Boolean
        ) {
            if (!muted) performed.add(cue)
        }
    }

    @Test
    fun buildAndDismantleWorkAndPersist() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val store = FakeSaveStore()
            val sound = NoOpSound()
            val haptics = NoOpHaptics()
            val vm =
                OrbitViewModel(
                    savedStateHandle = SavedStateHandle(),
                    saveStore = store,
                    gamesAdapter = FakeGamesAdapter(),
                    soundPlayer = sound,
                    hapticsPlayer = haptics,
                    clockProvider = FakeClock(),
                    mainDispatcher = dispatcher
                )
            advanceUntilIdle()

            vm.dispatch(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
            advanceUntilIdle()
            assertNotNull(store.saved)

            val beforeOre = vm.uiState.value.gameState.bodies.getValue(BodyId.EARTH).stockpiles
            vm.dispatch(SimInputEvent.DismantleModule(BodyId.EARTH, 1))
            advanceUntilIdle()
            assertNull(vm.uiState.value.gameState.body(BodyId.EARTH).pads[1].moduleType)
            val afterOre = vm.uiState.value.gameState.bodies.getValue(BodyId.EARTH).stockpiles
            assertTrue(
                (afterOre[com.orbitfoundry.sim.ResourceType.ORE] ?: 0.0) >
                    (beforeOre[com.orbitfoundry.sim.ResourceType.ORE] ?: 0.0)
            )
            assertTrue(sound.played.contains(SoundCue.BUILD))
            assertTrue(haptics.performed.contains(HapticCue.CONFIRM))
        }

    @Test
    fun catchingAShuttleShowsWhatWasInItAndALateTapIsNoMistake() =
        runTest {
            val flight = SupplyFlight(number = 1, kind = SupplyKind.LOADED, remainingSec = 20.0)
            val seeded =
                SimulationEngine.createInitialState(nowEpochSec = 10_000L).copy(supply = SupplyState(flight, 0.0, 1))
            val sound = NoOpSound()
            val vm =
                OrbitViewModel(
                    savedStateHandle = SavedStateHandle(),
                    saveStore = FakeSaveStore(saved = seeded),
                    gamesAdapter = FakeGamesAdapter(),
                    soundPlayer = sound,
                    hapticsPlayer = NoOpHaptics(),
                    clockProvider = FakeClock(),
                    mainDispatcher = StandardTestDispatcher(testScheduler)
                )
            advanceUntilIdle()
            val before = vm.uiState.value.gameState.body(BodyId.EARTH).stockpiles
            vm.dispatch(SimInputEvent.CatchSupplyShuttle)
            val caught = checkNotNull(vm.uiState.value.lastCatch)
            val after = vm.uiState.value.gameState.body(BodyId.EARTH).stockpiles
            assertTrue(caught.rewards.isNotEmpty())
            for ((resource, amount) in caught.rewards) {
                assertEquals(amount, after.getValue(resource) - (before[resource] ?: 0.0), 1e-6)
            }
            sound.played.clear()
            vm.dispatch(SimInputEvent.CatchSupplyShuttle)
            assertEquals("nothing new was caught", caught, vm.uiState.value.lastCatch)
            assertNull(vm.uiState.value.statusMessage)
            assertTrue(sound.played.isEmpty())
        }

    @Test
    fun settingsSafImportExportAndOfflineSummaryWork() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val seeded =
                SimulationEngine.step(
                    SimulationEngine.createInitialState(nowEpochSec = 10_000L),
                    0.0,
                    listOf(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
                ).state
            val store = FakeSaveStore(saved = seeded)
            val clock = FakeClock(epochSec = 13_600L) // 1 hour later
            val vm =
                OrbitViewModel(
                    savedStateHandle = SavedStateHandle(),
                    saveStore = store,
                    gamesAdapter = FakeGamesAdapter(),
                    soundPlayer = NoOpSound(),
                    hapticsPlayer = NoOpHaptics(),
                    clockProvider = clock,
                    mainDispatcher = dispatcher
                )
            advanceUntilIdle()
            assertEquals(ActiveOverlay.OFFLINE_SUMMARY, vm.uiState.value.activeOverlay)
            assertEquals(3_600L, vm.uiState.value.offlineSummary?.simulatedSeconds)
            vm.dismissOverlay()

            val updatedSettings =
                SettingsState(
                    themeId = ThemeId.NASA_CERAMIC,
                    numberFormatMode = NumberFormatMode.SCIENTIFIC,
                    sfxMuted = true,
                    hapticsMuted = true
                )
            vm.dispatch(SimInputEvent.UpdateSettings(updatedSettings))
            advanceUntilIdle()
            val exported = vm.exportSaveJson()
            assertTrue(exported.contains("NASA_CERAMIC"))

            vm.importSaveJson("bad-json")
            assertEquals(StatusMessage.IMPORT_FAILED, vm.uiState.value.statusMessage)
            vm.importSaveJson(exported)
            advanceUntilIdle()
            assertEquals(StatusMessage.SAVE_IMPORTED, vm.uiState.value.statusMessage)
            assertEquals(ThemeId.NASA_CERAMIC, vm.uiState.value.gameState.settings.themeId)
        }

    @Test
    fun cloudConflictPromptsPickSaveAndResolvesChoice() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val local =
                atLevel(10, playedSec = 100.0)
            val cloud =
                atLevel(4, playedSec = 900.0)
            val games =
                FakeGamesAdapter(
                    signIn = GamesSignInState.SignedIn("Commander"),
                    cloudState = cloud
                )
            val vm =
                OrbitViewModel(
                    savedStateHandle = SavedStateHandle(),
                    saveStore = FakeSaveStore(saved = local),
                    gamesAdapter = games,
                    soundPlayer = NoOpSound(),
                    hapticsPlayer = NoOpHaptics(),
                    clockProvider = FakeClock(epochSec = 0L),
                    mainDispatcher = dispatcher
                )
            advanceUntilIdle()
            assertEquals(ActiveOverlay.CLOUD_CONFLICT, vm.uiState.value.activeOverlay)
            vm.resolveCloudConflict(useCloud = true)
            advanceUntilIdle()
            assertEquals(ActiveOverlay.NONE, vm.uiState.value.activeOverlay)
            assertEquals(4, vm.uiState.value.gameState.body(BodyId.EARTH).pads[0].level)
            assertEquals(cloud, games.uploaded)
        }

    private fun TestScope.viewModel(
        store: FakeSaveStore,
        games: FakeGamesAdapter = FakeGamesAdapter(),
        clock: FakeClock = FakeClock()
    ) = OrbitViewModel(
        savedStateHandle = SavedStateHandle(),
        saveStore = store,
        gamesAdapter = games,
        soundPlayer = NoOpSound(),
        hapticsPlayer = NoOpHaptics(),
        clockProvider = clock,
        mainDispatcher = StandardTestDispatcher(testScheduler)
    )

    private fun builtState(epochSec: Long = 10_000L): GameState =
        SimulationEngine.step(
            SimulationEngine.createInitialState(nowEpochSec = epochSec),
            0.0,
            listOf(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
        ).state

    @Test
    fun pausingOrActingBeforeTheSaveLoadsNeverOverwritesIt() =
        runTest {
            val seeded = builtState()
            val store = FakeSaveStore(saved = seeded, loadDelayMs = 500L)
            val clock = FakeClock(epochSec = 13_600L)
            val vm = viewModel(store, clock = clock)
            advanceTimeBy(100L)
            vm.dispatch(SimInputEvent.BuildModule(BodyId.EARTH, 2, ModuleType.SOLAR_ARRAY))
            vm.onLifecyclePaused()
            advanceTimeBy(100L)
            assertEquals(seeded, store.saved)

            advanceUntilIdle()
            val afterLoad = vm.uiState.value.gameState
            assertEquals(
                ModuleType.ORE_EXTRACTOR,
                afterLoad.body(BodyId.EARTH).pads[1].moduleType
            )
            // Resuming in the same second must not grant the offline hour a second time.
            vm.onLifecycleResumed()
            assertEquals(afterLoad.simTimeSec, vm.uiState.value.gameState.simTimeSec, 0.0)
            vm.onLifecyclePaused()
        }

    @Test
    fun failedWriteIsReportedToThePlayer() =
        runTest {
            val store = FakeSaveStore()
            val vm = viewModel(store)
            advanceUntilIdle()
            store.failWrites = true
            vm.dispatch(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
            advanceUntilIdle()
            assertEquals(StatusMessage.SAVE_FAILED, vm.uiState.value.statusMessage)
        }

    @Test
    fun failedCloudReadNeverUploadsOverTheCloudSave() =
        runTest {
            val games = FakeGamesAdapter(signIn = GamesSignInState.SignedIn("Commander"))
            games.downloadFails = true
            val vm = viewModel(FakeSaveStore(saved = builtState(epochSec = 0L)), games)
            advanceUntilIdle()
            vm.syncCloudSave()
            advanceUntilIdle()
            assertNull(games.uploaded)
            assertEquals(StatusMessage.CLOUD_SYNC_FAILED, vm.uiState.value.statusMessage)
        }

    @Test
    fun actionsTakenDuringACloudUploadAreKept() =
        runTest {
            val local = builtState().copy(simTimeSec = 900.0)
            val games =
                FakeGamesAdapter(
                    signIn = GamesSignInState.SignedIn("Commander"),
                    cloudState = SimulationEngine.createInitialState(),
                    latencyMs = 1_000L
                )
            val vm = viewModel(FakeSaveStore(saved = local), games)
            advanceTimeBy(500L)
            vm.dispatch(SimInputEvent.DismantleModule(BodyId.EARTH, 1))
            advanceUntilIdle()
            assertNotNull(games.uploaded)
            assertNull(vm.uiState.value.gameState.body(BodyId.EARTH).pads[1].moduleType)
        }

    @Test
    fun signingInUnlocksAchievementsEarnedEarlier() =
        runTest {
            val earned = builtState(epochSec = 0L)
            assertTrue(earned.achievements.unlockedIds.isNotEmpty())
            val games = FakeGamesAdapter(signIn = GamesSignInState.SignedIn("Commander"))
            viewModel(FakeSaveStore(saved = earned), games)
            advanceUntilIdle()
            assertEquals(earned.achievements.unlockedIds.toSet(), games.unlocked.toSet())
        }

    private fun atLevel(
        level: Int,
        playedSec: Double
    ): GameState {
        val state = SimulationEngine.createInitialState()
        val body = state.body(BodyId.EARTH)
        val pads = body.pads.map { if (it.index == 0) it.copy(level = level) else it }
        return state.copy(simTimeSec = playedSec).withBody(body.copy(pads = pads))
    }

    @Test
    fun pickingAPadWhileMovingMovesTheBuildingAndCancellingDoesNot() =
        runTest {
            val vm = viewModel(FakeSaveStore(saved = builtState()))
            advanceUntilIdle()

            fun typeAt(index: Int) =
                vm.uiState.value.gameState
                    .body(BodyId.EARTH)
                    .pads[index]
                    .moduleType

            vm.navigation.selectPad(1)
            vm.navigation.startMove(1)
            assertNull(vm.uiState.value.selectedPad)
            vm.navigation.cancelMove()
            vm.navigation.selectPad(3)
            assertEquals(3, vm.uiState.value.selectedPad)
            assertEquals(ModuleType.ORE_EXTRACTOR, typeAt(1))

            vm.navigation.startMove(1)
            vm.navigation.selectDistrict(DistrictId.EARTH_QUARRY)
            assertEquals("only a pad ends the move", 1, vm.uiState.value.movingFromPad)
            vm.navigation.selectPad(3)
            advanceUntilIdle()
            assertEquals(ModuleType.ORE_EXTRACTOR, typeAt(3))
            assertNull(typeAt(1))
            assertNull(vm.uiState.value.movingFromPad)
            assertEquals("the building stays selected", 3, vm.uiState.value.selectedPad)
        }

    @Test
    fun goingBackLeadsToTheMenuBefore() =
        runTest {
            val journey = JourneyState(mapOf(ProjectId.BETTER_DRILLING to ProjectState(0)))
            val vm = viewModel(FakeSaveStore(saved = builtState().copy(journey = journey)))
            advanceUntilIdle()
            vm.dismissOverlay()

            fun shown() = vm.uiState.value.activeOverlay
            vm.openOverlay(ActiveOverlay.SETTINGS)
            vm.openOverlay(ActiveOverlay.CREW_LOG)
            assertTrue(stepBack(vm))
            assertEquals(ActiveOverlay.SETTINGS, shown())
            assertTrue(stepBack(vm))
            assertEquals(ActiveOverlay.NONE, shown())

            vm.openOverlay(ActiveOverlay.CREW_LOG)
            stepBack(vm)
            assertEquals("nothing was behind it", ActiveOverlay.NONE, shown())

            vm.navigation.selectPad(1)
            vm.navigation.selectTab(GameTab.RESEARCH, fromPad = 1)
            stepBack(vm)
            assertEquals(GameTab.FACTORY, vm.uiState.value.tab)
            assertEquals(1, vm.uiState.value.selectedPad)
            stepBack(vm)
            assertNull(vm.uiState.value.selectedPad)
        }

    @Test
    fun aPadInAClosedDistrictLeadsToThatDistrict() =
        runTest {
            val vm = viewModel(FakeSaveStore())
            advanceUntilIdle()
            vm.navigation.selectPad(4)
            assertNull(vm.uiState.value.selectedPad)
            assertEquals(DistrictId.EARTH_FOUNDRY_ROW, vm.uiState.value.selectedDistrict)
        }

    @Test
    fun anOutdatedSaveStartsFreshAndSaysSoOnlyOnce() =
        runTest {
            val store = FakeSaveStore().apply { loadResult = SaveLoadResult.Outdated }
            val vm = viewModel(store)
            advanceUntilIdle()
            assertEquals(SaveNotice.OUTDATED, vm.uiState.value.saveNotice)
            assertEquals(ActiveOverlay.SAVE_NOTICE, vm.uiState.value.activeOverlay)
            assertNotNull("the fresh game replaces the old file right away", store.saved)
            vm.dismissOverlay()
            assertNull(vm.uiState.value.saveNotice)
        }

    @Test
    fun aSaveFromANewerAppIsNeverWrittenOverOrSynced() =
        runTest {
            val store = FakeSaveStore().apply { loadResult = SaveLoadResult.FromNewerApp }
            val games = FakeGamesAdapter(signIn = GamesSignInState.SignedIn("Commander"))
            val vm = viewModel(store, games)
            advanceUntilIdle()
            assertEquals(SaveNotice.NEWER_ON_DEVICE, vm.uiState.value.saveNotice)
            vm.dismissOverlay()
            vm.dispatch(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
            vm.importSaveJson(SaveCodec.encode(builtState()))
            vm.syncCloudSave()
            vm.onLifecyclePaused()
            advanceUntilIdle()
            assertEquals(0, store.writes)
            assertNull(games.uploaded)
        }
}
