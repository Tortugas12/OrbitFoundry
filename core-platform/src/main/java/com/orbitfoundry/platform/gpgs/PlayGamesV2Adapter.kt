package com.orbitfoundry.platform.gpgs

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.games.AuthenticationResult
import com.google.android.gms.games.GamesClientStatusCodes
import com.google.android.gms.games.GamesSignInClient
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.PlayGamesSdk
import com.google.android.gms.games.SnapshotsClient
import com.google.android.gms.games.snapshot.Snapshot
import com.google.android.gms.games.snapshot.SnapshotMetadataChange
import com.google.android.gms.tasks.Task
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SaveCodec
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.nio.charset.StandardCharsets
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class PlayGamesV2Adapter(
    private val activityProvider: () -> Activity?,
    private val achievementIds: Map<String, String>
) : GamesServicesAdapter {
    private var pendingConflict: SnapshotsClient.SnapshotConflict? = null

    override suspend fun signInSilently(): GamesSignInState = authenticate { it.isAuthenticated }

    override suspend fun signInInteractively(): GamesSignInState {
        val silent = signInSilently()
        return if (silent is GamesSignInState.SignedIn) silent else authenticate { it.signIn() }
    }

    private suspend fun authenticate(request: (GamesSignInClient) -> Task<AuthenticationResult>): GamesSignInState {
        val activity = activityProvider() ?: return GamesSignInState.Unavailable
        return try {
            val authResult = awaitTask(request(PlayGames.getGamesSignInClient(activity)))
            if (authResult.isAuthenticated) {
                val player = awaitTask(PlayGames.getPlayersClient(activity).currentPlayer)
                GamesSignInState.SignedIn(player.displayName)
            } else {
                GamesSignInState.Unavailable
            }
        } catch (apiEx: ApiException) {
            Log.w(TAG, "Sign-in failed (API)", apiEx)
            GamesSignInState.Unavailable
        } catch (stateEx: IllegalStateException) {
            Log.w(TAG, "Sign-in failed (state)", stateEx)
            GamesSignInState.Unavailable
        } catch (secEx: SecurityException) {
            Log.w(TAG, "Sign-in failed (security)", secEx)
            GamesSignInState.Unavailable
        } catch (ioEx: IOException) {
            Log.w(TAG, "Sign-in failed (task)", ioEx)
            GamesSignInState.Unavailable
        }
    }

    override suspend fun uploadSnapshot(state: GameState): CloudSyncResult {
        val activity = activityProvider() ?: return CloudSyncResult.Error("No active activity")
        return try {
            val client = PlayGames.getSnapshotsClient(activity)
            val dataOrConflict =
                awaitTask(
                    client.open(SNAPSHOT_NAME, true, SnapshotsClient.RESOLUTION_POLICY_MANUAL)
                )
            if (dataOrConflict.isConflict) {
                val conflict = dataOrConflict.conflict
                return settleConflict(activity, conflict, state)
            }
            val snapshot =
                dataOrConflict.data
                    ?: return CloudSyncResult.Error("Snapshot open returned empty data")
            val stored = SnapshotConflictMapper.mapOpenOutcome(SnapshotOpenOutcome.Clean(readPayload(snapshot)))
            if (stored == CloudFetchResult.FromNewerApp) {
                awaitTask(client.discardAndClose(snapshot))
                CloudSyncResult.NewerSaveInCloud
            } else {
                commitSnapshot(client, snapshot, state)
            }
        } catch (apiEx: ApiException) {
            CloudSyncResult.Error(apiEx.message ?: "Play Games API failure")
        } catch (ioEx: IOException) {
            CloudSyncResult.Error(ioEx.message ?: "Snapshot write I/O error")
        } catch (stateEx: IllegalStateException) {
            CloudSyncResult.Error(stateEx.message ?: "Play Games state error")
        } catch (secEx: SecurityException) {
            CloudSyncResult.Error(secEx.message ?: "Play Games permission error")
        }
    }

    override suspend fun downloadSnapshot(): CloudFetchResult {
        val activity = activityProvider() ?: return CloudFetchResult.Error("No active activity")
        return try {
            val client = PlayGames.getSnapshotsClient(activity)
            val dataOrConflict =
                awaitTask(
                    client.open(SNAPSHOT_NAME, false, SnapshotsClient.RESOLUTION_POLICY_MANUAL)
                )
            if (dataOrConflict.isConflict) {
                val conflict = dataOrConflict.conflict
                return mapAndStoreConflict(conflict)
            }
            val snapshot = dataOrConflict.data ?: return CloudFetchResult.Empty
            val payload = readPayload(snapshot)
            awaitTask(client.discardAndClose(snapshot))
            SnapshotConflictMapper.mapOpenOutcome(SnapshotOpenOutcome.Clean(payload))
        } catch (apiEx: ApiException) {
            describeFetchFailure(apiEx)
        } catch (ioEx: IOException) {
            CloudFetchResult.Error(ioEx.message ?: "Snapshot read I/O error")
        } catch (stateEx: IllegalStateException) {
            CloudFetchResult.Error(stateEx.message ?: "Play Games state error")
        } catch (secEx: SecurityException) {
            CloudFetchResult.Error(secEx.message ?: "Play Games permission error")
        }
    }

    override suspend fun resolveManualConflict(
        conflictId: String?,
        useCloud: Boolean,
        chosenState: GameState
    ): CloudSyncResult {
        val activeConflict = matchingPendingConflict(conflictId)
        val activity = activityProvider()
        if (activeConflict == null || activity == null || conflictId == null) {
            pendingConflict = null
            return uploadSnapshot(chosenState)
        }
        return executeConflictResolution(activity, activeConflict, conflictId, useCloud, chosenState)
    }

    private fun matchingPendingConflict(conflictId: String?): SnapshotsClient.SnapshotConflict? {
        val active = pendingConflict ?: return null
        return if (conflictId != null && active.conflictId == conflictId) active else null
    }

    private suspend fun executeConflictResolution(
        activity: Activity,
        activeConflict: SnapshotsClient.SnapshotConflict,
        conflictId: String,
        useCloud: Boolean,
        chosenState: GameState
    ): CloudSyncResult =
        try {
            val client = PlayGames.getSnapshotsClient(activity)
            val baseSnapshot = if (useCloud) activeConflict.snapshot else activeConflict.conflictingSnapshot
            val bytes = SaveCodec.encode(chosenState).toByteArray(StandardCharsets.UTF_8)
            baseSnapshot.snapshotContents.writeBytes(bytes)
            val resolved = awaitTask(client.resolveConflict(conflictId, baseSnapshot))
            pendingConflict = null
            val resolvedSnapshot = resolved.data
            when {
                // More than two devices can diverge, so settling one conflict can uncover the next.
                resolved.isConflict -> settleConflict(activity, resolved.conflict, chosenState)
                resolvedSnapshot != null -> commitSnapshot(client, resolvedSnapshot, chosenState)
                else -> CloudSyncResult.Synced
            }
        } catch (apiEx: ApiException) {
            pendingConflict = null
            CloudSyncResult.Error(apiEx.message ?: "Conflict resolution API failure")
        } catch (ioEx: IOException) {
            pendingConflict = null
            CloudSyncResult.Error(ioEx.message ?: "Conflict resolution I/O error")
        } catch (stateEx: IllegalStateException) {
            pendingConflict = null
            CloudSyncResult.Error(stateEx.message ?: "Conflict resolution state error")
        } catch (secEx: SecurityException) {
            pendingConflict = null
            CloudSyncResult.Error(secEx.message ?: "Conflict resolution permission error")
        }

    /** Asks the player only when two saves of this version really disagree. */
    private suspend fun settleConflict(
        activity: Activity,
        conflict: SnapshotsClient.SnapshotConflict?,
        state: GameState
    ): CloudSyncResult {
        val mapped = mapAndStoreConflict(conflict)
        val found = (mapped as? CloudFetchResult.Found)?.state
        val mayReplace =
            mapped == CloudFetchResult.Outdated || (found != null && resolveConflict(state, found).keepsLocal())
        return when {
            conflict != null && mayReplace ->
                executeConflictResolution(activity, conflict, conflict.conflictId, useCloud = true, chosenState = state)
            conflict != null && found != null ->
                CloudSyncResult.Conflict(
                    CloudConflictState(conflict.conflictId, localState = state, cloudState = found)
                )
            mapped is CloudFetchResult.ManualConflict -> CloudSyncResult.Conflict(mapped.conflict)
            mapped == CloudFetchResult.FromNewerApp -> CloudSyncResult.NewerSaveInCloud
            mapped is CloudFetchResult.Error -> CloudSyncResult.Error(mapped.reason)
            else -> CloudSyncResult.Error("Unexpected conflict state during upload")
        }
    }

    private fun ConflictResolution.keepsLocal(): Boolean = this is ConflictResolution.AutoMerged && !cloudDominated

    private fun mapAndStoreConflict(conflict: SnapshotsClient.SnapshotConflict?): CloudFetchResult {
        if (conflict == null) {
            return CloudFetchResult.Error("Conflict reported without snapshot payload")
        }
        pendingConflict = conflict
        val outcome =
            SnapshotOpenOutcome.Conflict(
                conflictId = conflict.conflictId,
                serverPayload = readPayload(conflict.snapshot),
                conflictingPayload = readPayload(conflict.conflictingSnapshot)
            )
        return SnapshotConflictMapper.mapOpenOutcome(outcome)
    }

    private fun readPayload(snapshot: Snapshot): SnapshotPayload =
        SnapshotPayload(
            bytes = snapshot.snapshotContents.readFully(),
            description = snapshot.metadata.description.orEmpty(),
            lastModifiedEpochMs = snapshot.metadata.lastModifiedTimestamp
        )

    private suspend fun commitSnapshot(
        client: SnapshotsClient,
        snapshot: Snapshot,
        state: GameState
    ): CloudSyncResult {
        val bytes = SaveCodec.encode(state).toByteArray(StandardCharsets.UTF_8)
        snapshot.snapshotContents.writeBytes(bytes)
        val change =
            SnapshotMetadataChange.Builder()
                .setDescription("Orbit Foundry (${state.universe.name})")
                .setPlayedTimeMillis((state.simTimeSec * MILLIS_PER_SECOND).toLong())
                .build()
        awaitTask(client.commitAndClose(snapshot, change))
        return CloudSyncResult.Synced
    }

    /** Opening without createIfNotFound reports "no cloud save yet" as an API error. */
    private fun describeFetchFailure(apiEx: ApiException): CloudFetchResult =
        if (apiEx.statusCode == GamesClientStatusCodes.SNAPSHOT_NOT_FOUND) {
            CloudFetchResult.Empty
        } else {
            CloudFetchResult.Error(apiEx.message ?: "Play Games fetch failed")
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

    /** Failures other than [ApiException] are wrapped as [IOException] so callers can handle every task failure. */
    private suspend fun <T> awaitTask(task: Task<T>): T =
        suspendCancellableCoroutine { continuation ->
            task.addOnSuccessListener { result ->
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }
            task.addOnFailureListener { error ->
                if (continuation.isActive) {
                    val known = error is ApiException || error is SecurityException
                    continuation.resumeWithException(if (known) error else IOException("Play Games task failed", error))
                }
            }
            task.addOnCanceledListener {
                if (continuation.isActive) {
                    continuation.resumeWithException(IOException("Play Games task canceled"))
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
        PlayGamesSdk.initialize(context.applicationContext)
        return PlayGamesV2Adapter(
            activityProvider = activityProvider,
            achievementIds = achievementIds.filterValues { it.isNotBlank() }
        )
    }
}
