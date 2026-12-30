package com.orbitfoundry.platform

import com.orbitfoundry.platform.persistence.FileAtomicSaveStore
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AtomicSaveStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writesAtomicallyCreatesBackupAndRecoversFromCorruption() =
        runTest {
            val dir = tempFolder.newFolder("saves")
            val store = FileAtomicSaveStore(dir)

            val initial = SimulationEngine.createInitialState(seed = 101L)
            val firstSave = store.save(initial)
            assertTrue(firstSave is SaveWriteResult.Success)
            val primary = File(dir, FileAtomicSaveStore.PRIMARY_FILE_NAME)
            val backup = File(dir, FileAtomicSaveStore.BACKUP_FILE_NAME)
            assertTrue(primary.exists())
            assertFalse(backup.exists())

            val progressed =
                SimulationEngine.step(
                    initial,
                    60.0,
                    listOf(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
                ).state
            assertTrue(store.save(progressed) is SaveWriteResult.Success)
            assertTrue(backup.exists())

            val loadedClean = store.load() as SaveLoadResult.Loaded
            assertFalse(loadedClean.recoveredFromBackup)
            assertEquals(progressed, loadedClean.state)

            // Corrupt primary save and confirm fallback to backup.
            primary.writeText("{corrupted-json")
            val recovered = store.load() as SaveLoadResult.Loaded
            assertTrue(recovered.recoveredFromBackup)
            assertEquals(initial, recovered.state)
        }

    @Test
    fun exportAndImportJsonRoundTripCleanly() {
        val dir = tempFolder.newFolder("export")
        val store = FileAtomicSaveStore(dir)
        val state = SimulationEngine.createInitialState(seed = 202L)
        val raw = store.exportJson(state)
        val imported = store.importJson(raw)
        assertTrue(imported.isSuccess)
        assertEquals(state, imported.getOrThrow())
        assertTrue(store.importJson("invalid").isFailure)
    }
}
