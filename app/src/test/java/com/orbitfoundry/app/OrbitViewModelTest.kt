package com.orbitfoundry.app

import androidx.lifecycle.SavedStateHandle
import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.ClockProvider
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.StatusMessage
import com.orbitfoundry.app.viewmodel.ZoomLevel
import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveStore
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DysonState
import com.orbitfoundry.sim.FtueStep
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.SaveCodec
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.sim.ThemeId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
    private class FakeSaveStore(var saved: GameState? = null) : SaveStore {
        override suspend fun load(): SaveLoadResult =
            saved?.let { SaveLoadResult.Loaded(it, recoveredFromBackup = false) } ?: SaveLoadResult.NotFound

        override suspend fun save(state: GameState): SaveWriteResult {
            saved = state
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
        var cloudState: GameState? = null
    ) : GamesServicesAdapter {
        var uploaded: GameState? = null

        override suspend fun signInSilently(): GamesSignInState = signIn

        override suspend fun uploadSnapshot(state: GameState): CloudSyncResult {
            uploaded = state
            return CloudSyncResult.Synced
        }

        override suspend fun downloadSnapshot(): CloudFetchResult =
            cloudState?.let { CloudFetchResult.Found(it) } ?: CloudFetchResult.Empty

        override suspend fun unlockAchievement(achievementKey: String) {
            // Recorded locally in fake tests.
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
    fun buildUpgradeDismantleAndFtueFlowWorkAndPersist() =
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
            assertEquals(FtueStep.BUILD_ORE_EXTRACTOR, vm.uiState.value.gameState.ftueStep)

            vm.dispatch(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
            advanceUntilIdle()
            assertEquals(FtueStep.BUILD_ALLOY_SMELTER, vm.uiState.value.gameState.ftueStep)
            assertNotNull(store.saved)

            val beforeOre = vm.uiState.value.gameState.bodies.getValue(BodyId.EARTH).stockpiles
            vm.dispatch(SimInputEvent.DismantleModule(BodyId.EARTH, 1))
            advanceUntilIdle()
            assertNull(vm.uiState.value.gameState.bodies.getValue(BodyId.EARTH).slots[1].moduleType)
            val afterOre = vm.uiState.value.gameState.bodies.getValue(BodyId.EARTH).stockpiles
            assertTrue(
                (afterOre[com.orbitfoundry.sim.ResourceType.ORE] ?: 0.0) >
                    (beforeOre[com.orbitfoundry.sim.ResourceType.ORE] ?: 0.0)
            )
            assertTrue(sound.played.contains(SoundCue.BUILD))
            assertTrue(haptics.performed.contains(HapticCue.CONFIRM))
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
            assertEquals(StatusMessage.ImportFailed, vm.uiState.value.statusMessage)
            vm.importSaveJson(exported)
            advanceUntilIdle()
            assertEquals(StatusMessage.SavedImported, vm.uiState.value.statusMessage)
            assertEquals(ThemeId.NASA_CERAMIC, vm.uiState.value.gameState.settings.themeId)

            vm.setZoomLevel(ZoomLevel.SOLAR_SYSTEM)
            assertEquals(ZoomLevel.SOLAR_SYSTEM, vm.uiState.value.zoomLevel)
        }

    @Test
    fun cloudConflictPromptsPickSaveAndResolvesChoice() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val local =
                SimulationEngine.createInitialState().copy(
                    dyson = DysonState(segmentsCompleted = 10, totalSegments = 100),
                    simTimeSec = 100.0
                )
            val cloud =
                SimulationEngine.createInitialState().copy(
                    dyson = DysonState(segmentsCompleted = 4, totalSegments = 100),
                    simTimeSec = 900.0
                )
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
            assertEquals(4, vm.uiState.value.gameState.dyson.segmentsCompleted)
            assertEquals(cloud, games.uploaded)
        }
}
