package com.orbitfoundry.sim

import kotlinx.serialization.Serializable
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** What a passing shuttle is worth decides how it flies: the better its load, the faster and sooner it is gone. */
@Serializable
enum class SupplyKind(
    val passes: Int,
    val flightSec: Double,
    /** Its load in seconds of what Earth makes. */
    internal val worthSec: Double,
    /** Multiplies the least it may carry. */
    internal val leastLoads: Double
) {
    COMMON(passes = 3, flightSec = 48.0, worthSec = 60.0, leastLoads = 1.0),
    LOADED(passes = 2, flightSec = 24.0, worthSec = 180.0, leastLoads = 2.0),
    GOLDEN(passes = 1, flightSec = 11.0, worthSec = 600.0, leastLoads = 5.0)
}

@Serializable
data class SupplyFlight(
    /** Tells one shuttle from the next. */
    val number: Long,
    val kind: SupplyKind,
    val remainingSec: Double
)

@Serializable
data class SupplyState(
    val flight: SupplyFlight? = null,
    val nextSpawnSec: Double = FIRST_WAIT_SEC,
    val flightsSeen: Long = 0L
) {
    companion object {
        const val FIRST_WAIT_SEC = 120.0
    }
}

data class SupplyReward(
    val delivered: Map<ResourceType, Double>,
    val wasCapped: Boolean,
    val nextRngState: Long
)

/** Shuttles with a gift on board that cross the scene now and then. Missing one costs nothing. */
object SupplyShuttles {
    private const val MIN_WAIT_SEC = 240.0
    private const val WAIT_RANGE_SEC = 180.0
    private const val GOLDEN_CHANCE = 0.08
    private const val LOADED_CHANCE = 0.32
    private const val SHORTAGE_FACTOR = 2.0
    private const val SHORTAGE_MIN = 20.0
    private const val DEPOT_FACTOR = 1.5
    private val least = mapOf(ResourceType.ORE to 40.0, ResourceType.ALLOYS to 15.0)

    /** Only runs while the player is there. Time away neither sends a shuttle nor lets one leave. */
    fun advance(
        state: GameState,
        deltaSec: Double
    ): GameState {
        val supply = state.supply
        val flight = supply.flight
        return when {
            flight != null && flight.remainingSec > deltaSec ->
                state.copy(supply = supply.copy(flight = flight.copy(remainingSec = flight.remainingSec - deltaSec)))
            flight != null -> scheduleNext(state)
            supply.nextSpawnSec > deltaSec ->
                state.copy(supply = supply.copy(nextSpawnSec = supply.nextSpawnSec - deltaSec))
            else -> spawn(state)
        }
    }

    fun catch(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val flight = state.supply.flight
        if (flight == null) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.SHUTTLE_GONE))
            return state
        }
        val reward = rewardFor(state, flight.kind)
        val earth = state.body(BodyId.EARTH)
        events.add(SimEmittedEvent.SupplyCaught(flight.kind, reward.delivered, reward.wasCapped))
        val stocked = earth.copy(stockpiles = ActionProcessor.addMaps(earth.stockpiles, reward.delivered))
        return scheduleNext(state.withBody(stocked).copy(rngState = reward.nextRngState))
    }

    private fun spawn(state: GameState): GameState {
        val (roll, nextRng) = DeterministicRng.nextDouble(state.rngState)
        val kind =
            when {
                roll < GOLDEN_CHANCE -> SupplyKind.GOLDEN
                roll < GOLDEN_CHANCE + LOADED_CHANCE -> SupplyKind.LOADED
                else -> SupplyKind.COMMON
            }
        val number = state.supply.flightsSeen + 1L
        val flight = SupplyFlight(number, kind, kind.flightSec)
        return state.copy(rngState = nextRng, supply = SupplyState(flight, 0.0, number))
    }

    private fun scheduleNext(state: GameState): GameState {
        val (roll, nextRng) = DeterministicRng.nextDouble(state.rngState)
        val wait = MIN_WAIT_SEC + roll * WAIT_RANGE_SEC
        return state.copy(rngState = nextRng, supply = SupplyState(null, wait, state.supply.flightsSeen))
    }

    internal fun rewardFor(
        state: GameState,
        kind: SupplyKind
    ): SupplyReward {
        val earth = state.body(BodyId.EARTH)
        val rates = BodyProductionStep.computeNetRatesPerSec(earth, state)
        val load = mutableMapOf<ResourceType, Double>()
        for ((resource, amount) in least) load[resource] = amount * kind.leastLoads
        for ((resource, rate) in rates) {
            if (rate > 0.0) load[resource] = max(load[resource] ?: 0.0, ceil(rate * kind.worthSec))
        }
        val shortage = (BottleneckAdvisor.findProblem(earth, state) as? Problem.MissingInput)?.resource
        if (shortage != null) {
            val burst = ceil(kotlin.math.abs(rates[shortage] ?: 0.0) * kind.worthSec * SHORTAGE_FACTOR)
            load[shortage] = maxOf(load[shortage] ?: 0.0, SHORTAGE_MIN * kind.leastLoads, burst)
        }
        // Nothing is brought for which there is no space at all, unless there is no space for anything.
        val welcome = load.filterKeys { CommonSilo.spaceFor(earth.silo, it) > 0.0 }.ifEmpty { load }
        val (chosen, nextRng) =
            if (kind == SupplyKind.COMMON) {
                pickOne(state, welcome, shortage?.takeIf { it in welcome })
            } else {
                welcome to state.rngState
            }
        val extra = if (Evolutions.hasPerk(earth, EvolutionPerk.BIGGER_SUPPLIES)) DEPOT_FACTOR else 1.0
        val brought = chosen.mapValues { (_, amount) -> amount * extra }
        val delivered =
            brought.mapValues { (resource, amount) ->
                val room = CommonSilo.spaceFor(earth.silo, resource) - earth.stock(resource)
                min(amount, room.coerceAtLeast(0.0))
            }
        return SupplyReward(
            delivered = delivered.filterValues { it >= 1.0 },
            wasCapped = delivered.any { (resource, amount) -> amount < brought.getValue(resource) },
            nextRngState = nextRng
        )
    }

    /** A common shuttle carries a single thing: what is short, or else a surprise. */
    private fun pickOne(
        state: GameState,
        load: Map<ResourceType, Double>,
        shortage: ResourceType?
    ): Pair<Map<ResourceType, Double>, Long> {
        if (shortage != null) return mapOf(shortage to load.getValue(shortage)) to state.rngState
        val (roll, nextRng) = DeterministicRng.nextDouble(state.rngState)
        val entries = load.entries.sortedBy { it.key }
        val picked = entries[(roll * entries.size).toInt().coerceAtMost(entries.lastIndex)]
        return mapOf(picked.key to picked.value) to nextRng
    }
}
