package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

@Serializable
data class OverdriveState(
    val activeRemainingSec: Double = 0.0,
    val cooldownRemainingSec: Double = 0.0,
    val district: DistrictId? = null,
    /** Pushes every district of that world. */
    val isEverywhere: Boolean = false
) {
    val isActive: Boolean
        get() = activeRemainingSec > 0.0 && district != null
}

data class OverdriveReach(
    val districts: Int,
    val seconds: Double
)

/** A short push for one district. Everything there makes twice as much and runs hotter. */
object Overdrive {
    const val OUTPUT_FACTOR = 2.0
    const val HEAT_FACTOR = 1.5
    private const val DURATION_SEC = 30.0
    private const val EXTRA_SEC = 5.0
    private const val COOLDOWN_SEC = 90.0

    fun isOn(
        state: GameState,
        district: DistrictId?
    ): Boolean {
        val pushed = state.overdrive.district
        val isReached = pushed == district || state.overdrive.isEverywhere && pushed?.bodyId == district?.bodyId
        return state.overdrive.isActive && isReached
    }

    /** What the reserves of a world would make of the next push. */
    fun reachOf(body: BodyState): OverdriveReach {
        val reserves = Evolutions.countPerk(body, EvolutionPerk.OVERDRIVE_EVERYWHERE)
        val districts = if (reserves > 0) body.openDistricts.size else 1
        return OverdriveReach(districts, DURATION_SEC + (reserves - 1).coerceAtLeast(0) * EXTRA_SEC)
    }

    fun outputFactor(
        state: GameState,
        district: DistrictId?
    ): Double = if (isOn(state, district)) OUTPUT_FACTOR else 1.0

    fun heatFactor(
        state: GameState,
        district: DistrictId?
    ): Double = if (isOn(state, district)) HEAT_FACTOR else 1.0

    fun cool(
        overdrive: OverdriveState,
        deltaSec: Double
    ): OverdriveState =
        overdrive.copy(
            activeRemainingSec = (overdrive.activeRemainingSec - deltaSec).coerceAtLeast(0.0),
            cooldownRemainingSec = (overdrive.cooldownRemainingSec - deltaSec).coerceAtLeast(0.0)
        )

    fun trigger(
        state: GameState,
        district: DistrictId,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = state.body(district.bodyId)
        val rejection =
            when {
                district !in body.openDistricts || !body.unlocked -> RejectionReason.DISTRICT_LOCKED
                state.overdrive.cooldownRemainingSec > 0.0 -> RejectionReason.OVERDRIVE_ON_COOLDOWN
                else -> null
            }
        if (rejection != null) {
            events.add(SimEmittedEvent.ActionRejected(rejection))
            return state
        }
        events.add(SimEmittedEvent.OverdriveActivated(district))
        val isEverywhere = Evolutions.hasPerk(body, EvolutionPerk.OVERDRIVE_EVERYWHERE)
        val push = OverdriveState(reachOf(body).seconds, COOLDOWN_SEC, district, isEverywhere)
        return state.copy(overdrive = push)
    }

    /** Where a push would do the most when the player hasn't picked a district: many factories, enough cooling. */
    fun suggested(
        state: GameState,
        bodyId: BodyId
    ): DistrictId {
        val body = state.body(bodyId)
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        return body.openDistricts.sorted().maxBy { district ->
            val busy =
                Districts.openPads(body, district).sumOf { pad ->
                    val isFactory = Evolutions.workingDef(pad)?.outputsPerSec?.isNotEmpty() == true
                    if (isFactory) Catalog.levelScale(pad.level) else 0.0
                }
            val load = budget.districts[district]
            val room = if (load == null) 1.0 else load.cooling / (load.heat * HEAT_FACTOR).coerceAtLeast(1.0)
            busy * room.coerceAtMost(1.0)
        }
    }
}
