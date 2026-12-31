package com.orbitfoundry.sim

import kotlin.math.max
import kotlin.math.min

data class BodyBudget(
    val bodyId: BodyId,
    val powerProduced: Double,
    val powerDemand: Double,
    val coolingCapacity: Double,
    val heatGenerated: Double,
    val powerRatio: Double,
    val thermalRatio: Double,
    val powerThrottle: Double,
    val thermalThrottle: Double,
    val throttleFactor: Double,
    val storageCap: Double,
    val launchPadCount: Int,
    val statusHealth: StatusHealth
)

object ThrottleCalculator {
    const val THROTTLE_MIN_FLOOR = 0.25
    const val MAX_REPORTED_RATIO = 2.0

    private const val BASE_PASSIVE_COOLING = 8.0
    private const val HELIUM3_FUSION_BONUS = 1.25
    private const val CRYO_SINK_BONUS = 1.25
    private const val SILICA_COOLING_BONUS = 1.20
    private const val SOLAR_TECH_BONUS = 1.25
    private const val FUSION_TECH_COOLING_FACTOR = 0.70
    private const val TIER_3 = 3
    private const val TIER_4 = 4
    private const val TIER_2_STORAGE_SCALE = 1.2
    private const val TIER_3_STORAGE_SCALE = 1.5
    private const val TIER_4_STORAGE_SCALE = 1.8
    private const val TIER_5_STORAGE_SCALE = 2.2

    fun planetTierStorageScale(tier: Int): Double =
        when {
            tier <= 1 -> 1.0
            tier == 2 -> TIER_2_STORAGE_SCALE
            tier == TIER_3 -> TIER_3_STORAGE_SCALE
            tier == TIER_4 -> TIER_4_STORAGE_SCALE
            else -> TIER_5_STORAGE_SCALE
        }

    fun effectiveStorageCap(
        body: BodyState,
        state: GameState
    ): Double {
        val baseScaled =
            Catalog.BASE_STORAGE_CAP *
                planetTierStorageScale(state.scaledBaseStorageTier) *
                RetroRingSupport.storageScale(state)
        var siloLevels = 0
        var siloAdditive = 0.0
        for (slot in body.slots) {
            val moduleType = slot.moduleType
            if (moduleType != null && slot.level > 0) {
                val bonus = Catalog.moduleDef(moduleType).storageBonus
                if (bonus > 0.0) {
                    siloLevels += slot.level
                    siloAdditive += bonus * slot.level
                }
            }
        }
        val headroomMult = 1.0 + siloLevels * Catalog.SILO_HEADROOM_PER_LEVEL
        return baseScaled * headroomMult + siloAdditive
    }

    fun computeRatio(
        supply: Double,
        demand: Double
    ): Double {
        if (demand.isNaN() || demand <= 0.0) {
            return 1.0
        }
        if (supply.isNaN() || supply < 0.0) {
            return 0.0
        }
        if (supply.isInfinite()) {
            return MAX_REPORTED_RATIO
        }
        val raw = supply / demand
        return if (raw.isNaN() || raw < 0.0) 0.0 else raw
    }

    fun computeSoftThrottleFromRatio(ratio: Double): Double {
        if (ratio.isNaN() || ratio <= 0.0) {
            return THROTTLE_MIN_FLOOR
        }
        if (ratio.isInfinite() || ratio >= 1.0) {
            return 1.0
        }
        return ratio.coerceIn(THROTTLE_MIN_FLOOR, 1.0)
    }

    /** [intervalSec] averages weather over the coming tick; zero gives the budget at this instant. */
    fun computeBodyBudget(
        body: BodyState,
        state: GameState,
        intervalSec: Double = 0.0
    ): BodyBudget {
        val bodyDef = Catalog.bodyDef(body.id)
        val accum = accumulateSlotStats(body, bodyDef, state, intervalSec)
        val builtCooling =
            BASE_PASSIVE_COOLING * bodyDef.coolingMultiplier +
                accum.coolingProvided *
                silicaCoolingMultiplier(body) *
                RetroUpgrades.marsCoolingMultiplier(body.id, state)
        val coolingAdjusted = if (bodyDef.freeCooling) max(builtCooling, accum.heatGenerated) else builtCooling
        val powerRatio = computeRatio(accum.powerProduced, accum.powerDemand)
        val thermalRatio = computeRatio(coolingAdjusted, accum.heatGenerated)
        val powerThrottle = computeSoftThrottleFromRatio(powerRatio)
        val thermalThrottle = computeSoftThrottleFromRatio(thermalRatio)
        val throttleFactor = min(powerThrottle, thermalThrottle).coerceIn(THROTTLE_MIN_FLOOR, 1.0)
        val holdingCargo = hasHoldingRoute(body.id, state)

        val status = resolveStatusHealth(powerRatio, thermalRatio, holdingCargo)
        val baseScaled =
            Catalog.BASE_STORAGE_CAP *
                planetTierStorageScale(state.scaledBaseStorageTier) *
                RetroRingSupport.storageScale(state)
        val storageCap =
            baseScaled * (1.0 + accum.siloLevels * Catalog.SILO_HEADROOM_PER_LEVEL) + accum.siloAdditive
        return BodyBudget(
            bodyId = body.id,
            powerProduced = accum.powerProduced,
            powerDemand = accum.powerDemand,
            coolingCapacity = coolingAdjusted,
            heatGenerated = accum.heatGenerated,
            powerRatio = powerRatio,
            thermalRatio = thermalRatio,
            powerThrottle = powerThrottle,
            thermalThrottle = thermalThrottle,
            throttleFactor = throttleFactor,
            storageCap = storageCap,
            launchPadCount = accum.launchPads,
            statusHealth = status
        )
    }

    private data class SlotAccumulator(
        var powerProduced: Double = 0.0,
        var powerDemand: Double = 0.0,
        var heatGenerated: Double = 0.0,
        var coolingProvided: Double = 0.0,
        var siloLevels: Int = 0,
        var siloAdditive: Double = 0.0,
        var launchPads: Int = 0
    )

    private data class SlotContext(
        val bodyDef: BodyDefinition,
        val solarBonus: Double,
        val hasHelium3: Boolean,
        val hasCryo: Boolean,
        val solarTech: Double,
        val fusionHeatTech: Double,
        val retroFusionPower: Double,
        val retroSolarPower: Double,
        val retroHeatMult: Double,
        val ftlSolarMult: Double
    )

    private fun accumulateSlotStats(
        body: BodyState,
        bodyDef: BodyDefinition,
        state: GameState,
        intervalSec: Double
    ): SlotAccumulator {
        val acc = SlotAccumulator()
        val stormFraction = BodyRules.stormFraction(body.id, state, intervalSec)
        val stormSolar = 1.0 - stormFraction * (1.0 - RetroUpgrades.marsStormSolarFactor(state))
        val ctx =
            SlotContext(
                bodyDef = bodyDef,
                solarBonus =
                    state.currentSystem.solarBonus * DysonMilestones.solarMultiplier(state.dyson) * stormSolar,
                hasHelium3 = (body.stockpiles[ResourceType.HELIUM3] ?: 0.0) > 0.0,
                hasCryo = (body.stockpiles[ResourceType.CRYO_ICE] ?: 0.0) > 0.0,
                solarTech = if (TechChoiceId.SOLAR_SUPERCONDUCTORS in state.selectedTechs) SOLAR_TECH_BONUS else 1.0,
                fusionHeatTech =
                    if (TechChoiceId.MAGNETIC_CONFINEMENT in state.selectedTechs) {
                        FUSION_TECH_COOLING_FACTOR
                    } else {
                        1.0
                    },
                retroFusionPower = RetroUpgrades.fusionPowerMultiplier(body.id, state),
                retroSolarPower = RetroUpgrades.solarOutputMultiplier(body.id, state),
                retroHeatMult = RetroUpgrades.heatGenerationMultiplier(state),
                ftlSolarMult = FtlPrestige.solarMultiplier(state)
            )
        for (slot in body.slots) {
            if (slot.moduleType != null && slot.level > 0) {
                addSlotContribution(acc, slot, ctx, RingAdjacency.slotMultiplier(body, slot.index))
            }
        }
        return acc
    }

    private fun addSlotContribution(
        acc: SlotAccumulator,
        slot: RingSlot,
        ctx: SlotContext,
        linkMult: Double
    ) {
        val moduleType = slot.moduleType ?: return
        val def = Catalog.moduleDef(moduleType)
        val utilityScale = Catalog.utilityLevelScale(slot.level)
        val solarMult =
            if (moduleType == ModuleType.SOLAR_ARRAY) {
                ctx.bodyDef.solarMultiplier * ctx.solarBonus * ctx.solarTech * ctx.retroSolarPower * ctx.ftlSolarMult
            } else {
                1.0
            }
        val fusionMult =
            if (moduleType == ModuleType.FUSION_REACTOR) {
                val he3Bonus = if (ctx.hasHelium3) HELIUM3_FUSION_BONUS else 1.0
                he3Bonus * ctx.retroFusionPower
            } else {
                1.0
            }
        val heatMult =
            (if (moduleType == ModuleType.FUSION_REACTOR) ctx.fusionHeatTech else 1.0) * ctx.retroHeatMult
        val coolingLinkMult = if (RingAdjacency.isCooler(moduleType)) linkMult else 1.0
        val cryoMult = if (moduleType == ModuleType.CRYO_SINK && ctx.hasCryo) CRYO_SINK_BONUS else 1.0

        acc.powerProduced += def.powerProduced * utilityScale * solarMult * fusionMult * linkMult
        acc.powerDemand += def.powerDemand * utilityScale * ctx.bodyDef.powerDemandMultiplier
        acc.heatGenerated += def.heatGenerated * utilityScale * heatMult
        acc.coolingProvided += def.coolingProvided * utilityScale * cryoMult * coolingLinkMult
        if (def.storageBonus > 0.0) {
            acc.siloLevels += slot.level
            acc.siloAdditive += def.storageBonus * slot.level
        }
        if (moduleType == ModuleType.LAUNCH_PAD) {
            acc.launchPads += 1
        }
    }

    private fun silicaCoolingMultiplier(body: BodyState): Double {
        val hasSilica = (body.stockpiles[ResourceType.SILICA] ?: 0.0) > 0.0
        return if (body.id == BodyId.MARS && hasSilica) SILICA_COOLING_BONUS else 1.0
    }

    private fun hasHoldingRoute(
        bodyId: BodyId,
        state: GameState
    ): Boolean = state.routes.any { it.holding && it.sourceBody == bodyId }

    private fun resolveStatusHealth(
        powerRatio: Double,
        thermalRatio: Double,
        holdingCargo: Boolean
    ): StatusHealth {
        val lowPower = powerRatio < 1.0
        val highHeat = thermalRatio < 1.0
        return when {
            lowPower && highHeat -> StatusHealth.BOTH_THROTTLED
            lowPower -> StatusHealth.POWER_SOFT_THROTTLED
            highHeat -> StatusHealth.HEAT_SOFT_THROTTLED
            holdingCargo -> StatusHealth.HOLDING_CARGO
            else -> StatusHealth.BALANCED
        }
    }
}
