package com.orbitfoundry.platform

import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.platform.gpgs.SnapshotConflictMapper
import com.orbitfoundry.platform.gpgs.SnapshotOpenOutcome
import com.orbitfoundry.platform.gpgs.SnapshotPayload
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SaveCodec
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.sim.TechId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class PlayGamesConflictResolutionTest {
    @Test
    fun cleanOpenReturnsFoundState() {
        val state = SimulationEngine.createInitialState(seed = 12L).copy(simTimeSec = 360.0)
        val payload = SnapshotPayload(SaveCodec.encode(state).toByteArray(StandardCharsets.UTF_8), "Device A", 1_000L)
        val result = SnapshotConflictMapper.mapOpenOutcome(SnapshotOpenOutcome.Clean(payload))
        assertTrue(result is CloudFetchResult.Found)
        assertEquals(360.0, (result as CloudFetchResult.Found).state.simTimeSec, 1e-6)
    }

    @Test
    fun divergentConflictSurfacesManualConflictWithBothSnapshots() {
        val local =
            SimulationEngine.createInitialState(seed = 1L).copy(
                simTimeSec = 900.0,
                knowledge = setOf(TechId.ROCKETRY)
            )
        val cloud =
            SimulationEngine.createInitialState(seed = 1L).copy(
                simTimeSec = 600.0,
                bodies =
                    SimulationEngine.createInitialState(seed = 1L).bodies.mapValues { (id, body) ->
                        if (id == BodyId.MOON) body.copy(unlocked = true) else body
                    }
            )
        val outcome =
            SnapshotOpenOutcome.Conflict(
                conflictId = "conflict_42",
                serverPayload =
                    SnapshotPayload(
                        bytes = SaveCodec.encode(cloud).toByteArray(StandardCharsets.UTF_8),
                        description = "Tablet",
                        lastModifiedEpochMs = 2_000L
                    ),
                conflictingPayload =
                    SnapshotPayload(
                        bytes = SaveCodec.encode(local).toByteArray(StandardCharsets.UTF_8),
                        description = "Phone",
                        lastModifiedEpochMs = 2_500L
                    )
            )
        val result = SnapshotConflictMapper.mapOpenOutcome(outcome)
        assertTrue("Expected ManualConflict but got $result", result is CloudFetchResult.ManualConflict)
        val conflict = (result as CloudFetchResult.ManualConflict).conflict
        assertEquals("conflict_42", conflict.conflictId)
        assertEquals("Phone", conflict.localLabel)
        assertEquals("Tablet", conflict.cloudLabel)
        assertEquals(setOf(TechId.ROCKETRY), conflict.localState.knowledge)
        assertTrue(conflict.cloudState.bodies.getValue(BodyId.MOON).unlocked)
    }

    @Test
    fun malformedCloudPayloadFallsBackCleanly() {
        val valid = SimulationEngine.createInitialState(seed = 9L).copy(simTimeSec = 120.0)
        val validPayload = SnapshotPayload(SaveCodec.encode(valid).toByteArray(StandardCharsets.UTF_8))
        val corruptPayload = SnapshotPayload("{not-valid-json".toByteArray(StandardCharsets.UTF_8))

        val singleCorrupt = SnapshotConflictMapper.mapOpenOutcome(SnapshotOpenOutcome.Clean(corruptPayload))
        assertTrue(singleCorrupt is CloudFetchResult.Error)

        val oneValidConflict =
            SnapshotConflictMapper.mapOpenOutcome(
                SnapshotOpenOutcome.Conflict(
                    conflictId = "conflict_corrupt",
                    serverPayload = corruptPayload,
                    conflictingPayload = validPayload
                )
            )
        assertTrue("Valid side should be recovered", oneValidConflict is CloudFetchResult.Found)
        assertEquals(120.0, (oneValidConflict as CloudFetchResult.Found).state.simTimeSec, 1e-6)

        val bothCorrupt =
            SnapshotConflictMapper.mapOpenOutcome(
                SnapshotOpenOutcome.Conflict(
                    conflictId = "conflict_both_bad",
                    serverPayload = corruptPayload,
                    conflictingPayload = corruptPayload
                )
            )
        assertTrue(bothCorrupt is CloudFetchResult.Error)
    }

    @Test
    fun oldAndNewerCloudSavesAreRecognized() {
        fun payload(version: Int) = SnapshotPayload("{\"schemaVersion\":$version}".toByteArray(StandardCharsets.UTF_8))

        fun conflict(
            server: SnapshotPayload,
            other: SnapshotPayload
        ) = SnapshotConflictMapper.mapOpenOutcome(SnapshotOpenOutcome.Conflict("c", server, other))
        val old = payload(2)
        val newer = payload(99)
        val current =
            SnapshotPayload(SaveCodec.encode(SimulationEngine.createInitialState()).toByteArray(StandardCharsets.UTF_8))
        assertEquals(
            CloudFetchResult.Outdated,
            SnapshotConflictMapper.mapOpenOutcome(SnapshotOpenOutcome.Clean(old))
        )
        assertEquals(
            CloudFetchResult.FromNewerApp,
            SnapshotConflictMapper.mapOpenOutcome(SnapshotOpenOutcome.Clean(newer))
        )
        assertEquals(CloudFetchResult.Outdated, conflict(old, old))
        assertTrue(conflict(old, current) is CloudFetchResult.Found)
        assertEquals(CloudFetchResult.FromNewerApp, conflict(current, newer))
        assertEquals(CloudFetchResult.FromNewerApp, conflict(newer, old))
    }

    @Test
    fun keepLocalAndKeepCloudResolutionCommitChosenState() =
        runBlocking {
            val local = SimulationEngine.createInitialState(seed = 5L).copy(simTimeSec = 400.0)
            val cloud = SimulationEngine.createInitialState(seed = 5L).copy(simTimeSec = 800.0)
            val fake = FakeManualConflictAdapter(local, cloud)

            val fetched = fake.downloadSnapshot()
            assertTrue(fetched is CloudFetchResult.ManualConflict)
            val conflictId = (fetched as CloudFetchResult.ManualConflict).conflict.conflictId

            val localRes = fake.resolveManualConflict(conflictId, useCloud = false, chosenState = local)
            assertEquals(CloudSyncResult.Synced, localRes)
            assertEquals(400.0, fake.lastCommittedState?.simTimeSec ?: -1.0, 1e-6)
            assertEquals(false, fake.lastUsedCloud)

            val cloudRes = fake.resolveManualConflict(conflictId, useCloud = true, chosenState = cloud)
            assertEquals(CloudSyncResult.Synced, cloudRes)
            assertEquals(800.0, fake.lastCommittedState?.simTimeSec ?: -1.0, 1e-6)
            assertEquals(true, fake.lastUsedCloud)
        }

    private class FakeManualConflictAdapter(
        private val local: GameState,
        private val cloud: GameState
    ) : GamesServicesAdapter {
        var lastCommittedState: GameState? = null
        var lastUsedCloud: Boolean? = null

        override suspend fun signInSilently(): GamesSignInState = GamesSignInState.SignedIn("Pilot")

        override suspend fun uploadSnapshot(state: GameState): CloudSyncResult {
            lastCommittedState = state
            return CloudSyncResult.Synced
        }

        override suspend fun downloadSnapshot(): CloudFetchResult =
            SnapshotConflictMapper.mapOpenOutcome(
                SnapshotOpenOutcome.Conflict(
                    conflictId = "fake_conflict_1",
                    serverPayload = SnapshotPayload(SaveCodec.encode(cloud).toByteArray(StandardCharsets.UTF_8)),
                    conflictingPayload = SnapshotPayload(SaveCodec.encode(local).toByteArray(StandardCharsets.UTF_8))
                )
            )

        override suspend fun resolveManualConflict(
            conflictId: String?,
            useCloud: Boolean,
            chosenState: GameState
        ): CloudSyncResult {
            lastUsedCloud = useCloud
            lastCommittedState = chosenState
            return CloudSyncResult.Synced
        }

        override suspend fun unlockAchievement(achievementKey: String) = Unit
    }
}
