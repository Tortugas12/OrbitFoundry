package com.orbitfoundry.sim

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class BoostShuttleReward(
    val targetBody: BodyId,
    val delivered: Map<ResourceType, Double>,
    val wasCapped: Boolean,
    val nextRngState: Long
)

object BoostShuttleCalculator {
    private const val MIN_MINUTES = 15.0
    private const val MAX_MINUTES = 30.0
    private const val SECONDS_PER_MINUTE = 60.0
    private const val STARTER_ORE_FLOOR = 60.0
    private const val STARTER_ALLOY_FLOOR = 25.0
    private const val BOTTLENECK_BURST_MINUTES = 20.0
    private const val BOTTLENECK_FALLBACK_BURST = 80.0

    fun calculate(state: GameState): BoostShuttleReward {
        val (roll, nextRng) = DeterministicRng.nextDouble(state.rngState)
        val durationSec = (MIN_MINUTES + roll * (MAX_MINUTES - MIN_MINUTES)) * SECONDS_PER_MINUTE
        val earth = state.bodies.getValue(BodyId.EARTH)
        val earthRates = BodyProductionStep.computeNetRatesPerSec(earth, state)
        val prestigeMult = state.prestige.productionMultiplier

        val rawReward = mutableMapOf<ResourceType, Double>()
        for ((resource, rate) in earthRates) {
            if (rate > 0.0 && rate.isFinite()) {
                rawReward[resource] = ceil(rate * durationSec)
            }
        }
        rawReward[ResourceType.ORE] =
            max(rawReward[ResourceType.ORE] ?: 0.0, ceil(STARTER_ORE_FLOOR * prestigeMult))
        rawReward[ResourceType.ALLOYS] =
            max(rawReward[ResourceType.ALLOYS] ?: 0.0, ceil(STARTER_ALLOY_FLOOR * prestigeMult))

        val bottleneck = findBottleneckResource(earth, state, earthRates)
        if (bottleneck != null) {
            val baseRate = max(0.5, kotlin.math.abs(earthRates[bottleneck] ?: 0.0))
            val burst =
                max(
                    BOTTLENECK_FALLBACK_BURST * prestigeMult,
                    ceil(baseRate * BOTTLENECK_BURST_MINUTES * SECONDS_PER_MINUTE)
                )
            rawReward[bottleneck] = max(rawReward[bottleneck] ?: 0.0, burst)
        }

        val cap = ThrottleCalculator.effectiveStorageCap(earth, state)
        val (delivered, wasCapped) = clampToStorage(earth, rawReward, cap)
        return BoostShuttleReward(
            targetBody = BodyId.EARTH,
            delivered = delivered,
            wasCapped = wasCapped,
            nextRngState = nextRng
        )
    }

    private fun clampToStorage(
        earth: BodyState,
        rawReward: Map<ResourceType, Double>,
        cap: Double
    ): Pair<Map<ResourceType, Double>, Boolean> {
        val delivered = mutableMapOf<ResourceType, Double>()
        var wasCapped = false
        for ((resource, amount) in rawReward) {
            if (amount <= 0.0) continue
            val current = earth.stockpiles[resource] ?: 0.0
            val headroom = (cap - current).coerceAtLeast(0.0)
            val granted = min(amount, headroom)
            if (granted < amount) {
                wasCapped = true
            }
            if (granted > 0.0) {
                delivered[resource] = granted
            }
        }
        return delivered to wasCapped
    }

    private fun findBottleneckResource(
        earth: BodyState,
        state: GameState,
        earthRates: Map<ResourceType, Double>
    ): ResourceType? {
        val hint = BottleneckAdvisor.findBottleneck(earth, state)
        if (hint is Bottleneck.MissingInput) {
            return hint.resource
        }
        val nextLocked = BodyId.entries.firstOrNull { !state.bodies.getValue(it).unlocked }
        if (nextLocked != null) {
            val combined = ActionProcessor.combinedStockpiles(state)
            val missing =
                Catalog.bodyDef(nextLocked).unlockCost.entries
                    .filter { (res, needed) -> (combined[res] ?: 0.0) < needed }
                    .maxByOrNull { (res, needed) -> needed - (combined[res] ?: 0.0) }
            if (missing != null && (earthRates[missing.key] ?: 0.0) >= 0.0) {
                return missing.key
            }
        }
        return null
    }
}
