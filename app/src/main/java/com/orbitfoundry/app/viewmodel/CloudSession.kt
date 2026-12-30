package com.orbitfoundry.app.viewmodel

import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.ConflictResolution
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.GameState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Play Games sign-in and cloud-save flow. The game keeps running during every network call, so the live state is
 * always read again afterwards and is only replaced when the cloud save wins.
 */
internal class CloudSession(
    private val gamesAdapter: GamesServicesAdapter,
    private val uiState: MutableStateFlow<OrbitUiState>,
    private val openOverlay: (ActiveOverlay) -> Unit,
    private val replaceGameState: (GameState) -> Unit,
    private val persist: (GameState) -> Unit
) {
    suspend fun syncOnLaunch() {
        val signIn = gamesAdapter.signInSilently()
        uiState.update { it.copy(signInState = signIn) }
        if (signIn is GamesSignInState.SignedIn) sync(announceFailure = false)
    }

    suspend fun syncOnRequest() {
        val signIn = gamesAdapter.signInInteractively()
        uiState.update { it.copy(signInState = signIn) }
        when (signIn) {
            GamesSignInState.LocalOnly -> showStatus(StatusMessage.CloudLocalOnly)
            GamesSignInState.Unavailable -> showStatus(StatusMessage.CloudSyncFailed)
            is GamesSignInState.SignedIn -> sync(announceFailure = true)
        }
    }

    suspend fun resolveConflict(useCloud: Boolean) {
        val current = uiState.value
        val cloudChoice = current.conflictCloudState?.takeIf { useCloud }
        val chosen = cloudChoice ?: current.gameState
        // The offline summary describes the local save, so it only makes sense if that one is kept.
        val summary = if (cloudChoice == null) current.offlineSummary else null
        if (cloudChoice != null) replaceGameState(cloudChoice)
        uiState.update { it.copy(conflictCloudState = null, offlineSummary = summary) }
        openOverlay(if (summary != null) ActiveOverlay.OFFLINE_SUMMARY else ActiveOverlay.NONE)
        persist(chosen)
        showStatus(upload(chosen))
    }

    private suspend fun sync(announceFailure: Boolean) {
        // Covers achievements earned offline or before the player signed in; unlocking twice is harmless.
        for (id in uiState.value.gameState.achievements.unlockedIds) {
            gamesAdapter.unlockAchievement(id)
        }
        when (val fetch = gamesAdapter.downloadSnapshot()) {
            is CloudFetchResult.Found ->
                applyResolution(gamesAdapter.resolveConflict(uiState.value.gameState, fetch.state))
            CloudFetchResult.Empty -> showStatus(upload(uiState.value.gameState))
            CloudFetchResult.LocalOnlySkipped -> showStatus(StatusMessage.CloudLocalOnly)
            // Never upload after a failed read: the cloud may hold a newer save that could not be fetched.
            is CloudFetchResult.Error -> if (announceFailure) showStatus(StatusMessage.CloudSyncFailed)
        }
    }

    private suspend fun applyResolution(resolution: ConflictResolution) {
        when (resolution) {
            is ConflictResolution.AutoMerged ->
                if (resolution.cloudDominated) {
                    replaceGameState(resolution.winner)
                    persist(resolution.winner)
                    showStatus(StatusMessage.CloudSynced)
                } else {
                    showStatus(upload(resolution.winner))
                }
            is ConflictResolution.NeedsUserPick -> {
                uiState.update { it.copy(conflictCloudState = resolution.cloud) }
                openOverlay(ActiveOverlay.CLOUD_CONFLICT)
            }
        }
    }

    private suspend fun upload(state: GameState): StatusMessage =
        when (gamesAdapter.uploadSnapshot(state)) {
            CloudSyncResult.Synced -> StatusMessage.CloudSynced
            CloudSyncResult.LocalOnlySkipped -> StatusMessage.CloudLocalOnly
            is CloudSyncResult.Error -> StatusMessage.CloudSyncFailed
        }

    private fun showStatus(message: StatusMessage) {
        uiState.update { it.copy(statusMessage = message) }
    }
}
