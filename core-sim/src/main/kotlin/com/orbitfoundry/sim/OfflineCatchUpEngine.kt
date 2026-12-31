package com.orbitfoundry.sim

data class OfflineSummary(
    val requestedSeconds: Long,
    val simulatedSeconds: Long,
    val ticksExecuted: Int,
    val wasCapped: Boolean,
    val resourceDeltas: Map<ResourceType, Double>,
    val dysonSegmentsGained: Int,
    val shuttlesDelivered: Int,
    val milestonesReached: List<DysonMilestone> = emptyList(),
    val retroUpgradesUnlocked: List<RetroUpgradeId> = emptyList()
)

data class OfflineResult(
    val state: GameState,
    val summary: OfflineSummary
)

object OfflineCatchUpEngine {
    const val MAX_OFFLINE_SECONDS = 43_200L
    const val COARSE_TICK_SECONDS = 60.0
    private const val COARSE_TICK_LONG = 60L

    fun simulateOffline(
        state: GameState,
        elapsedSec: Long
    ): OfflineResult {
        val clamped = elapsedSec.coerceIn(0L, MAX_OFFLINE_SECONDS)
        val wasCapped = elapsedSec > MAX_OFFLINE_SECONDS
        if (clamped == 0L) {
            return OfflineResult(
                state = state,
                summary =
                    OfflineSummary(
                        requestedSeconds = elapsedSec,
                        simulatedSeconds = 0L,
                        ticksExecuted = 0,
                        wasCapped = wasCapped,
                        resourceDeltas = emptyMap(),
                        dysonSegmentsGained = 0,
                        shuttlesDelivered = 0
                    )
            )
        }

        val initialTotals = ActionProcessor.combinedStockpiles(state)
        val initialSegments = state.dyson.segmentsCompleted
        var current = state
        val fullTicks = (clamped / COARSE_TICK_LONG).toInt()
        val remainderSec = (clamped % COARSE_TICK_LONG).toDouble()
        var shuttlesDelivered = 0

        repeat(fullTicks) {
            val result =
                SimulationEngine.step(
                    state = current,
                    deltaSec = COARSE_TICK_SECONDS,
                    inputEvents = emptyList(),
                    allowBoostSpawn = false
                )
            current = result.state
            shuttlesDelivered += result.emittedEvents.count { it is SimEmittedEvent.ShuttleDelivered }
        }

        var ticksExecuted = fullTicks
        if (remainderSec > 0.0) {
            val result =
                SimulationEngine.step(
                    state = current,
                    deltaSec = remainderSec,
                    inputEvents = emptyList(),
                    allowBoostSpawn = false
                )
            current = result.state
            shuttlesDelivered += result.emittedEvents.count { it is SimEmittedEvent.ShuttleDelivered }
            ticksExecuted += 1
        }

        val finalTotals = ActionProcessor.combinedStockpiles(current)
        val deltas = computeDeltas(initialTotals, finalTotals)
        return OfflineResult(
            state = current,
            summary =
                OfflineSummary(
                    requestedSeconds = elapsedSec,
                    simulatedSeconds = clamped,
                    ticksExecuted = ticksExecuted,
                    wasCapped = wasCapped,
                    resourceDeltas = deltas,
                    dysonSegmentsGained = current.dyson.segmentsCompleted - initialSegments,
                    shuttlesDelivered = shuttlesDelivered,
                    milestonesReached = DysonMilestones.reachedBetween(state.dyson, current.dyson),
                    retroUpgradesUnlocked = (current.retroUpgradesUnlocked - state.retroUpgradesUnlocked).sorted()
                )
        )
    }

    private const val MIN_DELTA_EPSILON = 0.01

    private fun computeDeltas(
        before: Map<ResourceType, Double>,
        after: Map<ResourceType, Double>
    ): Map<ResourceType, Double> {
        val deltas = mutableMapOf<ResourceType, Double>()
        for (resource in ResourceType.entries) {
            val diff = (after[resource] ?: 0.0) - (before[resource] ?: 0.0)
            if (kotlin.math.abs(diff) > MIN_DELTA_EPSILON) {
                deltas[resource] = diff
            }
        }
        return deltas
    }
}
