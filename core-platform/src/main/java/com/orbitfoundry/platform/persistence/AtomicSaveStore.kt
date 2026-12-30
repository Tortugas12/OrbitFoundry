package com.orbitfoundry.platform.persistence

import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SaveCodec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption

sealed interface SaveLoadResult {
    data class Loaded(val state: GameState, val recoveredFromBackup: Boolean) : SaveLoadResult

    data object NotFound : SaveLoadResult

    data class Corrupted(val reason: String) : SaveLoadResult
}

sealed interface SaveWriteResult {
    data object Success : SaveWriteResult

    data class Failure(val reason: String) : SaveWriteResult
}

interface SaveStore {
    suspend fun load(): SaveLoadResult

    suspend fun save(state: GameState): SaveWriteResult

    fun exportJson(state: GameState): String

    fun importJson(rawJson: String): Result<GameState>
}

class FileAtomicSaveStore(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SaveStore {
    private val primaryFile: File get() = File(directory, PRIMARY_FILE_NAME)
    private val backupFile: File get() = File(directory, BACKUP_FILE_NAME)
    private val tempFile: File get() = File(directory, TEMP_FILE_NAME)

    override suspend fun load(): SaveLoadResult =
        withContext(ioDispatcher) {
            if (!primaryFile.exists() && !backupFile.exists()) {
                return@withContext SaveLoadResult.NotFound
            }
            val primaryAttempt = readStateFromFile(primaryFile)
            if (primaryAttempt.isSuccess) {
                return@withContext SaveLoadResult.Loaded(
                    state = primaryAttempt.getOrThrow(),
                    recoveredFromBackup = false
                )
            }
            val backupAttempt = readStateFromFile(backupFile)
            if (backupAttempt.isSuccess) {
                return@withContext SaveLoadResult.Loaded(
                    state = backupAttempt.getOrThrow(),
                    recoveredFromBackup = true
                )
            }
            val reason =
                primaryAttempt.exceptionOrNull()?.message
                    ?: backupAttempt.exceptionOrNull()?.message
                    ?: "Unable to read save files"
            SaveLoadResult.Corrupted(reason)
        }

    override suspend fun save(state: GameState): SaveWriteResult =
        withContext(ioDispatcher) {
            try {
                if (!directory.exists() && !directory.mkdirs()) {
                    return@withContext SaveWriteResult.Failure("Failed to create save directory")
                }
                val encoded = SaveCodec.encode(state)
                writeAndSync(tempFile, encoded)
                if (primaryFile.exists()) {
                    copyReplacing(primaryFile, backupFile)
                }
                atomicMoveReplacing(tempFile, primaryFile)
                SaveWriteResult.Success
            } catch (ioEx: IOException) {
                SaveWriteResult.Failure(ioEx.message ?: "I/O error writing save")
            } catch (serEx: SerializationException) {
                SaveWriteResult.Failure(serEx.message ?: "Serialization error writing save")
            } catch (secEx: SecurityException) {
                SaveWriteResult.Failure(secEx.message ?: "Security error writing save")
            }
        }

    override fun exportJson(state: GameState): String = SaveCodec.encode(state)

    override fun importJson(rawJson: String): Result<GameState> =
        try {
            Result.success(SaveCodec.decode(rawJson))
        } catch (serEx: SerializationException) {
            Result.failure(serEx)
        } catch (argEx: IllegalArgumentException) {
            Result.failure(argEx)
        }

    private fun readStateFromFile(file: File): Result<GameState> {
        if (!file.exists()) {
            return Result.failure(IOException("File does not exist: ${file.name}"))
        }
        return try {
            val content = file.readText(StandardCharsets.UTF_8)
            Result.success(SaveCodec.decode(content))
        } catch (ioEx: IOException) {
            Result.failure(ioEx)
        } catch (serEx: SerializationException) {
            Result.failure(serEx)
        } catch (argEx: IllegalArgumentException) {
            Result.failure(argEx)
        }
    }

    private fun writeAndSync(
        target: File,
        content: String
    ) {
        FileOutputStream(target).use { output ->
            output.write(content.toByteArray(StandardCharsets.UTF_8))
            output.flush()
            output.fd.sync()
        }
    }

    private fun copyReplacing(
        source: File,
        destination: File
    ) {
        Files.copy(
            source.toPath(),
            destination.toPath(),
            StandardCopyOption.REPLACE_EXISTING
        )
    }

    private fun atomicMoveReplacing(
        source: File,
        destination: File
    ) {
        try {
            Files.move(
                source.toPath(),
                destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (unsupported: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
            unsupported.message
        }
    }

    companion object {
        const val PRIMARY_FILE_NAME = "orbit_foundry_save.json"
        const val BACKUP_FILE_NAME = "orbit_foundry_save.bak.json"
        const val TEMP_FILE_NAME = "orbit_foundry_save.tmp.json"
    }
}
