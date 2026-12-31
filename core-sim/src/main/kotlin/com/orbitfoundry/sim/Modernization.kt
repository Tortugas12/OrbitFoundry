package com.orbitfoundry.sim

import kotlin.math.ceil
import kotlin.math.pow

/**
 * What Earth knows ends at [LAST_OLD_LEVEL]. Every level above it takes Helium-3 from the Moon, and turns the old
 * building into one that looks like those up there. So the Moon always has something to do for Earth.
 */
object Modernization {
    const val LAST_OLD_LEVEL = 10
    private const val FIRST_PRICE = 100.0

    fun costForLevel(
        type: ModuleType,
        level: Int,
        bodyId: BodyId
    ): Map<ResourceType, Double> = Catalog.moduleCostForLevel(type, level) + helium(level, bodyId)

    fun siloCostForLevel(
        level: Int,
        bodyId: BodyId
    ): Map<ResourceType, Double> = CommonSilo.costForLevel(level) + helium(level, bodyId)

    /** Whether going up to this level is the step that needs the Moon. */
    fun needsHelium(
        level: Int,
        bodyId: BodyId
    ): Boolean = bodyId == BodyId.EARTH && level in LAST_OLD_LEVEL + 1..Catalog.MAX_LEVEL

    /** Follows from what was paid, so buildings that were higher before keep their old look until the next level. */
    fun isModern(
        pad: Pad,
        bodyId: BodyId
    ): Boolean =
        bodyId != BodyId.EARTH || pad.activeType == ModuleType.FUSION_REACTOR ||
            (pad.investedCost[ResourceType.HELIUM3] ?: 0.0) > 0.0

    fun isModern(body: BodyState): Boolean = body.id != BodyId.EARTH || body.silo.isModern

    /** Nobody should be told to buy what can't be had yet. */
    fun isWithinReach(
        state: GameState,
        action: SimInputEvent
    ): Boolean = state.body(BodyId.MOON).unlocked || ResourceType.HELIUM3 !in ActionProcessor.costOf(state, action)

    private fun helium(
        level: Int,
        bodyId: BodyId
    ): Map<ResourceType, Double> {
        if (!needsHelium(level, bodyId)) return emptyMap()
        val steps = level - LAST_OLD_LEVEL - 1
        return mapOf(ResourceType.HELIUM3 to ceil(FIRST_PRICE * Catalog.COST_GROWTH_FACTOR.pow(steps)))
    }
}
