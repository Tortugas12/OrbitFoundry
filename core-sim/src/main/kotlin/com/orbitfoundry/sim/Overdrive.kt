package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

@Serializable
data class OverdriveState(
    val activeRemainingSec: Double = 0.0,
    val cooldownRemainingSec: Double = 0.0,
    val district: DistrictId? = null
) {
    val isActive: Boolean
        get() = activeRemainingSec > 0.0 && district != null
}

/** A short push for one district. Everything there makes twice as much and runs hotter. */
object Overdrive {
    const val OUTPUT_FACTOR = 2.0
    const val HEAT_FACTOR = 1.5
    private const val DURATION_SEC = 30.0
    private const val LONGER_FACTOR = 1.5
    private const val COOLDOWN_SEC = 90.0

    fun isOn(
        state: GameState,
        district: DistrictId?
    ): Boolean = state.overdrive.isActive && state.overdrive.district == district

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
        val isLonger = Evolutions.hasPerk(body, EvolutionPerk.LONGER_OVERDRIVE)
        val duration = if (isLonger) DURATION_SEC * LONGER_FACTOR else DURATION_SEC
        return state.copy(overdrive = OverdriveState(duration, COOLDOWN_SEC, district))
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
                    if (isFactory) Catalog.outputScale(pad.level) else 0.0
                }
            val load = budget.districts[district]
            val room = if (load == null) 1.0 else load.cooling / (load.heat * HEAT_FACTOR).coerceAtLeast(1.0)
            busy * room.coerceAtMost(1.0)
        }
    }
}
