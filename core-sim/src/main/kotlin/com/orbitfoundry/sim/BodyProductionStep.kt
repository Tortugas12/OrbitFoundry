package com.orbitfoundry.sim

import kotlin.math.max
import kotlin.math.min

object BodyProductionStep {
    const val OVERDRIVE_MULTIPLIER = 1.5

    /** Raw materials first, so one tick can carry ore all the way to hulls. */
    val stageOrder: List<ModuleType> =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.FUEL_REFINERY,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD
        )

    fun advanceBodies(
        state: GameState,
        deltaSec: Double
    ): Map<BodyId, BodyState> =
        if (deltaSec <= 0.0) {
            state.bodies
        } else {
            state.bodies.mapValues { (_, body) -> if (body.unlocked) advanceBody(body, state, deltaSec) else body }
        }

    /** What the planet makes and uses at this moment if no building runs out of input. */
    fun computeNetRatesPerSec(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        if (!body.unlocked) return emptyMap()
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val rates = mutableMapOf<ResourceType, Double>()
        for (pad in body.builtPads()) {
            val def = pad.activeType?.let { Catalog.moduleDef(it) } ?: continue
            val work = workRate(body, pad, budget) * globalMultiplier(state)
            val boost = DistrictLinks.outputMultiplier(body, pad.index)
            for ((resource, amount) in def.inputsPerSec) {
                rates[resource] = (rates[resource] ?: 0.0) - amount * work
            }
            for ((resource, amount) in def.outputsPerSec) {
                rates[resource] = (rates[resource] ?: 0.0) + amount * work * boost
            }
        }
        return rates
    }

    /** How fast the stock really changes right now, with shortages and full storage counted in. */
    fun observedRatesPerSec(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        if (!body.unlocked) return emptyMap()
        val after = advanceBody(body, state, deltaSec = 1.0)
        return ResourceType.entries.associateWith { after.stock(it) - body.stock(it) }
    }

    /** For each building, how much of its full speed it really works at right now. 0 means it stands still. */
    fun activity(
        body: BodyState,
        state: GameState
    ): Map<Int, Double> {
        if (!body.unlocked) return emptyMap()
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val fed = mutableMapOf<Int, Double>()
        advanceBody(body, state, deltaSec = 1.0) { pad, share -> fed[pad] = share }
        return body.builtPads().associate { pad ->
            val def = Catalog.moduleDef(checkNotNull(pad.activeType))
            val district = Districts.districtOf(body.id, pad.index)
            val speed = district?.let { budget.throttleFor(it) } ?: 1.0
            val hasNoRoom =
                def.inputsPerSec.isEmpty() && def.outputsPerSec.keys.all { body.stock(it) >= budget.storageCap }
            pad.index to
                when {
                    def.powerProduced > 0.0 -> 1.0
                    def.coolingProvided > 0.0 -> coolingShare(budget.districts[district])
                    def.outputsPerSec.isEmpty() || hasNoRoom -> 0.0
                    else -> speed * (fed[pad.index] ?: 0.0)
                }
        }
    }

    private fun coolingShare(district: DistrictBudget?): Double =
        if (district == null || district.cooling <= 0.0) 0.0 else (district.heat / district.cooling).coerceIn(0.0, 1.0)

    fun globalMultiplier(state: GameState): Double = if (state.overdrive.isActive) OVERDRIVE_MULTIPLIER else 1.0

    private fun workRate(
        body: BodyState,
        pad: Pad,
        budget: BodyBudget
    ): Double {
        val throttle = Districts.districtOf(body.id, pad.index)?.let { budget.throttleFor(it) } ?: 1.0
        return Catalog.outputScale(pad.level) * throttle
    }

    private fun advanceBody(
        body: BodyState,
        state: GameState,
        deltaSec: Double,
        onRun: (padIndex: Int, fedShare: Double) -> Unit = { _, _ -> }
    ): BodyState {
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val tickScale = globalMultiplier(state) * deltaSec
        val pool = body.stockpiles.toMutableMap()
        val held = mutableMapOf<ResourceType, Double>()
        for (stage in stageOrder) {
            // Whatever makes a resource runs before anything that uses it, so all of this tick's output is in by now.
            for (resource in Catalog.moduleDef(stage).inputsPerSec.keys) {
                held.getOrPut(resource) {
                    val stock = body.stock(resource)
                    val target = BuilderReserve.target(body, resource, budget.storageCap)
                    BuilderReserve.held(target, stock, (pool[resource] ?: 0.0) - stock)
                }
            }
            for (pad in body.pads.filter { it.activeType == stage }) {
                onRun(pad.index, runPad(body, pad, pool, held, workRate(body, pad, budget) * tickScale))
            }
        }
        // Production never fills past the cap, but stock already above it (refunds, a dismantled silo) is kept.
        val capped =
            pool.mapValues { (resource, value) ->
                val limit = max(budget.storageCap, body.stock(resource))
                if (value.isNaN() || value < 0.0) 0.0 else min(value, limit)
            }
        return body.copy(stockpiles = capped)
    }

    /** Returns which share of its materials the building got. */
    private fun runPad(
        body: BodyState,
        pad: Pad,
        pool: MutableMap<ResourceType, Double>,
        held: Map<ResourceType, Double>,
        work: Double
    ): Double {
        val def = pad.activeType?.let { Catalog.moduleDef(it) } ?: return 0.0
        val fed =
            def.inputsPerSec.entries.minOfOrNull { (resource, rate) ->
                val needed = rate * work
                val free = (pool[resource] ?: 0.0) - (held[resource] ?: 0.0)
                if (needed <= 0.0) 1.0 else (free / needed).coerceIn(0.0, 1.0)
            } ?: 1.0
        val done = work * fed
        val boost = DistrictLinks.outputMultiplier(body, pad.index)
        for ((resource, rate) in def.inputsPerSec) {
            pool[resource] = ((pool[resource] ?: 0.0) - rate * done).coerceAtLeast(0.0)
        }
        for ((resource, rate) in def.outputsPerSec) {
            pool[resource] = (pool[resource] ?: 0.0) + rate * done * boost
        }
        return fed
    }
}
