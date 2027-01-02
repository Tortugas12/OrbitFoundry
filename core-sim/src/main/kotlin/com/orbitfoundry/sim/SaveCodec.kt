package com.orbitfoundry.sim

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** A save from before the version 3 rebuild. The player starts fresh, and it may be replaced. */
class OutdatedSaveException(val schemaVersion: Int) : SerializationException("Outdated save version $schemaVersion")

/** A save from a newer app. It must never be overwritten. */
class NewerSaveException(val schemaVersion: Int) : SerializationException("Save version $schemaVersion is newer")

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
        versionProblem((root["schemaVersion"] as? JsonPrimitive)?.intOrNull)?.let { throw it }
        val read = json.decodeFromJsonElement(GameState.serializer(), SaveUpgrade.refundOldSilos(root))
        val state = SaveUpgrade.upgradeShuttles(SaveUpgrade.addSilos(SaveUpgrade.addWorlds(read)))
        findStructuralProblem(state)?.let { throw SerializationException("Invalid save: $it") }
        return state
    }

    private fun versionProblem(version: Int?): SerializationException? =
        when {
            version == null -> SerializationException("Missing schemaVersion in save JSON")
            version < GameState.CURRENT_SCHEMA_VERSION -> OutdatedSaveException(version)
            version > GameState.CURRENT_SCHEMA_VERSION -> NewerSaveException(version)
            else -> null
        }

    /** Rejects well-formed JSON that would crash or corrupt the simulation later (hand-edited or damaged saves). */
    private fun findStructuralProblem(state: GameState): String? {
        val cargo =
            state.shuttles.flatMap { it.effectiveCargo.values } +
                state.shipping.shipments.flatMap {
                    it.manifest.values + it.delivered.values + it.tripTarget.values + it.loaded.values + it.fuelLoaded
                }
        val parked = state.parkedUniverses.values.firstNotNullOfOrNull { findBodiesProblem(it.bodies) }
        return findBodiesProblem(state.bodies) ?: parked ?: when {
            !cargo.all { isValidAmount(it) } -> "cargo amount out of range"
            !isValidAmount(state.simTimeSec) -> "simTimeSec out of range"
            state.journey.projects.any { (id, project) -> !isValidProject(id, project) } -> "bad project"
            else -> null
        }
    }

    private fun findBodiesProblem(bodies: Map<BodyId, BodyState>): String? =
        BodyId.entries.firstNotNullOfOrNull { findBodyProblem(it, bodies[it]) }

    private fun findBodyProblem(
        id: BodyId,
        body: BodyState?
    ): String? =
        when {
            body == null || body.id != id -> "missing body $id"
            Districts.firstOf(id) !in body.openDistricts -> "no open district on $id"
            body.openDistricts.any { it.bodyId != id } -> "foreign district on $id"
            body.pads.size != Districts.padCount(id) -> "bad pad count on $id"
            body.pads.withIndex().any { (idx, pad) -> !isValidPad(body, idx, pad) } -> "bad pad on $id"
            !CommonSilo.isValid(body.silo) -> "bad silo on $id"
            !body.stockpiles.values.all { isValidAmount(it) } -> "stockpile out of range on $id"
            !isValidAmount(body.charge) || !isValidAmount(body.landedAtSec) -> "charge or landing out of range on $id"
            else -> null
        }

    private fun isValidPad(
        body: BodyState,
        index: Int,
        pad: Pad
    ): Boolean {
        val contentOk =
            if (pad.moduleType == null) pad.level == 0 else pad.level in 1..Catalog.MAX_LEVEL && body.isPadOpen(index)
        val choicesOk = pad.moduleType != null || (pad.version == null && pad.specialty == null)
        val refitOk = pad.refitSec in 0.0..Evolutions.REFIT_SEC
        return pad.index == index && contentOk && choicesOk && refitOk &&
            pad.investedCost.values.all { isValidAmount(it) }
    }

    private fun isValidProject(
        id: ProjectId,
        project: ProjectState
    ): Boolean = project.delivered in 0..Projects.def(id).deliveries.size && project.shortFlights >= 0

    private fun isValidAmount(value: Double): Boolean = value.isFinite() && value >= 0.0

    fun compareDominance(
        local: GameState,
        cloud: GameState
    ): SaveDominance {
        val localRank = progressVector(local)
        val cloudRank = progressVector(cloud)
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
     * Stock is excluded because spending it is progress, not a divergence. Building levels can drop after a dismantle or
     * swap; they stay in so that an unclear case asks the player instead of silently discarding a save.
     */
    private fun progressVector(state: GameState): List<Double> {
        val levels = state.bodies.values.sumOf { body -> body.silo.level + body.pads.sumOf { it.level } }.toDouble()
        val worlds = BodyId.entries.map { if (state.body(it).unlocked) 1.0 else 0.0 }
        val districts = DistrictId.entries.map { if (it in state.body(it.bodyId).openDistricts) 1.0 else 0.0 }
        val knowledge = TechId.entries.map { if (it in state.knowledge) 1.0 else 0.0 }
        val projects =
            ProjectId.entries.map { id ->
                val project = state.journey.projects[id]
                if (project == null) 0.0 else 1.0 + project.delivered + if (project.isDone) 1.0 else 0.0
            }
        return listOf(state.simTimeSec, levels) + worlds + districts + knowledge + projects
    }

    private fun isAheadAnywhere(
        a: List<Double>,
        b: List<Double>
    ): Boolean = a.indices.any { a[it] > b[it] + PROGRESS_EPSILON }
}
