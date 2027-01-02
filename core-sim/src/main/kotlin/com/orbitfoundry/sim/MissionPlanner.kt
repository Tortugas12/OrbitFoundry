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

    data class WaitingToLand(val target: BodyId) : PadShipStatus

    data class Unloading(
        val target: BodyId,
        val unloaded: Double,
        val total: Double,
        val remainingSec: Double,
        val blockedResources: List<ResourceType>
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
    private const val INNER_MARS_SEC = 180.0
    private const val INNER_BELT_SEC = 240.0
    private const val INNER_EUROPA_SEC = 540.0
    private const val MARS_BELT_SEC = 180.0
    private const val BELT_EUROPA_SEC = 360.0
    private const val MARS_EUROPA_SEC = 420.0

    private val baseTimes: Map<Set<BodyId>, Double> =
        mapOf(
            setOf(BodyId.EARTH, BodyId.MOON) to EARTH_MOON_SEC,
            setOf(BodyId.EARTH, BodyId.MARS) to INNER_MARS_SEC,
            setOf(BodyId.MOON, BodyId.MARS) to INNER_MARS_SEC,
            setOf(BodyId.EARTH, BodyId.BELT) to INNER_BELT_SEC,
            setOf(BodyId.MOON, BodyId.BELT) to INNER_BELT_SEC,
            setOf(BodyId.EARTH, BodyId.EUROPA) to INNER_EUROPA_SEC,
            setOf(BodyId.MOON, BodyId.EUROPA) to INNER_EUROPA_SEC,
            setOf(BodyId.MARS, BodyId.BELT) to MARS_BELT_SEC,
            setOf(BodyId.BELT, BodyId.EUROPA) to BELT_EUROPA_SEC,
            setOf(BodyId.MARS, BodyId.EUROPA) to MARS_EUROPA_SEC
        )

    /** Base one-way flight time between two worlds before Launch Pad milestone & evolution speedups. */
    fun baseFlightSec(
        from: BodyId,
        to: BodyId
    ): Double = if (from == to) MIN_FLIGHT_SEC else baseTimes[setOf(from, to)] ?: INNER_MARS_SEC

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
        pad: Pad? = null,
        state: GameState? = null,
        toDysonStation: Boolean = false
    ): Double {
        val base = if (toDysonStation) DysonStation.baseFlightSecFrom(from) else baseFlightSec(from, to)
        val padFactor = pad?.let { speedMultiplier(it) } ?: 1.0
        val dysonSpeed = state?.let { DysonSphere.shippingSpeedFactor(it) } ?: 1.0
        return (base * padFactor / dysonSpeed).coerceAtLeast(MIN_FLIGHT_SEC)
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
        requested: Map<ResourceType, Double>,
        toDysonStation: Boolean = false
    ): Double {
        val total = requested.values.sum()
        if (total <= EPS) return 0.0
        val body = state.body(sourceId)
        val pad = body.pads.getOrNull(padIndex) ?: return 0.0
        val capacity = Shipping.cargoOf(body, pad, state).coerceAtLeast(1.0)
        val cargoRate = Shipping.cargoRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelRate = Shipping.fuelRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelNeeded = Shipping.fuelFor(body, pad)
        val oneWay = flightTimeSec(sourceId, targetId, pad, state, toDysonStation)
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
        if (shuttle != null) return shuttleStatus(state, shuttle)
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
        val capacity = Shipping.cargoOf(body, pad, state).coerceAtLeast(1.0)
        val cargoRate = Shipping.cargoRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelRate = Shipping.fuelRatePerSec(body, pad, state).coerceAtLeast(EPS)
        val fuelNeeded = Shipping.fuelFor(body, pad)
        val oneWay = flightTimeSec(shipment.bodyId, shipment.target, pad, state, shipment.toDysonStation)
        val fullLoadSec = maxOf(capacity / cargoRate, fuelNeeded / fuelRate)
        val shuttle = activeShuttleFor(state, shipment.bodyId, shipment.padIndex)
        if (shipment.isCancelling) return cancellingRemainingSec(shuttle, oneWay)
        if (shuttle != null) {
            return inFlightRemainingSec(shuttle, shipment, capacity, fullLoadSec, oneWay)
        }
        val curLoadRem = remainingLoadSec(state, body, pad, shipment)
        val afterThisTrip =
            (shipment.targetTotal - shipment.deliveredTotal - shipment.tripTargetTotal).coerceAtLeast(
                0.0
            )
        return if (afterThisTrip <= EPS) {
            curLoadRem + oneWay
        } else {
            curLoadRem + oneWay * 2.0 + tripsTime(afterThisTrip, capacity, fullLoadSec, oneWay)
        }
    }

    private fun cancellingRemainingSec(
        shuttle: ShuttleInFlight?,
        oneWay: Double
    ): Double =
        when {
            shuttle == null -> 0.0
            shuttle.isReturning -> shuttle.remainingSec
            else -> shuttle.remainingSec + oneWay
        }

    private fun inFlightRemainingSec(
        shuttle: ShuttleInFlight,
        shipment: PadShipment,
        capacity: Double,
        fullLoadSec: Double,
        oneWay: Double
    ): Double {
        if (shuttle.isReturning) {
            val rem = (shipment.targetTotal - shipment.deliveredTotal).coerceAtLeast(0.0)
            return if (rem <= EPS) {
                shuttle.remainingSec
            } else {
                shuttle.remainingSec + tripsTime(rem, capacity, fullLoadSec, oneWay)
            }
        }
        val afterCurrent = (shipment.targetTotal - shipment.deliveredTotal - shuttle.totalCargo).coerceAtLeast(0.0)
        val moreTrips = ceil(afterCurrent / capacity).toInt()
        return if (moreTrips <= 0) {
            shuttle.remainingSec
        } else {
            shuttle.remainingSec + oneWay + tripsTime(afterCurrent, capacity, fullLoadSec, oneWay)
        }
    }

    fun activeShuttleFor(
        state: GameState,
        bodyId: BodyId,
        padIndex: Int
    ): ShuttleInFlight? = state.shuttles.firstOrNull { it.source == bodyId && it.padIndex == padIndex }

    private fun shuttleStatus(
        state: GameState,
        shuttle: ShuttleInFlight
    ): PadShipStatus =
        when {
            shuttle.isReturning -> PadShipStatus.Returning(shuttle.remainingSec)
            shuttle.isUnloading -> {
                val total = shuttle.unloadTotal.coerceAtLeast(1.0)
                val unloaded = (total - shuttle.totalCargo).coerceIn(0.0, total)
                val rate =
                    if (shuttle.toDysonStation) {
                        DysonStation.unloadRatePerSec(shuttle, state).coerceAtLeast(EPS)
                    } else {
                        unloadRatePerSec(state.body(shuttle.target), shuttle, state).coerceAtLeast(EPS)
                    }
                val blocked =
                    if (shuttle.toDysonStation) {
                        emptyList()
                    } else {
                        LandingPads.blockedResources(state.body(shuttle.target), shuttle)
                    }
                PadShipStatus.Unloading(shuttle.target, unloaded, total, shuttle.totalCargo / rate, blocked)
            }
            shuttle.remainingSec > EPS -> PadShipStatus.Traveling(shuttle.target, shuttle.remainingSec)
            else -> PadShipStatus.WaitingToLand(shuttle.target)
        }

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
