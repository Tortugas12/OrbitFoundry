package com.orbitfoundry.sim

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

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
        val root = json.decodeFromString(JsonObject.serializer(), rawJson)
        val schemaVersion =
            (root["schemaVersion"] as? JsonPrimitive)?.intOrNull
                ?: throw SerializationException("Missing schemaVersion in save JSON")
        val migrated = migrateToCurrent(root, schemaVersion)
        val state = json.decodeFromJsonElement(GameState.serializer(), migrated)
        findStructuralProblem(state)?.let { throw SerializationException("Invalid save: $it") }
        return state
    }

    /** Rejects well-formed JSON that would crash or corrupt the simulation later (hand-edited or damaged saves). */
    private fun findStructuralProblem(state: GameState): String? {
        val bodyProblem = BodyId.entries.firstNotNullOfOrNull { findBodyProblem(it, state.bodies[it]) }
        val cargo =
            state.shuttles.map { it.amount } +
                state.routes.map { it.batchSize } +
                state.dyson.escrow.values +
                state.retroEscrow.values
        val badPerks = state.ftlBlueprintPerksUnlocked.any { (perk, rank) -> rank !in 1..perk.maxRank }
        return when {
            bodyProblem != null -> bodyProblem
            !cargo.all { isValidAmount(it) } -> "cargo amount out of range"
            !isValidAmount(state.simTimeSec) -> "simTimeSec out of range"
            state.dyson.totalSegments <= 0 || state.dyson.segmentsCompleted < 0 -> "Dyson segments out of range"
            badPerks -> "FTL perk rank out of range"
            state.scaledBaseStorageTier < 1 -> "storage tier out of range"
            else -> null
        }
    }

    private fun findBodyProblem(
        id: BodyId,
        body: BodyState?
    ): String? =
        when {
            body == null || body.id != id -> "missing body $id"
            body.slots.size != body.slotCount || body.slotCount !in slotRange(id) -> "bad slot count on $id"
            body.slots.withIndex().any { (idx, slot) -> !isValidSlot(id, idx, slot) } -> "bad slot on $id"
            !body.stockpiles.values.all { isValidAmount(it) } -> "stockpile out of range on $id"
            !body.veinUsedSec.values.all { isValidAmount(it) } -> "vein out of range on $id"
            else -> null
        }

    private fun slotRange(id: BodyId): IntRange =
        Catalog.bodyDef(id).initialSlots..RetroRingSupport.absoluteMaxSlots(id)

    private fun isValidSlot(
        bodyId: BodyId,
        index: Int,
        slot: RingSlot
    ): Boolean {
        val type = slot.moduleType
        val levelOk =
            if (type == null) {
                slot.level == 0
            } else {
                Catalog.isModuleAllowedOnBody(type, bodyId) && slot.level in 1..Catalog.moduleDef(type).maxLevel
            }
        return slot.index == index && levelOk && slot.investedCost.values.all { isValidAmount(it) }
    }

    private fun isValidAmount(value: Double): Boolean = value.isFinite() && value >= 0.0

    private fun migrateToCurrent(
        root: JsonObject,
        schemaVersion: Int
    ): JsonObject =
        when (schemaVersion) {
            GameState.CURRENT_SCHEMA_VERSION -> root
            1 -> migrateV1ToV2(root)
            else -> throw SerializationException("Unsupported save schemaVersion: $schemaVersion")
        }

    private fun migrateV1ToV2(root: JsonObject): JsonObject {
        val bodiesObj = root["bodies"] as? JsonObject
        val unlockedCount =
            bodiesObj?.values
                ?.count { entry ->
                    ((entry as? JsonObject)?.get("unlocked") as? JsonPrimitive)?.content == "true"
                }
                ?.coerceAtLeast(1)
                ?: 1
        return JsonObject(
            root +
                mapOf(
                    "schemaVersion" to JsonPrimitive(GameState.CURRENT_SCHEMA_VERSION),
                    "scaledBaseStorageTier" to JsonPrimitive(unlockedCount)
                )
        )
    }

    fun compareDominance(
        local: GameState,
        cloud: GameState
    ): SaveDominance {
        val sameSystem = local.prestige.jumpsCompleted == cloud.prestige.jumpsCompleted
        val localRank = progressVector(local, sameSystem)
        val cloudRank = progressVector(cloud, sameSystem)
        val localBetter = isAheadAnywhere(localRank, cloudRank)
        val cloudBetter = isAheadAnywhere(cloudRank, localRank)
        return when {
            localBetter && !cloudBetter -> SaveDominance.LOCAL_DOMINATES
            cloudBetter && !localBetter -> SaveDominance.CLOUD_DOMINATES
            !localBetter && !cloudBetter -> SaveDominance.EQUAL
            else -> SaveDominance.CONFLICT
        }
    }

    /**
     * Stock is excluded because spending it is progress, not a divergence. An FTL jump resets the per-system values,
     * so those count only between saves with the same number of jumps. Relics and each perk and breakthrough count one
     * by one, because two saves with equally many jumps can have chosen different perks. Module levels can drop after a
     * dismantle or swap; they stay in so that an unclear case asks the player instead of silently discarding a save.
     */
    private fun progressVector(
        state: GameState,
        sameSystem: Boolean
    ): List<Double> {
        val totalPlayedSec = state.prestige.archivedSystems.sumOf { it.completedAtSimSec } + state.simTimeSec
        val prestige = state.prestige
        val perkRanks = FtlBlueprintPerkId.entries.map { FtlPrestige.rankOf(state, it).toDouble() }
        val lifetime =
            listOf(prestige.jumpsCompleted.toDouble(), prestige.starChartRelics.toDouble(), totalPlayedSec) + perkRanks
        if (!sameSystem) return lifetime
        val unlockedBodies = state.bodies.values.count { it.unlocked }.toDouble()
        val moduleLevels = state.bodies.values.sumOf { body -> body.slots.sumOf { it.level } }.toDouble()
        val breakthroughs = RetroUpgradeId.entries.map { RetroUpgrades.progressFraction(state, it) }
        return lifetime + breakthroughs +
            listOf(state.dyson.segmentsCompleted.toDouble(), unlockedBodies, moduleLevels)
    }

    private fun isAheadAnywhere(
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
