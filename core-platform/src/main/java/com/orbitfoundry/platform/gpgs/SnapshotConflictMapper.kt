package com.orbitfoundry.platform.gpgs

import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SaveCodec
import kotlinx.serialization.SerializationException
import java.nio.charset.StandardCharsets

data class SnapshotPayload(
    val bytes: ByteArray,
    val description: String = "",
    val lastModifiedEpochMs: Long = 0L
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SnapshotPayload) return false
        return bytes.contentEquals(other.bytes) &&
            description == other.description &&
            lastModifiedEpochMs == other.lastModifiedEpochMs
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = HASH_PRIME * result + description.hashCode()
        result = HASH_PRIME * result + lastModifiedEpochMs.hashCode()
        return result
    }

    private companion object {
        const val HASH_PRIME = 31
    }
}

sealed interface SnapshotOpenOutcome {
    data class Clean(val payload: SnapshotPayload) : SnapshotOpenOutcome

    data class Conflict(
        val conflictId: String,
        val serverPayload: SnapshotPayload,
        val conflictingPayload: SnapshotPayload
    ) : SnapshotOpenOutcome

    data object NotFound : SnapshotOpenOutcome

    data class Error(val reason: String) : SnapshotOpenOutcome
}

/**
 * Pure translation layer from GPGS v2 `DataOrConflict` outcomes to typed [CloudFetchResult] states.
 * Covered directly by unit tests with fake `DataOrConflict` responses.
 */
object SnapshotConflictMapper {
    fun mapOpenOutcome(outcome: SnapshotOpenOutcome): CloudFetchResult =
        when (outcome) {
            is SnapshotOpenOutcome.Clean -> decodeSingle(outcome.payload.bytes)
            is SnapshotOpenOutcome.Conflict -> decodeConflict(outcome)
            SnapshotOpenOutcome.NotFound -> CloudFetchResult.Empty
            is SnapshotOpenOutcome.Error -> CloudFetchResult.Error(outcome.reason)
        }

    private fun decodeSingle(bytes: ByteArray): CloudFetchResult {
        if (bytes.isEmpty()) return CloudFetchResult.Empty
        val decoded = tryDecode(bytes) ?: return CloudFetchResult.Error("Snapshot JSON invalid")
        return CloudFetchResult.Found(decoded)
    }

    private fun decodeConflict(outcome: SnapshotOpenOutcome.Conflict): CloudFetchResult {
        val serverState = tryDecode(outcome.serverPayload.bytes)
        val conflictingState = tryDecode(outcome.conflictingPayload.bytes)
        return when {
            serverState != null && conflictingState != null ->
                CloudFetchResult.ManualConflict(
                    CloudConflictState(
                        conflictId = outcome.conflictId,
                        localState = conflictingState,
                        cloudState = serverState,
                        localLabel = outcome.conflictingPayload.description,
                        cloudLabel = outcome.serverPayload.description,
                        localTimestampMs = outcome.conflictingPayload.lastModifiedEpochMs,
                        cloudTimestampMs = outcome.serverPayload.lastModifiedEpochMs
                    )
                )
            serverState != null -> CloudFetchResult.Found(serverState)
            conflictingState != null -> CloudFetchResult.Found(conflictingState)
            else -> CloudFetchResult.Error("Both conflicting cloud snapshots are unreadable")
        }
    }

    private fun tryDecode(bytes: ByteArray): GameState? {
        if (bytes.isEmpty()) return null
        return try {
            SaveCodec.decode(bytes.toString(StandardCharsets.UTF_8))
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
