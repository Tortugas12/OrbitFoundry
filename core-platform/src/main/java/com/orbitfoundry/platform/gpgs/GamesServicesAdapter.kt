package com.orbitfoundry.platform.gpgs

import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SaveCodec
import com.orbitfoundry.sim.SaveDominance

sealed interface GamesSignInState {
    data class SignedIn(val playerName: String) : GamesSignInState

    data object LocalOnly : GamesSignInState

    data object Unavailable : GamesSignInState
}

sealed interface CloudSyncResult {
    data object Synced : CloudSyncResult

    data object LocalOnlySkipped : CloudSyncResult

    data class Conflict(val conflict: CloudConflictState) : CloudSyncResult

    data object NewerSaveInCloud : CloudSyncResult

    data class Error(val reason: String) : CloudSyncResult
}

data class CloudConflictState(
    val conflictId: String?,
    val localState: GameState,
    val cloudState: GameState,
    val localLabel: String = "",
    val cloudLabel: String = "",
    val localTimestampMs: Long = 0L,
    val cloudTimestampMs: Long = 0L
)

sealed interface CloudFetchResult {
    data class Found(val state: GameState) : CloudFetchResult

    data class ManualConflict(val conflict: CloudConflictState) : CloudFetchResult

    data object Empty : CloudFetchResult

    /** From before the version 3 rebuild. It may be replaced. */
    data object Outdated : CloudFetchResult

    /** From a newer app. It must not be replaced. */
    data object FromNewerApp : CloudFetchResult

    data object LocalOnlySkipped : CloudFetchResult

    data class Error(val reason: String) : CloudFetchResult
}

sealed interface ConflictResolution {
    data class AutoMerged(val winner: GameState, val cloudDominated: Boolean) : ConflictResolution

    data class NeedsUserPick(val local: GameState, val cloud: GameState) : ConflictResolution
}

interface GamesServicesAdapter {
    suspend fun signInSilently(): GamesSignInState

    /** Player-initiated sign-in; may show the Play Games prompt. */
    suspend fun signInInteractively(): GamesSignInState = signInSilently()

    suspend fun uploadSnapshot(state: GameState): CloudSyncResult

    suspend fun downloadSnapshot(): CloudFetchResult

    /** Resolves a manual GPGS snapshot conflict by committing the player's chosen save. */
    suspend fun resolveManualConflict(
        conflictId: String?,
        useCloud: Boolean,
        chosenState: GameState
    ): CloudSyncResult = uploadSnapshot(chosenState)

    suspend fun unlockAchievement(achievementKey: String)

    fun resolveConflict(
        local: GameState,
        cloud: GameState
    ): ConflictResolution =
        when (SaveCodec.compareDominance(local, cloud)) {
            SaveDominance.LOCAL_DOMINATES, SaveDominance.EQUAL ->
                ConflictResolution.AutoMerged(winner = local, cloudDominated = false)
            SaveDominance.CLOUD_DOMINATES ->
                ConflictResolution.AutoMerged(winner = cloud, cloudDominated = true)
            SaveDominance.CONFLICT ->
                ConflictResolution.NeedsUserPick(local = local, cloud = cloud)
        }
}
