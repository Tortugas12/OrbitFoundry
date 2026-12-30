package com.orbitfoundry.platform.persistence

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

class SafBackupController(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun writeJsonToUri(
        contentResolver: ContentResolver,
        uri: Uri,
        jsonContent: String
    ): SaveWriteResult =
        withContext(ioDispatcher) {
            try {
                val stream =
                    contentResolver.openOutputStream(uri, "wt")
                        ?: return@withContext SaveWriteResult.Failure("Unable to open destination stream")
                stream.use { output ->
                    output.write(jsonContent.toByteArray(StandardCharsets.UTF_8))
                    output.flush()
                }
                SaveWriteResult.Success
            } catch (ioEx: IOException) {
                SaveWriteResult.Failure(ioEx.message ?: "I/O failure exporting backup")
            } catch (secEx: SecurityException) {
                SaveWriteResult.Failure(secEx.message ?: "Permission denied exporting backup")
            }
        }

    suspend fun readJsonFromUri(
        contentResolver: ContentResolver,
        uri: Uri
    ): Result<String> =
        withContext(ioDispatcher) {
            try {
                val stream =
                    contentResolver.openInputStream(uri)
                        ?: return@withContext Result.failure(IOException("Unable to open selected backup"))
                val text =
                    stream.use { input ->
                        readBounded(input)
                    }
                Result.success(text)
            } catch (ioEx: IOException) {
                Result.failure(ioEx)
            } catch (secEx: SecurityException) {
                Result.failure(secEx)
            }
        }

    /** The picker accepts any file, so refuse oversized ones instead of loading them into memory. */
    private fun readBounded(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var read = input.read(buffer)
        while (read >= 0) {
            output.write(buffer, 0, read)
            if (output.size() > MAX_BACKUP_BYTES) throw IOException("Backup file is too large")
            read = input.read(buffer)
        }
        return output.toByteArray().toString(StandardCharsets.UTF_8)
    }

    companion object {
        private const val MAX_BACKUP_BYTES = 8 * 1024 * 1024
    }
}
