package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

/** State of the Solar Construction Station orbiting near the Sun. */
@Serializable
data class DysonStationState(
    /** True once the starter Construction Station mission has been launched from Earth. */
    val deployed: Boolean = false,
    /** Dedicated high-capacity vault storing Dyson materials delivered by cargo rockets. */
    val vault: Map<ResourceType, Double> = emptyMap(),
    /** Part currently being assembled in the Station's Construction Bay (one at a time). */
    val activeBuild: ProjectId? = null,
    /** Remaining construction time in seconds (counts down live and during offline catch-up). */
    val buildRemainingSec: Double = 0.0,
    /** Total construction duration in seconds for [activeBuild]. */
    val buildTotalSec: Double = 0.0,
    /** Completed part waiting for the player to deploy (bonus is inactive until deployed). */
    val readyToDeploy: ProjectId? = null
) {
    fun stock(resource: ResourceType): Double = vault[resource] ?: 0.0

    val buildProgress: Float
        get() =
            if (activeBuild == null || buildTotalSec <= 0.0) {
                0f
            } else {
                ((buildTotalSec - buildRemainingSec) / buildTotalSec).toFloat().coerceIn(0f, 1f)
            }
}

/** Operations and real-time construction queue for the Solar Construction Station. */
object DysonStation {
    const val MAX_DOCKING_BERTHS = 3
    private const val EPS = 1e-6

    fun isPartUnlocked(
        state: GameState,
        part: ProjectId
    ): Boolean {
        if (part !in DysonSphere.parts) return false
        if (!state.dysonStation.deployed) return false
        if (state.journey.isDone(part)) return false
        val after = Projects.def(part).after
        return after.all { it == ProjectId.DYSON_STATION_DEPLOY || state.journey.isDone(it) }
    }

    fun missingMaterials(
        state: GameState,
        part: ProjectId
    ): Map<ResourceType, Double> {
        val cost = DysonSphere.partCost(part)
        return cost.mapNotNull { (res, need) ->
            val short = (need - state.dysonStation.stock(res)).coerceAtLeast(0.0)
            if (short > EPS) res to short else null
        }.toMap()
    }

    fun canStartBuild(
        state: GameState,
        part: ProjectId
    ): Boolean {
        val station = state.dysonStation
        return isPartUnlocked(state, part) &&
            station.activeBuild == null &&
            station.readyToDeploy == null &&
            missingMaterials(state, part).isEmpty()
    }

    fun startBuild(
        state: GameState,
        part: ProjectId,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (!canStartBuild(state, part)) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INSUFFICIENT_RESOURCES))
            return state
        }
        val cost = DysonSphere.partCost(part)
        val remainingVault = ActionProcessor.subtractCost(state.dysonStation.vault, cost).filterValues { it > EPS }
        val duration = DysonSphere.buildDurationSec(part)
        val station =
            state.dysonStation.copy(
                vault = remainingVault,
                activeBuild = part,
                buildRemainingSec = duration,
                buildTotalSec = duration
            )
        return state.copy(dysonStation = station)
    }

    /** Advances the active Dyson part construction timer (live and offline). */
    fun advance(
        state: GameState,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val station = state.dysonStation
        val building = station.activeBuild ?: return state
        if (deltaSec <= 0.0 || !deltaSec.isFinite()) return state
        val remaining = (station.buildRemainingSec - deltaSec).coerceAtLeast(0.0)
        return if (remaining <= EPS) {
            events.add(SimEmittedEvent.DysonBuildCompleted(building))
            state.copy(
                dysonStation =
                    station.copy(
                        activeBuild = null,
                        buildRemainingSec = 0.0,
                        buildTotalSec = 0.0,
                        readyToDeploy = building
                    )
            )
        } else {
            state.copy(dysonStation = station.copy(buildRemainingSec = remaining))
        }
    }

    /** Finalizes deployment after the assembly cinematic finishes, activating that part's perk. */
    fun deployPart(
        state: GameState,
        part: ProjectId,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (part !in DysonSphere.parts) return state
        if (state.journey.isDone(part)) {
            val cleared =
                if (state.dysonStation.readyToDeploy == part) {
                    state.dysonStation.copy(readyToDeploy = null)
                } else {
                    state.dysonStation
                }
            return state.copy(dysonStation = cleared)
        }
        val isReady = state.dysonStation.readyToDeploy == part || Projects.isReadyToLaunch(state, part)
        if (!isReady) return state
        val def = Projects.def(part)
        val doneState = ProjectState(delivered = def.deliveries.size, isDone = true)
        val journey = JourneyState(state.journey.projects + (part to doneState))
        val station =
            state.dysonStation.copy(
                readyToDeploy = if (state.dysonStation.readyToDeploy == part) null else state.dysonStation.readyToDeploy
            )
        events.add(SimEmittedEvent.ProjectLaunched(part, reachedGoal = true))
        events.add(SimEmittedEvent.ProjectDone(part))
        return state.copy(journey = journey, dysonStation = station)
    }

    fun dockedShuttles(state: GameState): List<ShuttleInFlight> =
        state.shuttles.filter { it.toDysonStation && it.isUnloading }

    fun inboundShuttles(state: GameState): List<ShuttleInFlight> =
        state.shuttles.filter { it.toDysonStation && !it.isReturning && !it.isUnloading }

    fun activeMissions(state: GameState): List<PadShipment> = state.shipping.shipments.filter { it.toDysonStation }

    private val stationBaseFlightSec: Map<BodyId, Double> =
        mapOf(
            BodyId.EARTH to 150.0,
            BodyId.MOON to 160.0,
            BodyId.MARS to 240.0,
            BodyId.BELT to 330.0,
            BodyId.EUROPA to 540.0
        )

    /** Base one-way flight time from [from] to the Solar Construction Station orbiting the Sun. */
    fun baseFlightSecFrom(from: BodyId): Double =
        stationBaseFlightSec[from] ?: stationBaseFlightSec.getValue(BodyId.MARS)

    fun unloadRatePerSec(
        shuttle: ShuttleInFlight,
        state: GameState
    ): Double {
        val total = shuttle.unloadTotal.coerceAtLeast(1.0)
        return (total / DEFAULT_UNLOAD_SEC) * DysonSphere.shippingSpeedFactor(state)
    }

    /** Unloads cargo into the Station Vault (no silo limit blocking incoming ships). */
    fun unloadToVault(
        station: DysonStationState,
        cargo: Map<ResourceType, Double>,
        maxUnload: Double
    ): Triple<DysonStationState, Map<ResourceType, Double>, Map<ResourceType, Double>> {
        val vault = station.vault.toMutableMap()
        val delivered = mutableMapOf<ResourceType, Double>()
        val leftover = mutableMapOf<ResourceType, Double>()
        val total = cargo.values.filter { it > EPS }.sum()
        val scale = if (total > maxUnload && total > EPS) maxUnload / total else 1.0
        for ((res, amount) in cargo) {
            if (amount <= EPS) continue
            val move = amount * scale
            if (move > EPS) {
                vault[res] = (vault[res] ?: 0.0) + move
                delivered[res] = move
            }
            val remain = amount - move
            if (remain > EPS) leftover[res] = remain
        }
        return Triple(station.copy(vault = vault), delivered, leftover)
    }
}
