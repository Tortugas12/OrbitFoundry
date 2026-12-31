package com.orbitfoundry.platform.gpgs

import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NewerSaveException
import com.orbitfoundry.sim.OutdatedSaveException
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

    private fun decodeSingle(bytes: ByteArray): CloudFetchResult =
        when (val content = read(bytes)) {
            is Content.Save -> CloudFetchResult.Found(content.state)
            Content.Empty -> CloudFetchResult.Empty
            Content.Outdated -> CloudFetchResult.Outdated
            Content.Newer -> CloudFetchResult.FromNewerApp
            Content.Unreadable -> CloudFetchResult.Error("Snapshot JSON invalid")
        }

    private fun decodeConflict(outcome: SnapshotOpenOutcome.Conflict): CloudFetchResult {
        val server = read(outcome.serverPayload.bytes)
        val conflicting = read(outcome.conflictingPayload.bytes)
        val sides = listOf(server, conflicting)
        return when {
            // A newer save on either side must survive, so this version keeps its hands off both.
            Content.Newer in sides -> CloudFetchResult.FromNewerApp
            server is Content.Save && conflicting is Content.Save ->
                CloudFetchResult.ManualConflict(
                    CloudConflictState(
                        conflictId = outcome.conflictId,
                        localState = conflicting.state,
                        cloudState = server.state,
                        localLabel = outcome.conflictingPayload.description,
                        cloudLabel = outcome.serverPayload.description,
                        localTimestampMs = outcome.conflictingPayload.lastModifiedEpochMs,
                        cloudTimestampMs = outcome.serverPayload.lastModifiedEpochMs
                    )
                )
            server is Content.Save -> CloudFetchResult.Found(server.state)
            conflicting is Content.Save -> CloudFetchResult.Found(conflicting.state)
            sides.all { it == Content.Outdated || it == Content.Empty } -> CloudFetchResult.Outdated
            else -> CloudFetchResult.Error("Both conflicting cloud snapshots are unreadable")
        }
    }

    private sealed interface Content {
        data class Save(val state: GameState) : Content

        data object Empty : Content

        data object Outdated : Content

        data object Newer : Content

        data object Unreadable : Content
    }

    private fun read(bytes: ByteArray): Content {
        if (bytes.isEmpty()) return Content.Empty
        return try {
            Content.Save(SaveCodec.decode(bytes.toString(StandardCharsets.UTF_8)))
        } catch (_: OutdatedSaveException) {
            Content.Outdated
        } catch (_: NewerSaveException) {
            Content.Newer
        } catch (_: SerializationException) {
            Content.Unreadable
        } catch (_: IllegalArgumentException) {
            Content.Unreadable
        }
    }
}
