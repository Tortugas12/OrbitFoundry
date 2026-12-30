package com.orbitfoundry.platform.persistence

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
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
                        input.readBytes().toString(StandardCharsets.UTF_8)
                    }
                Result.success(text)
            } catch (ioEx: IOException) {
                Result.failure(ioEx)
            } catch (secEx: SecurityException) {
                Result.failure(secEx)
            }
        }
}
