package com.orbitfoundry.sim

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class SaveDominance {
    LOCAL_DOMINATES,
    CLOUD_DOMINATES,
    EQUAL,
    CONFLICT
}

object SaveCodec {
    private const val PROGRESS_EPSILON = 1e-3

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = false
        }

    fun encode(state: GameState): String = json.encodeToString(GameState.serializer(), state)

    fun decode(rawJson: String): GameState {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val schemaVersion =
            root["schemaVersion"]?.jsonPrimitive?.intOrNull
                ?: throw SerializationException("Missing schemaVersion in save JSON")
        val migrated = migrateToCurrent(root, schemaVersion)
        return json.decodeFromJsonElement(GameState.serializer(), migrated)
    }

    private fun migrateToCurrent(
        root: JsonObject,
        schemaVersion: Int
    ): JsonObject =
        when (schemaVersion) {
            GameState.CURRENT_SCHEMA_VERSION -> root
            else -> throw SerializationException("Unsupported save schemaVersion: $schemaVersion")
        }

    fun compareDominance(
        local: GameState,
        cloud: GameState
    ): SaveDominance {
        val localRank = progressVector(local)
        val cloudRank = progressVector(cloud)
        val localBetter = isStrictlyBetter(localRank, cloudRank)
        val cloudBetter = isStrictlyBetter(cloudRank, localRank)
        return when {
            localBetter && !cloudBetter -> SaveDominance.LOCAL_DOMINATES
            cloudBetter && !localBetter -> SaveDominance.CLOUD_DOMINATES
            !localBetter && !cloudBetter -> SaveDominance.EQUAL
            else -> SaveDominance.CONFLICT
        }
    }

    private fun progressVector(state: GameState): List<Double> {
        val unlockedBodies = state.bodies.values.count { it.unlocked }.toDouble()
        val moduleLevels = state.bodies.values.sumOf { body -> body.slots.sumOf { it.level } }.toDouble()
        val stockTotal = ActionProcessor.combinedStockpiles(state).values.sum()
        return listOf(
            state.prestige.jumpsCompleted.toDouble(),
            state.dyson.segmentsCompleted.toDouble(),
            unlockedBodies,
            moduleLevels,
            state.simTimeSec,
            stockTotal
        )
    }

    private fun isStrictlyBetter(
        a: List<Double>,
        b: List<Double>
    ): Boolean {
        for (idx in a.indices) {
            if (a[idx] > b[idx] + PROGRESS_EPSILON) {
                return true
            }
        }
        return false
    }
}
