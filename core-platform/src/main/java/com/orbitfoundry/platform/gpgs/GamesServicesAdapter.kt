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

    data class Error(val reason: String) : CloudSyncResult
}

sealed interface CloudFetchResult {
    data class Found(val state: GameState) : CloudFetchResult

    data object Empty : CloudFetchResult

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
