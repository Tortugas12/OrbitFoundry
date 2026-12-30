package com.orbitfoundry.platform.gpgs

import com.orbitfoundry.sim.GameState

class LocalOnlyGamesAdapter : GamesServicesAdapter {
    override suspend fun signInSilently(): GamesSignInState = GamesSignInState.LocalOnly

    override suspend fun uploadSnapshot(state: GameState): CloudSyncResult = CloudSyncResult.LocalOnlySkipped

    override suspend fun downloadSnapshot(): CloudFetchResult = CloudFetchResult.LocalOnlySkipped

    override suspend fun unlockAchievement(achievementKey: String) {
        // Local-only mode records achievements strictly in the local save state.
    }
}
