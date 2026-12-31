package com.orbitfoundry.app

import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.CloudSession
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.platform.gpgs.CloudConflictState
import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.DysonState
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
                replaceGameState = { state -> ui.update { it.copy(gameState = state) } },
                persist = { saved.add(it) }
            )
    }

    private fun save(
        playedSec: Double,
        segments: Int
    ): GameState =
        SimulationEngine.createInitialState().copy(
            simTimeSec = playedSec,
            dyson = DysonState(segmentsCompleted = segments, totalSegments = 100)
        )

    @Test
    fun aSaveThatIsAheadInEverythingWinsWithoutAsking() =
        runTest {
            val cloud = save(playedSec = 900.0, segments = 9)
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
            val uploaded = save(playedSec = 500.0, segments = 10)
            val fixture = Fixture(save(5.0, 0), uploaded, save(900.0, 4))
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
            val live = save(playedSec = 600.0, segments = 12)
            val fixture = Fixture(live, save(500.0, 10), save(900.0, 4))
            fixture.session.syncOnLaunch()
            assertEquals(live, fixture.ui.value.conflictState?.localState)
            fixture.session.resolveConflict(useCloud = false)
            assertEquals(listOf(live), fixture.adapter.resolved)
        }

    @Test
    fun aPendingPerkChoiceLeavesNoOverlayOpenAfterTheConflict() =
        runTest {
            val cloud = save(playedSec = 900.0, segments = 4).copy(pendingFtlPerkChoice = true)
            val fixture = Fixture(save(500.0, 10), save(500.0, 10), cloud)
            fixture.session.syncOnLaunch()
            fixture.session.resolveConflict(useCloud = true)
            // The perk picker follows the game state by itself, and only while no other panel is open.
            assertEquals(ActiveOverlay.NONE, fixture.ui.value.activeOverlay)
            assertTrue(fixture.ui.value.gameState.pendingFtlPerkChoice)
        }

    @Test
    fun aConflictThatKeepsComingBackAsksInsteadOfLooping() =
        runTest {
            val cloud = save(playedSec = 900.0, segments = 9)
            val fixture = Fixture(save(100.0, 1), save(100.0, 1), cloud)
            repeat(3) {
                fixture.adapter.followUps.add(CloudConflictState("c$it", save(100.0, 1), save(950.0, 9)))
            }
            fixture.session.syncOnLaunch()
            assertEquals(ActiveOverlay.CLOUD_CONFLICT, fixture.ui.value.activeOverlay)
            assertEquals(1, fixture.adapter.resolved.size)
        }
}
