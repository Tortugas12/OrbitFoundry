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

/** A supply drop worth 5 to 10 minutes of what Earth makes, plus extra of whatever Earth is short of. */
object BoostShuttleCalculator {
    private const val MIN_SEC = 300.0
    private const val RANGE_SEC = 300.0
    private const val SHORTAGE_SEC = 600.0
    private const val SHORTAGE_MIN = 40.0
    private val floor = mapOf(ResourceType.ORE to 60.0, ResourceType.ALLOYS to 25.0)

    fun calculate(state: GameState): BoostShuttleReward {
        val (roll, nextRng) = DeterministicRng.nextDouble(state.rngState)
        val durationSec = MIN_SEC + roll * RANGE_SEC
        val earth = state.body(BodyId.EARTH)
        val rates = BodyProductionStep.computeNetRatesPerSec(earth, state)
        val reward = floor.toMutableMap()
        for ((resource, rate) in rates) {
            if (rate > 0.0) reward[resource] = max(reward[resource] ?: 0.0, ceil(rate * durationSec))
        }
        val shortage = (BottleneckAdvisor.findProblem(earth, state) as? Problem.MissingInput)?.resource
        if (shortage != null) {
            val burst = ceil(kotlin.math.abs(rates[shortage] ?: 0.0) * SHORTAGE_SEC)
            reward[shortage] = max(reward[shortage] ?: 0.0, max(SHORTAGE_MIN, burst))
        }
        val cap = ThrottleCalculator.effectiveStorageCap(earth)
        val delivered = reward.mapValues { (res, amount) -> min(amount, (cap - earth.stock(res)).coerceAtLeast(0.0)) }
        return BoostShuttleReward(
            targetBody = BodyId.EARTH,
            delivered = delivered.filterValues { it > 0.0 },
            wasCapped = delivered.any { (resource, amount) -> amount < reward.getValue(resource) },
            nextRngState = nextRng
        )
    }
}
