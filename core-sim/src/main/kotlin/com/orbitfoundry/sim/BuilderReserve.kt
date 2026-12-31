package com.orbitfoundry.sim

import kotlin.math.min

/**
 * Factories leave enough in stock to raise the building that would fix a shortage. Without this, smelters that eat
 * every bit of ore would make the next extractor level impossible to afford, forever.
 */
object BuilderReserve {
    /** While the reserve is still filling, this much of what is made goes into it. */
    private const val FILL_SHARE = 0.25

    private const val MAX_STORAGE_SHARE = 0.5
    private val essentials = setOf(ModuleType.SOLAR_ARRAY, ModuleType.RADIATOR_FIN)

    fun target(
        body: BodyState,
        resource: ResourceType
    ): Double {
        val keepers = essentials + setOfNotNull(Catalog.producerOf(resource))
        val lowest =
            body.builtPads()
                .filter { it.level < Catalog.MAX_LEVEL && it.activeType in keepers }
                .groupBy { it.activeType }
                .values.map { same -> same.minBy { it.level } }
        val needed =
            lowest.maxOfOrNull { pad ->
                pad.activeType?.let { Modernization.costForLevel(it, pad.level + 1, body.id)[resource] } ?: 0.0
            } ?: 0.0
        return min(needed, CommonSilo.spaceFor(body.silo, resource) * MAX_STORAGE_SHARE)
    }

    /** What factories may not touch this tick, given the stock before it and everything made during it. */
    fun held(
        target: Double,
        stockBefore: Double,
        made: Double
    ): Double = min(target, stockBefore + made * FILL_SHARE)
}
