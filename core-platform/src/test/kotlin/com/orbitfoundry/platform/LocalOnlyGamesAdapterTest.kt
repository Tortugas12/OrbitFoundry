package com.orbitfoundry.platform

import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.ConflictResolution
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.platform.gpgs.LocalOnlyGamesAdapter
import com.orbitfoundry.sim.DysonState
import com.orbitfoundry.sim.SimulationEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalOnlyGamesAdapterTest {
    @Test
    fun localOnlyAdapterFallsBackGracefully() =
        runTest {
            val adapter = LocalOnlyGamesAdapter()
            val state = SimulationEngine.createInitialState()
            assertEquals(GamesSignInState.LocalOnly, adapter.signInSilently())
            assertEquals(CloudSyncResult.LocalOnlySkipped, adapter.uploadSnapshot(state))
            assertEquals(CloudFetchResult.LocalOnlySkipped, adapter.downloadSnapshot())
            adapter.unlockAchievement("first_module")
        }

    @Test
    fun conflictResolverAutoMergesDominantSaveAndFlagsDivergence() {
        val adapter = LocalOnlyGamesAdapter()
        val base = SimulationEngine.createInitialState()
        val ahead = SimulationEngine.step(base, 180.0).state

        val cloudWins = adapter.resolveConflict(local = base, cloud = ahead) as ConflictResolution.AutoMerged
        assertTrue(cloudWins.cloudDominated)
        assertEquals(ahead, cloudWins.winner)

        val localWins = adapter.resolveConflict(local = ahead, cloud = base) as ConflictResolution.AutoMerged
        assertFalse(localWins.cloudDominated)
        assertEquals(ahead, localWins.winner)

        val branchA = base.copy(dyson = DysonState(segmentsCompleted = 8, totalSegments = 100), simTimeSec = 60.0)
        val branchB = base.copy(dyson = DysonState(segmentsCompleted = 4, totalSegments = 100), simTimeSec = 600.0)
        val pick = adapter.resolveConflict(local = branchA, cloud = branchB)
        assertTrue(pick is ConflictResolution.NeedsUserPick)
    }
}
