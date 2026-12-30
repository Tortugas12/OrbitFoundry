package com.orbitfoundry.sim

import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Test

class SaveCodecAndConflictTest {
    @Test
    fun saveCodecRoundTripsStateExactly() {
        val state =
            SimulationEngine.step(
                SimulationEngine.createInitialState(seed = 555L, nowEpochSec = 1_000L),
                60.0,
                listOf(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
            ).state
        val encoded = SaveCodec.encode(state)
        val decoded = SaveCodec.decode(encoded)
        assertEquals(state, decoded)
    }

    @Test(expected = SerializationException::class)
    fun rejectsUnknownSchemaVersion() {
        SaveCodec.decode("""{"schemaVersion": 99}""")
    }

    @Test
    fun dominanceComparatorHandlesAutoMergeAndConflict() {
        val base = SimulationEngine.createInitialState()
        val ahead = SimulationEngine.step(base, 300.0).state
        assertEquals(SaveDominance.EQUAL, SaveCodec.compareDominance(base, base))
        assertEquals(SaveDominance.LOCAL_DOMINATES, SaveCodec.compareDominance(ahead, base))
        assertEquals(SaveDominance.CLOUD_DOMINATES, SaveCodec.compareDominance(base, ahead))

        val localBranch = base.copy(dyson = DysonState(segmentsCompleted = 10, totalSegments = 100), simTimeSec = 100.0)
        val cloudBranch = base.copy(dyson = DysonState(segmentsCompleted = 5, totalSegments = 100), simTimeSec = 500.0)
        assertEquals(SaveDominance.CONFLICT, SaveCodec.compareDominance(localBranch, cloudBranch))
    }
}
