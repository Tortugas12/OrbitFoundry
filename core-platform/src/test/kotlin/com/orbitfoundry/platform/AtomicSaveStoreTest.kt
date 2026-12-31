package com.orbitfoundry.platform

import com.orbitfoundry.platform.persistence.FileAtomicSaveStore
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
    fun savingAfterRecoveryKeepsTheGoodBackupAndTheDamagedFile() =
        runTest {
            val dir = tempFolder.newFolder("recovery")
            val store = FileAtomicSaveStore(dir)
            val first = SimulationEngine.createInitialState(seed = 1L)
            val second = SimulationEngine.createInitialState(seed = 2L)
            store.save(first)
            store.save(second)
            File(dir, FileAtomicSaveStore.PRIMARY_FILE_NAME).writeText("{damaged")

            assertEquals(first, (store.load() as SaveLoadResult.Loaded).state)
            store.save(second)

            val backup = File(dir, FileAtomicSaveStore.BACKUP_FILE_NAME)
            assertEquals(first, store.importJson(backup.readText()).getOrThrow())
            assertEquals("{damaged", File(dir, FileAtomicSaveStore.CORRUPT_FILE_NAME).readText())
        }

    @Test
    fun aSaveFromBeforeTheRebuildStartsFreshAndMayBeReplaced() =
        runTest {
            val dir = tempFolder.newFolder("outdated")
            val primary = File(dir, FileAtomicSaveStore.PRIMARY_FILE_NAME)
            val store = FileAtomicSaveStore(dir)
            primary.writeText("{\"schemaVersion\":2}")
            assertEquals(SaveLoadResult.Outdated, store.load())
            val fresh = SimulationEngine.createInitialState(seed = 3L)
            assertTrue(store.save(fresh) is SaveWriteResult.Success)
            assertEquals(fresh, (store.load() as SaveLoadResult.Loaded).state)
        }

    @Test
    fun aSaveFromANewerAppIsNeverOverwritten() =
        runTest {
            val dir = tempFolder.newFolder("newer")
            val primary = File(dir, FileAtomicSaveStore.PRIMARY_FILE_NAME)
            val newer = "{\"schemaVersion\":99}"
            primary.writeText(newer)
            val store = FileAtomicSaveStore(dir)
            assertEquals(SaveLoadResult.FromNewerApp, store.load())
            assertTrue(store.save(SimulationEngine.createInitialState()) is SaveWriteResult.Failure)
            assertEquals(newer, primary.readText())
        }

    @Test
    fun overlappingSavesAllSucceedAndTheLastRequestWins() =
        runTest {
            val store = FileAtomicSaveStore(tempFolder.newFolder("concurrent"))
            val states = (1L..40L).map { SimulationEngine.createInitialState(seed = it) }
            val results = states.map { state -> async { store.save(state) } }.awaitAll()
            assertTrue(results.all { it is SaveWriteResult.Success })
            assertEquals(states.last(), (store.load() as SaveLoadResult.Loaded).state)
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
