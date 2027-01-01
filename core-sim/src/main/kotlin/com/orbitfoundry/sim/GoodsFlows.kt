package com.orbitfoundry.sim

import kotlin.math.abs
import kotlin.math.min

/** What one building makes and uses per second. */
data class Workload(
    val padIndex: Int,
    val made: Map<ResourceType, Double>,
    val used: Map<ResourceType, Double>
)

/** Goods on their way from one place to another. Null stands for the common silo. */
data class GoodsRoute(
    val from: Int?,
    val to: Int?,
    val resource: ResourceType,
    val perSec: Double
)

/**
 * Works out where everything goes. Within a district the makers feed the users directly. What is left over rides on to
 * the silo, and what is missing comes from there, also between districts.
 */
object GoodsFlows {
    private const val WORTH_SHOWING = 1e-6

    /** Every building that sends or fetches goods, also while it stands still. */
    fun connectedPads(body: BodyState): Set<Int> =
        body.builtPads()
            .filter { pad ->
                val def = Evolutions.workingDef(pad)
                pad.activeType == ModuleType.LAUNCH_PAD ||
                    !def?.outputsPerSec.isNullOrEmpty() ||
                    !def?.inputsPerSec.isNullOrEmpty()
            }.map { it.index }
            .toSet()

    fun of(
        body: BodyState,
        state: GameState
    ): List<GoodsRoute> {
        val factoryLoads = BodyProductionStep.workloads(body, state)
        val padLoads = launchPadWorkloads(body, state)
        return (factoryLoads + padLoads)
            .groupBy { Districts.districtOf(body.id, it.padIndex) }
            .values.flatMap { neighbors ->
                val traded = neighbors.flatMap { it.made.keys + it.used.keys }.distinct().sorted()
                traded.flatMap { within(neighbors, it) }
            }.filter { it.perSec > WORTH_SHOWING }
    }

    private fun launchPadWorkloads(
        body: BodyState,
        state: GameState
    ): List<Workload> {
        val unloading = Shipping.activeUnloadRates(body, state)
        return body.pads
            .filter { it.activeType == ModuleType.LAUNCH_PAD }
            .mapNotNull { pad ->
                val used = Shipping.activeLoadRates(body, pad, state)
                val made = unloading[pad.index].orEmpty()
                if (used.isEmpty() && made.isEmpty()) null else Workload(pad.index, made = made, used = used)
            }
    }

    private fun within(
        neighbors: List<Workload>,
        resource: ResourceType
    ): List<GoodsRoute> {
        val offered = amounts(neighbors) { it.made[resource] }
        val wanted = amounts(neighbors) { it.used[resource] }
        val pairs = offered.keys.flatMap { from -> wanted.keys.map { to -> from to to } }
        val direct =
            pairs.sortedBy { (from, to) -> abs(from - to) }.map { (from, to) ->
                val amount = min(offered.getValue(from), wanted.getValue(to))
                offered[from] = offered.getValue(from) - amount
                wanted[to] = wanted.getValue(to) - amount
                GoodsRoute(from, to, resource, amount)
            }
        val stored = offered.map { (from, amount) -> GoodsRoute(from, null, resource, amount) }
        val fetched = wanted.map { (to, amount) -> GoodsRoute(null, to, resource, amount) }
        return direct + stored + fetched
    }

    private fun amounts(
        neighbors: List<Workload>,
        of: (Workload) -> Double?
    ): MutableMap<Int, Double> {
        val found = mutableMapOf<Int, Double>()
        for (load in neighbors) of(load)?.let { found[load.padIndex] = it }
        return found
    }
}
