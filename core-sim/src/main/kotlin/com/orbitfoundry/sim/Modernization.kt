package com.orbitfoundry.sim

import kotlin.math.ceil
import kotlin.math.pow

/**
 * What a world knows on its own ends at [LAST_OLD_LEVEL]. The levels above it take what the newer worlds have, one
 * after the other: on Earth first Helium-3 and then Silica, on the Moon Silica right away. Each one turns the building
 * into one that looks like those out there. So a new world always has something to do for all the older ones.
 */
object Modernization {
    const val LAST_OLD_LEVEL = 10

    /** So many levels go to one world before the next takes over. The newest one keeps the rest. */
    private const val LEVELS_PER_WORLD = 4
    private const val FIRST_PRICE = 100.0

    /** What each new world adds, in the order the crew gets there. */
    private val materials: List<Pair<BodyId, ResourceType>> =
        listOf(
            BodyId.MOON to ResourceType.HELIUM3,
            BodyId.MARS to ResourceType.SILICA,
            BodyId.BELT to ResourceType.TITANIUM,
            BodyId.EUROPA to ResourceType.CRYO_ICE
        )

    fun costForLevel(
        type: ModuleType,
        level: Int,
        bodyId: BodyId
    ): Map<ResourceType, Double> = Catalog.moduleCostForLevel(type, level) + materialPrice(level, bodyId)

    fun siloCostForLevel(
        level: Int,
        bodyId: BodyId
    ): Map<ResourceType, Double> = CommonSilo.costForLevel(level) + materialPrice(level, bodyId)

    /** The world whose material the step up to this level takes, or null if it needs none. */
    fun sourceFor(
        level: Int,
        bodyId: BodyId
    ): BodyId? {
        val newer = materials.filter { (world, _) -> world > bodyId }
        if (level !in LAST_OLD_LEVEL + 1..Catalog.MAX_LEVEL || newer.isEmpty()) return null
        return newer[((level - LAST_OLD_LEVEL - 1) / LEVELS_PER_WORLD).coerceAtMost(newer.lastIndex)].first
    }

    /** What only this world has for the others, or null for one without anything new. */
    fun materialOf(world: BodyId): ResourceType? = materials.firstOrNull { it.first == world }?.second

    /** The world a building looks like. Follows from what was paid, so it changes with the upgrade and not before. */
    fun lookOf(
        pad: Pad,
        bodyId: BodyId
    ): BodyId {
        // Paid for being built, not for being improved.
        val own = pad.activeType?.let { Catalog.moduleDef(it).baseCost.keys }.orEmpty()
        val improved =
            materials.lastOrNull { (_, material) -> material !in own && (pad.investedCost[material] ?: 0.0) > 0.0 }
        val reactor = BodyId.MOON.takeIf { pad.activeType == ModuleType.FUSION_REACTOR }
        return listOfNotNull(bodyId, improved?.first, reactor).max()
    }

    /** The world a common silo looks like. */
    fun lookOf(body: BodyState): BodyId {
        val improved = body.silo.look ?: BodyId.MOON.takeIf { body.silo.isModern }
        return listOfNotNull(body.id, improved).max()
    }

    /** Nobody should be told to buy what can't be had yet. */
    fun isWithinReach(
        state: GameState,
        action: SimInputEvent
    ): Boolean =
        ActionProcessor.costOf(state, action).keys.all { resource ->
            Catalog.worldsOf(resource).any { state.body(it).unlocked }
        }

    private fun materialPrice(
        level: Int,
        bodyId: BodyId
    ): Map<ResourceType, Double> {
        val material = sourceFor(level, bodyId)?.let { materialOf(it) } ?: return emptyMap()
        val steps = level - LAST_OLD_LEVEL - 1
        return mapOf(material to ceil(FIRST_PRICE * Catalog.COST_GROWTH_FACTOR.pow(steps)))
    }
}
