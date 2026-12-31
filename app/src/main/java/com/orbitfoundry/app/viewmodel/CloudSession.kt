package com.orbitfoundry.app.viewmodel

import com.orbitfoundry.platform.gpgs.CloudConflictState
import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.ConflictResolution
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SaveCodec
import com.orbitfoundry.sim.SaveDominance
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
    private val showNotice: (SaveNotice) -> Unit,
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
            GamesSignInState.LocalOnly -> showStatus(StatusMessage.CLOUD_LOCAL_ONLY)
            GamesSignInState.Unavailable -> showStatus(StatusMessage.CLOUD_SYNC_FAILED)
            is GamesSignInState.SignedIn -> sync(announceFailure = true)
        }
    }

    suspend fun resolveConflict(useCloud: Boolean) {
        val current = uiState.value
        val activeConflict = current.conflictState
        val cloudChoice = activeConflict?.cloudState?.takeIf { useCloud }
        val chosen = cloudChoice ?: furthestLocal(activeConflict)
        // The offline summary describes the running game, so it only makes sense if that one is kept.
        val summary = current.offlineSummary.takeIf { chosen === current.gameState }
        if (chosen !== current.gameState) replaceGameState(chosen)
        uiState.update { it.copy(conflictState = null, offlineSummary = summary) }
        openOverlay(if (summary != null) ActiveOverlay.OFFLINE_SUMMARY else ActiveOverlay.NONE)
        persist(chosen)
        val syncOutcome = gamesAdapter.resolveManualConflict(activeConflict?.conflictId, useCloud, chosen)
        handleSyncOutcome(syncOutcome)
    }

    private suspend fun sync(announceFailure: Boolean) {
        // Covers achievements earned offline or before the player signed in; unlocking twice is harmless.
        for (id in uiState.value.gameState.achievements.unlockedIds) {
            gamesAdapter.unlockAchievement(id)
        }
        when (val fetch = gamesAdapter.downloadSnapshot()) {
            is CloudFetchResult.Found ->
                applyResolution(gamesAdapter.resolveConflict(uiState.value.gameState, fetch.state))
            is CloudFetchResult.ManualConflict -> reconcile(fetch.conflict)
            // A save from before the rebuild can't be continued, so ours takes its place.
            CloudFetchResult.Empty, CloudFetchResult.Outdated ->
                handleSyncOutcome(gamesAdapter.uploadSnapshot(uiState.value.gameState))
            CloudFetchResult.FromNewerApp -> showNotice(SaveNotice.NEWER_IN_CLOUD)
            CloudFetchResult.LocalOnlySkipped -> showStatus(StatusMessage.CLOUD_LOCAL_ONLY)
            // Never upload after a failed read: the cloud may hold a newer save that could not be fetched.
            is CloudFetchResult.Error -> if (announceFailure) showStatus(StatusMessage.CLOUD_SYNC_FAILED)
        }
    }

    private suspend fun applyResolution(resolution: ConflictResolution) {
        when (resolution) {
            is ConflictResolution.AutoMerged ->
                if (resolution.cloudDominated) {
                    replaceGameState(resolution.winner)
                    persist(resolution.winner)
                    showStatus(StatusMessage.CLOUD_SYNCED)
                } else {
                    handleSyncOutcome(gamesAdapter.uploadSnapshot(resolution.winner))
                }
            is ConflictResolution.NeedsUserPick ->
                askPlayer(
                    CloudConflictState(
                        conflictId = null,
                        localState = resolution.local,
                        cloudState = resolution.cloud
                    )
                )
        }
    }

    /** Settles a Play Games conflict without asking when one save is ahead in everything, and asks otherwise. */
    private suspend fun reconcile(conflict: CloudConflictState) {
        val local = furthestLocal(conflict)
        when (val resolution = gamesAdapter.resolveConflict(local, conflict.cloudState)) {
            is ConflictResolution.AutoMerged -> {
                val winner = resolution.winner
                if (winner !== uiState.value.gameState) replaceGameState(winner)
                persist(winner)
                val outcome =
                    gamesAdapter.resolveManualConflict(conflict.conflictId, resolution.cloudDominated, winner)
                // Ask about a follow-up conflict, so that a conflict the server keeps reporting cannot loop here.
                if (outcome is CloudSyncResult.Conflict) askPlayer(outcome.conflict) else handleSyncOutcome(outcome)
            }
            is ConflictResolution.NeedsUserPick -> askPlayer(conflict.copy(localState = local))
        }
    }

    /**
     * The running game, unless the copy this device uploaded earlier is ahead of it in everything, as it is after a
     * reinstall. Keeping the local save must never throw that copy away for a fresh game.
     */
    private fun furthestLocal(conflict: CloudConflictState?): GameState {
        val live = uiState.value.gameState
        val uploaded = conflict?.localState ?: return live
        val uploadedIsAhead = SaveCodec.compareDominance(uploaded, live) == SaveDominance.LOCAL_DOMINATES
        return if (uploadedIsAhead) uploaded else live
    }

    private fun askPlayer(conflict: CloudConflictState) {
        uiState.update { it.copy(conflictState = conflict) }
        openOverlay(ActiveOverlay.CLOUD_CONFLICT)
    }

    private suspend fun handleSyncOutcome(result: CloudSyncResult) {
        when (result) {
            CloudSyncResult.Synced -> showStatus(StatusMessage.CLOUD_SYNCED)
            CloudSyncResult.LocalOnlySkipped -> showStatus(StatusMessage.CLOUD_LOCAL_ONLY)
            is CloudSyncResult.Conflict -> reconcile(result.conflict)
            CloudSyncResult.NewerSaveInCloud -> showNotice(SaveNotice.NEWER_IN_CLOUD)
            is CloudSyncResult.Error -> showStatus(StatusMessage.CLOUD_SYNC_FAILED)
        }
    }

    private fun showStatus(message: StatusMessage) {
        uiState.update { it.copy(statusMessage = message) }
    }
}
