package com.orbitfoundry.sim

import kotlin.math.max
import kotlin.math.min

object BodyProductionStep {
    const val OVERDRIVE_MULTIPLIER = 1.5
    private const val NANOFAB_BONUS = 1.25

    /** Raw materials first, so one tick can carry ore all the way to hulls. */
    val stageOrder: List<ModuleType> =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.SILICA_REFINERY,
            ModuleType.TITANIUM_MINER,
            ModuleType.CRYO_EXTRACTOR,
            ModuleType.FUEL_REFINERY,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD
        )

    fun advanceBodies(
        state: GameState,
        deltaSec: Double
    ): Map<BodyId, BodyState> {
        if (deltaSec <= 0.0) return state.bodies
        val globalMult = globalProductionMultiplier(state)
        return state.bodies.mapValues { (_, body) ->
            if (!body.unlocked) {
                body
            } else {
                advanceSingleBody(body, state, deltaSec, globalMult)
            }
        }
    }

    fun computeNetRatesPerSec(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        if (!body.unlocked) return emptyMap()
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val globalMult = globalProductionMultiplier(state)
        val stormFraction = BodyRules.stormFraction(body.id, state, 0.0)
        val rates = mutableMapOf<ResourceType, Double>()
        for (slot in body.slots) {
            val moduleType = slot.moduleType
            if (moduleType != null && slot.level > 0) {
                val def = Catalog.moduleDef(moduleType)
                val onVein =
                    BodyRules.minesVein(body.id, moduleType) &&
                        BodyRules.veinRemainingSec(body, state, slot.index) > 0.0
                val veinMult = if (onVein) 1.0 + BodyRules.VEIN_OUTPUT_BONUS else 1.0
                val mult = Catalog.productionLevelScale(slot.level) * budget.throttleFactor * globalMult
                val outputMult = mult * outputBoost(body, slot, moduleType, stormFraction) * veinMult
                for ((resource, amount) in def.inputsPerSec) {
                    rates[resource] = (rates[resource] ?: 0.0) - amount * mult
                }
                for ((resource, amount) in def.outputsPerSec) {
                    rates[resource] = (rates[resource] ?: 0.0) + amount * outputMult
                }
            }
        }
        return rates
    }

    fun globalProductionMultiplier(state: GameState): Double {
        val overdriveMult = if (state.overdrive.isActive) OVERDRIVE_MULTIPLIER else 1.0
        val techMult = if (TechChoiceId.ORBITAL_NANOFAB in state.selectedTechs) NANOFAB_BONUS else 1.0
        return overdriveMult * state.prestige.productionMultiplier *
            state.currentSystem.resourceRichnessBonus * techMult *
            DysonMilestones.outputMultiplier(state.dyson) *
            FtlPrestige.outputMultiplier(state)
    }

    private fun advanceSingleBody(
        body: BodyState,
        state: GameState,
        deltaSec: Double,
        globalMult: Double
    ): BodyState {
        val budget = ThrottleCalculator.computeBodyBudget(body, state, deltaSec)
        val pool = body.stockpiles.toMutableMap()
        val tick =
            TickContext(
                state = state,
                deltaSec = deltaSec,
                storageCap = budget.storageCap,
                rateFactor = budget.throttleFactor * globalMult * deltaSec,
                stormFraction = BodyRules.stormFraction(body.id, state, deltaSec),
                veinUsed = body.veinUsedSec.toMutableMap()
            )
        refillIdleVeins(body, tick)
        for (stageType in stageOrder) {
            applyStage(body, stageType, pool, tick)
        }

        // Production never fills past the cap, but stock already above it (refunds, a dismantled silo) is kept.
        val sanitized =
            pool.mapValues { (resource, value) ->
                val limit = max(budget.storageCap, body.stockpiles[resource] ?: 0.0)
                if (value.isNaN() || value < 0.0) 0.0 else min(value, limit)
            }
        return body.copy(stockpiles = sanitized, veinUsedSec = tick.veinUsed)
    }

    private class TickContext(
        val state: GameState,
        val deltaSec: Double,
        val storageCap: Double,
        val rateFactor: Double,
        val stormFraction: Double,
        val veinUsed: MutableMap<Int, Double>
    )

    /**
     * Ring links and storms raise what a module makes, never what it eats. A bonus that also raised its appetite could
     * starve the rest of the chain, so a good neighbour would sometimes hurt.
     */
    private fun outputBoost(
        body: BodyState,
        slot: RingSlot,
        type: ModuleType,
        stormFraction: Double
    ): Double = RingAdjacency.slotMultiplier(body, slot.index) * BodyRules.stormOutputFactor(type, stormFraction)

    private fun applyStage(
        body: BodyState,
        stageType: ModuleType,
        pool: MutableMap<ResourceType, Double>,
        tick: TickContext
    ) {
        val def = Catalog.moduleDef(stageType)
        for (slot in body.slots) {
            if (slot.moduleType == stageType && slot.level > 0) {
                val rateScale = Catalog.productionLevelScale(slot.level) * tick.rateFactor
                val inputFraction = computeInputAvailability(def.inputsPerSec, pool, rateScale)
                if (inputFraction > 0.0) {
                    val inputScale = rateScale * inputFraction
                    val worked = inputScale + mineVein(body, slot, pool, rateScale, tick)
                    val boost = outputBoost(body, slot, stageType, tick.stormFraction)
                    applyModuleIO(def, pool, inputScale, worked * boost)
                }
            }
        }
    }

    /** Extra output from a rich vein. A miner facing full storage leaves the vein alone. */
    private fun mineVein(
        body: BodyState,
        slot: RingSlot,
        pool: Map<ResourceType, Double>,
        rateScale: Double,
        tick: TickContext
    ): Double {
        val type = slot.moduleType
        if (type == null || !BodyRules.minesVein(body.id, type)) return 0.0
        val storageFull = Catalog.moduleDef(type).outputsPerSec.keys.all { (pool[it] ?: 0.0) >= tick.storageCap }
        if (storageFull) return 0.0
        val used = tick.veinUsed[slot.index] ?: 0.0
        val mined = min(rateScale, (BodyRules.veinCapacitySec(tick.state, slot.index) - used).coerceAtLeast(0.0))
        tick.veinUsed[slot.index] = used + mined
        return mined * BodyRules.VEIN_OUTPUT_BONUS
    }

    private fun refillIdleVeins(
        body: BodyState,
        tick: TickContext
    ) {
        if (tick.veinUsed.isEmpty()) return
        for ((index, used) in tick.veinUsed.toMap()) {
            if (!BodyRules.minesVein(body.id, body.slots.getOrNull(index)?.moduleType)) {
                val capacity = BodyRules.veinCapacitySec(tick.state, index)
                tick.veinUsed[index] = (used - capacity * tick.deltaSec / BodyRules.VEIN_REFILL_SEC).coerceAtLeast(0.0)
            }
        }
    }

    private fun applyModuleIO(
        def: ModuleDefinition,
        pool: MutableMap<ResourceType, Double>,
        inputScale: Double,
        outputScale: Double
    ) {
        for ((res, rate) in def.inputsPerSec) {
            pool[res] = ((pool[res] ?: 0.0) - rate * inputScale).coerceAtLeast(0.0)
        }
        for ((res, rate) in def.outputsPerSec) {
            pool[res] = (pool[res] ?: 0.0) + rate * outputScale
        }
    }

    private fun computeInputAvailability(
        inputs: Map<ResourceType, Double>,
        pool: Map<ResourceType, Double>,
        rateScale: Double
    ): Double {
        if (inputs.isEmpty()) return 1.0
        var availability = 1.0
        for ((res, rate) in inputs) {
            val needed = rate * rateScale
            if (needed <= 0.0) continue
            val have = (pool[res] ?: 0.0).coerceAtLeast(0.0)
            availability = min(availability, have / needed)
        }
        return availability.coerceIn(0.0, 1.0)
    }
}
