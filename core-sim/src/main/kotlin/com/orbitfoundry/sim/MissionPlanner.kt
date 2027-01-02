package com.orbitfoundry.sim

import kotlin.math.ceil
import kotlin.math.pow

/** Live status of the cargo ship assigned to one Launch Pad. */
sealed interface PadShipStatus {
    data object Idle : PadShipStatus

    data class Loading(
        val target: BodyId,
        val remainingSec: Double,
        val progress: Float
    ) : PadShipStatus

    data class Traveling(
        val target: BodyId,
        val remainingSec: Double
    ) : PadShipStatus

    data class WaitingUnload(val target: BodyId) : PadShipStatus

    data class Returning(val remainingSec: Double) : PadShipStatus

    data class Paused(val target: BodyId) : PadShipStatus

    data class Storm(val target: BodyId) : PadShipStatus
}

/** Distance-based flight times, milestone speedups, trip sizing, and mission ETA estimates. */
object MissionPlanner {
    private const val MIN_FLIGHT_SEC = 20.0
    private const val MILESTONE_SPEED_FACTOR = 0.80
    private const val BASE_LAUNCH_SEC = 60.0
    private const val MIN_EVO_SCALE = 0.5
    private const val MAX_EVO_SCALE = 1.5
    private const val EPS = 1e-6

    private const val EARTH_MOON_SEC = 90.0
    private const val INNER_MARS_SEC = 240.0
    private const val INNER_BELT_SEC = 360.0
    private const val INNER_EUROPA_SEC = 480.0
    private const val OUTER_ADJACENT_SEC = 180.0
    private const val MARS_EUROPA_SEC = 300.0

    /** Base one-way flight time between two worlds before Launch Pad milestone & evolution speedups. */
    fun baseFlightSec(
        from: BodyId,
        to: BodyId
    ): Double {
        if (from == to) return MIN_FLIGHT_SEC
        val pair = setOf(from, to)
        return when {
            pair == setOf(BodyId.EARTH, BodyId.MOON) -> EARTH_MOON_SEC
            BodyId.MARS in pair && (BodyId.EARTH in pair || BodyId.MOON in pair) -> INNER_MARS_SEC
            BodyId.BELT in pair && (BodyId.EARTH in pair || BodyId.MOON in pair) -> INNER_BELT_SEC
            BodyId.EUROPA in pair && (BodyId.EARTH in pair || BodyId.MOON in pair) -> INNER_EUROPA_SEC
            pair == setOf(BodyId.MARS, BodyId.BELT) -> OUTER_ADJACENT_SEC
            pair == setOf(BodyId.BELT, BodyId.EUROPA) -> OUTER_ADJACENT_SEC
            pair == setOf(BodyId.MARS, BodyId.EUROPA) -> MARS_EUROPA_SEC
            else -> INNER_MARS_SEC
        }
    }

    /** Flight time multiplier from major Launch Pad milestones (levels 5, 10, 20) and speed evolutions. */
    fun speedMultiplier(pad: Pad): Double {
        val milestones = Catalog.milestoneLevels.count { it <= pad.level }
        val milestoneFactor = MILESTONE_SPEED_FACTOR.pow(milestones)
        val evoScale = (Shipping.launchSecOf(pad) / BASE_LAUNCH_SEC).coerceIn(MIN_EVO_SCALE, MAX_EVO_SCALE)
        return milestoneFactor * evoScale
    }

    /** Actual one-way flight time in seconds for a ship launched from [pad]. */
    fun flightTimeSec(
        from: BodyId,
        to: BodyId,
        pad: Pad? = null
    ): Double {
        val base = baseFlightSec(from, to)
        val factor = pad?.let { speedMultiplier(it) } ?: 1.0
        return (base * factor).coerceAtLeast(MIN_FLIGHT_SEC)
    }

    /** Sizes the next single ship load from remaining requested mission supplies, capped to [capacity]. */
    fun nextTripTarget(
        requested: Map<ResourceType, Double>,
        delivered: Map<ResourceType, Double>,
        capacity: Double
    ): Map<ResourceType, Double> {
        val remaining =
            requested.mapNotNull { (res, total) ->
                val left = (total - (delivered[res] ?: 0.0)).coerceAtLeast(0.0)
                if (left > EPS) res to left else null
            }.toMap()
        val sum = remaining.values.sum()
        if (sum <= EPS || capacity <= EPS) return emptyMap()
        val scale = if (sum > capacity) capacity / sum else 1.0
        return remaining.mapValues { (_, amount) -> amount * scale }
    }

    /** Estimated total time (in seconds) until all [requested] supplies are delivered by [padIndex] on [sourceId]. */
    fun estimateNewMissionSec(
        state: GameState,
        sourceId: BodyId,
        padIndex: Int,
        targetId: BodyId,
        requested: Map<ResourceType, Double>
    ): Double {
        val total = requested.values.sum()
        if (total <= EPS) return 0.0
        val body = state.body(sourceId)
        val pad = body.pads.getOrNull(padIndex) ?: return 0.0
        val capacity = Shipping.cargoOf(body, pad).coerceAtLeast(1.0)
        val cargoRate = Shipping.cargoRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelRate = Shipping.fuelRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelNeeded = Shipping.fuelFor(body, pad)
        val oneWay = flightTimeSec(sourceId, targetId, pad)
        val trips = ceil(total / capacity).toInt().coerceAtLeast(1)
        val fullLoadSec = maxOf(capacity / cargoRate, fuelNeeded / fuelRate)
        val lastLoad = total - (trips - 1) * capacity
        val lastLoadSec = maxOf(lastLoad / cargoRate, fuelNeeded / fuelRate)
        return (trips - 1) * (fullLoadSec + oneWay * 2.0) + lastLoadSec + oneWay
    }

    /** Live status of the ship assigned to ([bodyId], [padIndex]). */
    fun padShipStatus(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int
    ): PadShipStatus {
        val shuttle = activeShuttleFor(state, bodyId, padIndex)
        if (shuttle != null) {
            return when {
                shuttle.isReturning -> PadShipStatus.Returning(shuttle.remainingSec)
                shuttle.remainingSec > EPS -> PadShipStatus.Traveling(shuttle.target, shuttle.remainingSec)
                else -> PadShipStatus.WaitingUnload(shuttle.target)
            }
        }
        val shipment = Shipping.shipmentAt(state, bodyId, padIndex) ?: return PadShipStatus.Idle
        val body = state.body(bodyId)
        val pad = body.pads.getOrNull(padIndex) ?: return PadShipStatus.Idle
        return when {
            shipment.isPaused -> PadShipStatus.Paused(shipment.target)
            Weather.isStorm(body, state) -> PadShipStatus.Storm(shipment.target)
            else -> {
                val loadRem = remainingLoadSec(state, body, pad, shipment)
                val fuelNeeded = Shipping.fuelFor(body, pad)
                val totalTarget = (shipment.tripTargetTotal + fuelNeeded).coerceAtLeast(1.0)
                val progress = ((shipment.loadedTotal + shipment.fuelLoaded) / totalTarget).toFloat().coerceIn(0f, 1f)
                PadShipStatus.Loading(shipment.target, loadRem, progress)
            }
        }
    }

    /** Live overall time remaining (in seconds) until [shipment] finishes delivering all requested supplies. */
    fun estimateMissionRemainingSec(
        state: GameState,
        shipment: PadShipment
    ): Double {
        val body = state.body(shipment.bodyId)
        val pad = body.pads.getOrNull(shipment.padIndex) ?: return 0.0
        val capacity = Shipping.cargoOf(body, pad).coerceAtLeast(1.0)
        val cargoRate = Shipping.cargoRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelRate = Shipping.fuelRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelNeeded = Shipping.fuelFor(body, pad)
        val oneWay = flightTimeSec(shipment.bodyId, shipment.target, pad)
        val fullLoadSec = maxOf(capacity / cargoRate, fuelNeeded / fuelRate)
        val shuttle = activeShuttleFor(state, shipment.bodyId, shipment.padIndex)
        if (shipment.isCancelling) {
            return when {
                shuttle == null -> 0.0
                shuttle.isReturning -> shuttle.remainingSec
                else -> shuttle.remainingSec + oneWay
            }
        }
        val inFlightCargo = if (shuttle != null && !shuttle.isReturning) shuttle.totalCargo else 0.0
        val afterCurrentCargo = (shipment.targetTotal - shipment.deliveredTotal - inFlightCargo).coerceAtLeast(0.0)
        return when {
            shuttle != null && !shuttle.isReturning -> {
                val moreTrips = ceil(afterCurrentCargo / capacity).toInt()
                if (moreTrips <= 0) {
                    shuttle.remainingSec
                } else {
                    shuttle.remainingSec + oneWay + tripsTime(afterCurrentCargo, capacity, fullLoadSec, oneWay)
                }
            }
            shuttle != null && shuttle.isReturning -> {
                val rem = (shipment.targetTotal - shipment.deliveredTotal).coerceAtLeast(0.0)
                if (rem <= EPS) shuttle.remainingSec else shuttle.remainingSec + tripsTime(rem, capacity, fullLoadSec, oneWay)
            }
            else -> {
                val curLoadRem = remainingLoadSec(state, body, pad, shipment)
                val afterThisTrip =
                    (shipment.targetTotal - shipment.deliveredTotal - shipment.tripTargetTotal).coerceAtLeast(
                        0.0
                    )
                if (afterThisTrip <= EPS) {
                    curLoadRem + oneWay
                } else {
                    curLoadRem + oneWay * 2.0 + tripsTime(afterThisTrip, capacity, fullLoadSec, oneWay)
                }
            }
        }
    }

    fun activeShuttleFor(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int
    ): ShuttleInFlight? = state.shuttles.firstOrNull { it.source == bodyId && it.padIndex == padIndex }

    private fun remainingLoadSec(
        state: GameState,
        body: BodyState,
        pad: Pad,
        shipment: PadShipment
    ): Double {
        val cargoRate = Shipping.cargoRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelRate = Shipping.fuelRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val cargoLeft = (shipment.tripTargetTotal - shipment.loadedTotal).coerceAtLeast(0.0)
        val fuelLeft = (Shipping.fuelFor(body, pad) - shipment.fuelLoaded).coerceAtLeast(0.0)
        return maxOf(cargoLeft / cargoRate, fuelLeft / fuelRate)
    }

    private fun tripsTime(
        remainingCargo: Double,
        capacity: Double,
        fullLoadSec: Double,
        oneWay: Double
    ): Double {
        if (remainingCargo <= EPS) return 0.0
        val trips = ceil(remainingCargo / capacity).toInt().coerceAtLeast(1)
        val lastShare = ((remainingCargo - (trips - 1) * capacity) / capacity).coerceIn(0.0, 1.0)
        return (trips - 1) * (fullLoadSec + oneWay * 2.0) + fullLoadSec * lastShare + oneWay
    }
}
