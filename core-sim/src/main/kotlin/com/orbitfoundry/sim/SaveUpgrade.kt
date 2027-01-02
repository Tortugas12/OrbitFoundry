package com.orbitfoundry.sim

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** Brings a save of the current schema up to date with rules that came later. */
internal object SaveUpgrade {
    private const val OLD_SILO = "CARGO_SILO"
    private const val BODIES = "bodies"
    private const val PARKED = "parkedUniverses"
    private const val PADS = "pads"
    private const val STOCK = "stockpiles"

    /** Silos used to stand on pads. They are taken down for everything they cost, before the save is read. */
    fun refundOldSilos(root: JsonObject): JsonObject {
        val parked = root[PARKED]?.let { mapOf(PARKED to eachObject(it, ::refundInBodies)) }.orEmpty()
        return JsonObject(refundInBodies(root) + parked)
    }

    /** Worlds that weren't there yet are added, still out of reach. */
    fun addWorlds(state: GameState): GameState =
        state.copy(
            bodies = addWorlds(state.bodies),
            parkedUniverses =
                state.parkedUniverses.mapValues { (_, parked) -> parked.copy(bodies = addWorlds(parked.bodies)) }
        )

    private fun addWorlds(bodies: Map<BodyId, BodyState>): Map<BodyId, BodyState> {
        // A save that lacks one in the middle is broken, not old.
        val newest = bodies.keys.maxOrNull() ?: return bodies
        return bodies + BodyId.entries.filter { it > newest }.associateWith { SimulationEngine.newBody(it) }
    }

    /** Every planet gets its common silo, and every silo is split up completely. */
    fun addSilos(state: GameState): GameState =
        state.copy(
            bodies = addSilos(state.bodies),
            parkedUniverses =
                state.parkedUniverses.mapValues { (_, parked) ->
                    parked.copy(bodies = addSilos(parked.bodies))
                }
        )

    private fun addSilos(bodies: Map<BodyId, BodyState>): Map<BodyId, BodyState> =
        bodies.mapValues { (_, body) ->
            if (body.silo.level == 0) CommonSilo.moveIn(body) else body.copy(silo = CommonSilo.useAll(body.silo))
        }

    /** Migrates legacy single-resource shuttles into multi-resource cargo maps. */
    fun upgradeShuttles(state: GameState): GameState =
        state.copy(
            shuttles = upgradeShuttles(state.shuttles),
            parkedUniverses =
                state.parkedUniverses.mapValues { (_, parked) ->
                    parked.copy(shuttles = upgradeShuttles(parked.shuttles))
                }
        )

    private fun upgradeShuttles(shuttles: List<ShuttleInFlight>): List<ShuttleInFlight> =
        shuttles.map { shuttle ->
            if (shuttle.cargo.isEmpty() && shuttle.resource != null && shuttle.amount > 0.0) {
                shuttle.copy(cargo = mapOf(shuttle.resource to shuttle.amount), resource = null, amount = 0.0)
            } else {
                shuttle
            }
        }

    private fun refundInBodies(holder: JsonObject): JsonObject {
        val bodies = holder[BODIES] ?: return holder
        return JsonObject(holder + (BODIES to eachObject(bodies, ::refundInBody)))
    }

    private fun refundInBody(body: JsonObject): JsonObject {
        val pads = body[PADS] as? JsonArray ?: return body
        val silos = pads.filterIsInstance<JsonObject>().filter { isOldSilo(it) }
        if (silos.isEmpty()) return body
        val stock = (body[STOCK] as? JsonObject).orEmpty().toMutableMap()
        for (silo in silos) {
            for ((resource, amount) in (silo["investedCost"] as? JsonObject).orEmpty()) {
                stock[resource] = JsonPrimitive(numberOf(stock[resource]) + numberOf(amount))
            }
        }
        val cleared =
            pads.map { pad -> if (pad in silos) JsonObject((pad as JsonObject).filterKeys { it == "index" }) else pad }
        return JsonObject(body + mapOf(PADS to JsonArray(cleared), STOCK to JsonObject(stock)))
    }

    private fun isOldSilo(pad: JsonObject): Boolean = (pad["moduleType"] as? JsonPrimitive)?.contentOrNull == OLD_SILO

    private fun numberOf(element: JsonElement?): Double = (element as? JsonPrimitive)?.doubleOrNull ?: 0.0

    private fun eachObject(
        element: JsonElement,
        change: (JsonObject) -> JsonObject
    ): JsonElement =
        (element as? JsonObject)?.let { all ->
            JsonObject(all.mapValues { (_, value) -> (value as? JsonObject)?.let(change) ?: value })
        } ?: element
}
