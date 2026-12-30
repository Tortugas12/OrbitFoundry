package com.orbitfoundry.sim

import kotlin.math.max
import kotlin.math.min

object BodyProductionStep {
    const val OVERDRIVE_MULTIPLIER = 1.5
    private const val NANOFAB_BONUS = 1.25

    private val stageOrder: List<ModuleType> =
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
        val rates = mutableMapOf<ResourceType, Double>()
        for (slot in body.slots) {
            val moduleType = slot.moduleType
            if (moduleType != null && slot.level > 0) {
                val def = Catalog.moduleDef(moduleType)
                val mult = Catalog.productionLevelScale(slot.level) * budget.throttleFactor * globalMult
                for ((resource, amount) in def.inputsPerSec) {
                    rates[resource] = (rates[resource] ?: 0.0) - amount * mult
                }
                for ((resource, amount) in def.outputsPerSec) {
                    rates[resource] = (rates[resource] ?: 0.0) + amount * mult
                }
            }
        }
        return rates
    }

    fun globalProductionMultiplier(state: GameState): Double {
        val overdriveMult = if (state.overdrive.isActive) OVERDRIVE_MULTIPLIER else 1.0
        val techMult = if (TechChoiceId.ORBITAL_NANOFAB in state.selectedTechs) NANOFAB_BONUS else 1.0
        return overdriveMult * state.prestige.productionMultiplier *
            state.currentSystem.resourceRichnessBonus * techMult
    }

    private fun advanceSingleBody(
        body: BodyState,
        state: GameState,
        deltaSec: Double,
        globalMult: Double
    ): BodyState {
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val pool = body.stockpiles.toMutableMap()

        for (stageType in stageOrder) {
            applyStage(body, stageType, pool, deltaSec, budget, globalMult)
        }

        // Production never fills past the cap, but stock already above it (refunds, a dismantled silo) is kept.
        val sanitized =
            pool.mapValues { (resource, value) ->
                val limit = max(budget.storageCap, body.stockpiles[resource] ?: 0.0)
                if (value.isNaN() || value < 0.0) 0.0 else min(value, limit)
            }
        return body.copy(stockpiles = sanitized)
    }

    private fun applyStage(
        body: BodyState,
        stageType: ModuleType,
        pool: MutableMap<ResourceType, Double>,
        deltaSec: Double,
        budget: BodyBudget,
        globalMult: Double
    ) {
        val def = Catalog.moduleDef(stageType)
        for (slot in body.slots) {
            if (slot.moduleType == stageType && slot.level > 0) {
                val rateScale = Catalog.productionLevelScale(slot.level) * budget.throttleFactor * globalMult * deltaSec
                val inputFraction = computeInputAvailability(def.inputsPerSec, pool, rateScale)
                if (inputFraction > 0.0) {
                    applyModuleIO(def, pool, rateScale * inputFraction)
                }
            }
        }
    }

    private fun applyModuleIO(
        def: ModuleDefinition,
        pool: MutableMap<ResourceType, Double>,
        appliedScale: Double
    ) {
        for ((res, rate) in def.inputsPerSec) {
            pool[res] = ((pool[res] ?: 0.0) - rate * appliedScale).coerceAtLeast(0.0)
        }
        for ((res, rate) in def.outputsPerSec) {
            pool[res] = (pool[res] ?: 0.0) + rate * appliedScale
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
