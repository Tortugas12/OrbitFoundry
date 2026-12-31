package com.orbitfoundry.app

import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.CloudSession
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.app.viewmodel.SaveNotice
import com.orbitfoundry.platform.gpgs.CloudConflictState
import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SimulationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Conflicts that Play Games reports between two uploaded snapshots. */
class CloudSessionTest {
    private class ConflictingAdapter(private val conflict: CloudConflictState) : GamesServicesAdapter {
        val resolved = mutableListOf<GameState>()
        val followUps = ArrayDeque<CloudConflictState>()

        override suspend fun signInSilently(): GamesSignInState = GamesSignInState.SignedIn("Pilot")

        override suspend fun uploadSnapshot(state: GameState): CloudSyncResult = CloudSyncResult.Conflict(conflict)

        override suspend fun downloadSnapshot(): CloudFetchResult = CloudFetchResult.ManualConflict(conflict)

        override suspend fun resolveManualConflict(
            conflictId: String?,
            useCloud: Boolean,
            chosenState: GameState
        ): CloudSyncResult {
            resolved.add(chosenState)
            return followUps.removeFirstOrNull()?.let { CloudSyncResult.Conflict(it) } ?: CloudSyncResult.Synced
        }

        override suspend fun unlockAchievement(achievementKey: String) = Unit
    }

    private class Fixture(
        live: GameState,
        uploaded: GameState,
        cloud: GameState
    ) {
        val adapter = ConflictingAdapter(CloudConflictState("c1", localState = uploaded, cloudState = cloud))
        val ui = MutableStateFlow(OrbitUiState(gameState = live, initialized = true))
        val saved = mutableListOf<GameState>()
        val session =
            CloudSession(
                gamesAdapter = adapter,
                uiState = ui,
                openOverlay = { overlay -> ui.update { it.copy(activeOverlay = overlay) } },
                showNotice = { notice -> ui.update { it.copy(saveNotice = notice) } },
                replaceGameState = { state -> ui.update { it.copy(gameState = state) } },
                persist = { saved.add(it) }
            )
    }

    private fun save(
        playedSec: Double,
        level: Int
    ): GameState {
        val state = SimulationEngine.createInitialState()
        val body = state.body(BodyId.EARTH)
        val pads = body.pads.map { if (it.index == 0) it.copy(level = level) else it }
        return state.copy(simTimeSec = playedSec).withBody(body.copy(pads = pads))
    }

    @Test
    fun aSaveThatIsAheadInEverythingWinsWithoutAsking() =
        runTest {
            val cloud = save(playedSec = 900.0, level = 9)
            val fixture = Fixture(save(100.0, 1), save(100.0, 1), cloud)
            fixture.session.syncOnLaunch()
            assertEquals(ActiveOverlay.NONE, fixture.ui.value.activeOverlay)
            assertEquals(cloud, fixture.ui.value.gameState)
            assertEquals(listOf(cloud), fixture.saved)
            assertEquals(listOf(cloud), fixture.adapter.resolved)
        }

    @Test
    fun keepingTheLocalSaveAfterAReinstallKeepsTheUploadedProgress() =
        runTest {
            val uploaded = save(playedSec = 500.0, level = 10)
            val fixture = Fixture(save(5.0, 1), uploaded, save(900.0, 4))
            fixture.session.syncOnLaunch()
            assertEquals(ActiveOverlay.CLOUD_CONFLICT, fixture.ui.value.activeOverlay)
            assertEquals(uploaded, fixture.ui.value.conflictState?.localState)

            fixture.session.resolveConflict(useCloud = false)
            assertEquals(uploaded, fixture.ui.value.gameState)
            assertEquals(listOf(uploaded), fixture.adapter.resolved)
        }

    @Test
    fun theDialogOffersTheRunningGameWhenItIsNewerThanTheUploadedCopy() =
        runTest {
            val live = save(playedSec = 600.0, level = 12)
            val fixture = Fixture(live, save(500.0, 10), save(900.0, 4))
            fixture.session.syncOnLaunch()
            assertEquals(live, fixture.ui.value.conflictState?.localState)
            fixture.session.resolveConflict(useCloud = false)
            assertEquals(listOf(live), fixture.adapter.resolved)
        }

    private class CloudWith(private val fetched: CloudFetchResult) : GamesServicesAdapter {
        val uploads = mutableListOf<GameState>()

        override suspend fun signInSilently(): GamesSignInState = GamesSignInState.SignedIn("Pilot")

        override suspend fun uploadSnapshot(state: GameState): CloudSyncResult {
            uploads.add(state)
            return CloudSyncResult.Synced
        }

        override suspend fun downloadSnapshot(): CloudFetchResult = fetched

        override suspend fun unlockAchievement(achievementKey: String) = Unit
    }

    private fun sessionWith(
        adapter: GamesServicesAdapter,
        ui: MutableStateFlow<OrbitUiState>
    ) = CloudSession(
        gamesAdapter = adapter,
        uiState = ui,
        openOverlay = {},
        showNotice = { notice -> ui.update { it.copy(saveNotice = notice) } },
        replaceGameState = { error("the running game must stay") },
        persist = { error("nothing new to write") }
    )

    @Test
    fun anOutdatedCloudSaveIsReplacedByTheRunningGame() =
        runTest {
            val live = save(playedSec = 10.0, level = 1)
            val adapter = CloudWith(CloudFetchResult.Outdated)
            val ui = MutableStateFlow(OrbitUiState(gameState = live, initialized = true))
            sessionWith(adapter, ui).syncOnLaunch()
            assertEquals(listOf(live), adapter.uploads)
            assertEquals(null, ui.value.saveNotice)
        }

    @Test
    fun aNewerCloudSaveIsLeftAloneAndThePlayerIsTold() =
        runTest {
            val adapter = CloudWith(CloudFetchResult.FromNewerApp)
            val ui = MutableStateFlow(OrbitUiState(gameState = save(10.0, 1), initialized = true))
            sessionWith(adapter, ui).syncOnLaunch()
            assertTrue(adapter.uploads.isEmpty())
            assertEquals(SaveNotice.NEWER_IN_CLOUD, ui.value.saveNotice)
        }

    @Test
    fun aConflictThatKeepsComingBackAsksInsteadOfLooping() =
        runTest {
            val cloud = save(playedSec = 900.0, level = 9)
            val fixture = Fixture(save(100.0, 1), save(100.0, 1), cloud)
            repeat(3) {
                fixture.adapter.followUps.add(CloudConflictState("c$it", save(100.0, 1), save(950.0, 9)))
            }
            fixture.session.syncOnLaunch()
            assertEquals(ActiveOverlay.CLOUD_CONFLICT, fixture.ui.value.activeOverlay)
            assertEquals(1, fixture.adapter.resolved.size)
        }
}
