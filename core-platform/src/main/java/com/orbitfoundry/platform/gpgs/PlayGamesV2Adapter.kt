package com.orbitfoundry.platform.gpgs

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.SnapshotsClient
import com.google.android.gms.games.snapshot.SnapshotMetadataChange
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SaveCodec
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.nio.charset.StandardCharsets
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class PlayGamesV2Adapter(
    private val activityProvider: () -> Activity?,
    private val achievementIds: Map<String, String>
) : GamesServicesAdapter {
    override suspend fun signInSilently(): GamesSignInState {
        val activity = activityProvider() ?: return GamesSignInState.Unavailable
        return try {
            val authResult = awaitTask(PlayGames.getGamesSignInClient(activity).isAuthenticated)
            if (authResult.isAuthenticated) {
                val player = awaitTask(PlayGames.getPlayersClient(activity).currentPlayer)
                GamesSignInState.SignedIn(player.displayName)
            } else {
                GamesSignInState.Unavailable
            }
        } catch (apiEx: ApiException) {
            Log.w(TAG, "Silent sign-in failed (API)", apiEx)
            GamesSignInState.Unavailable
        } catch (stateEx: IllegalStateException) {
            Log.w(TAG, "Silent sign-in failed (state)", stateEx)
            GamesSignInState.Unavailable
        } catch (secEx: SecurityException) {
            Log.w(TAG, "Silent sign-in failed (security)", secEx)
            GamesSignInState.Unavailable
        }
    }

    override suspend fun uploadSnapshot(state: GameState): CloudSyncResult {
        val activity = activityProvider() ?: return CloudSyncResult.Error("No active activity")
        return try {
            val client = PlayGames.getSnapshotsClient(activity)
            val dataOrConflict =
                awaitTask(
                    client.open(SNAPSHOT_NAME, true, SnapshotsClient.RESOLUTION_POLICY_MOST_RECENTLY_MODIFIED)
                )
            val snapshot =
                dataOrConflict.data
                    ?: return CloudSyncResult.Error("Snapshot open returned empty data")
            val bytes = SaveCodec.encode(state).toByteArray(StandardCharsets.UTF_8)
            snapshot.snapshotContents.writeBytes(bytes)
            val change =
                SnapshotMetadataChange.Builder()
                    .setDescription("Orbit Foundry v1 (${state.currentSystem.name})")
                    .setPlayedTimeMillis((state.simTimeSec * MILLIS_PER_SECOND).toLong())
                    .build()
            awaitTask(client.commitAndClose(snapshot, change))
            CloudSyncResult.Synced
        } catch (apiEx: ApiException) {
            CloudSyncResult.Error(apiEx.message ?: "Play Games API failure")
        } catch (ioEx: IOException) {
            CloudSyncResult.Error(ioEx.message ?: "Snapshot write I/O error")
        } catch (stateEx: IllegalStateException) {
            CloudSyncResult.Error(stateEx.message ?: "Play Games state error")
        }
    }

    override suspend fun downloadSnapshot(): CloudFetchResult {
        val activity = activityProvider() ?: return CloudFetchResult.Error("No active activity")
        return try {
            val client = PlayGames.getSnapshotsClient(activity)
            val dataOrConflict =
                awaitTask(
                    client.open(SNAPSHOT_NAME, false, SnapshotsClient.RESOLUTION_POLICY_MOST_RECENTLY_MODIFIED)
                )
            val snapshot = dataOrConflict.data ?: return CloudFetchResult.Empty
            val bytes = snapshot.snapshotContents.readFully()
            val decoded = SaveCodec.decode(bytes.toString(StandardCharsets.UTF_8))
            CloudFetchResult.Found(decoded)
        } catch (apiEx: ApiException) {
            CloudFetchResult.Error(apiEx.message ?: "Play Games fetch failed")
        } catch (ioEx: IOException) {
            CloudFetchResult.Error(ioEx.message ?: "Snapshot read I/O error")
        } catch (serEx: SerializationException) {
            CloudFetchResult.Error(serEx.message ?: "Snapshot JSON invalid")
        } catch (stateEx: IllegalStateException) {
            CloudFetchResult.Error(stateEx.message ?: "Play Games state error")
        }
    }

    override suspend fun unlockAchievement(achievementKey: String) {
        val activity = activityProvider() ?: return
        val remoteId = achievementIds[achievementKey] ?: return
        try {
            PlayGames.getAchievementsClient(activity).unlock(remoteId)
        } catch (stateEx: IllegalStateException) {
            Log.w(TAG, "Achievement unlock skipped (state)", stateEx)
        } catch (secEx: SecurityException) {
            Log.w(TAG, "Achievement unlock skipped (security)", secEx)
        }
    }

    private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T =
        suspendCancellableCoroutine { continuation ->
            task.addOnSuccessListener { result ->
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }
            task.addOnFailureListener { error ->
                if (continuation.isActive) {
                    continuation.resumeWithException(error)
                }
            }
            task.addOnCanceledListener {
                if (continuation.isActive) {
                    continuation.cancel()
                }
            }
        }

    companion object {
        const val SNAPSHOT_NAME = "orbit_foundry_v1_primary"
        private const val TAG = "PlayGamesV2Adapter"
        private const val MILLIS_PER_SECOND = 1000.0
    }
}

object GamesAdapterFactory {
    fun create(
        context: Context,
        configuredAppId: String,
        activityProvider: () -> Activity?,
        achievementIds: Map<String, String> = emptyMap()
    ): GamesServicesAdapter {
        if (configuredAppId.isBlank() || context.packageName.isBlank()) {
            return LocalOnlyGamesAdapter()
        }
        return PlayGamesV2Adapter(
            activityProvider = activityProvider,
            achievementIds = achievementIds
        )
    }
}
