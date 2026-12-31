package com.orbitfoundry.sim

import kotlin.math.min

data class DistrictBudget(
    val id: DistrictId,
    val heat: Double,
    val cooling: Double,
    val thermalRatio: Double,
    val thermalThrottle: Double,
    /** In °F. */
    val temperature: Double
) {
    val isHot: Boolean
        get() = thermalRatio < 1.0
}

/** Power is one grid for the whole planet. Heat stays in the district that makes it. */
data class BodyBudget(
    val bodyId: BodyId,
    val powerProduced: Double,
    val powerDemand: Double,
    val powerRatio: Double,
    val powerThrottle: Double,
    val districts: Map<DistrictId, DistrictBudget>,
    val statusHealth: StatusHealth
) {
    /** What is left over. Negative when the planet needs more than it makes. */
    val sparePower: Double
        get() = powerProduced - powerDemand

    val hotDistricts: List<DistrictId>
        get() = districts.values.filter { it.isHot }.map { it.id }

    fun throttleFor(id: DistrictId): Double = min(powerThrottle, districts[id]?.thermalThrottle ?: 1.0)
}

/** The share of one building in the power, heat and cooling around it. */
internal data class PadLoad(
    val produced: Double,
    val demand: Double,
    val heat: Double,
    val cooling: Double,
    /** Cooling that also reaches the other districts. */
    val shared: Double
)

object ThrottleCalculator {
    const val THROTTLE_MIN_FLOOR = 0.25
    const val MAX_REPORTED_RATIO = 2.0
    const val FREE_DISTRICT_COOLING = 10.0

    fun computeRatio(
        supply: Double,
        demand: Double
    ): Double =
        when {
            demand.isNaN() || demand <= 0.0 -> 1.0
            supply.isNaN() || supply < 0.0 -> 0.0
            supply.isInfinite() -> MAX_REPORTED_RATIO
            else -> supply / demand
        }

    fun computeSoftThrottleFromRatio(ratio: Double): Double =
        if (ratio.isNaN()) THROTTLE_MIN_FLOOR else ratio.coerceIn(THROTTLE_MIN_FLOOR, 1.0)

    fun computeBodyBudget(
        body: BodyState,
        state: GameState
    ): BodyBudget {
        val loads = Districts.forBody(body.id).filter { it.id in body.openDistricts }.map { loadOf(body, state, it.id) }
        val produced = loads.sumOf { it.produced }
        val demand = loads.sumOf { it.demand }
        val piped = loads.sumOf { it.shared }
        val districts =
            loads.associate { load ->
                val cooling = load.cooling + piped - load.shared
                val ratio = computeRatio(cooling, load.heat)
                val throttle = computeSoftThrottleFromRatio(ratio)
                val temperature = Temperature.of(body.id, load.heat, cooling)
                load.id to DistrictBudget(load.id, load.heat, cooling, ratio, throttle, temperature)
            }
        val powerRatio = computeRatio(produced, demand)
        return BodyBudget(
            bodyId = body.id,
            powerProduced = produced,
            powerDemand = demand,
            powerRatio = powerRatio,
            powerThrottle = computeSoftThrottleFromRatio(powerRatio),
            districts = districts,
            statusHealth =
                resolveStatusHealth(
                    lowPower = powerRatio < 1.0,
                    hot = districts.values.any { it.isHot },
                    holdingCargo = state.routes.any { it.holding && it.sourceBody == body.id }
                )
        )
    }

    private class Load(val id: DistrictId) {
        var produced = 0.0
        var demand = 0.0
        var heat = 0.0
        var cooling = 0.0

        /** Cooling that also reaches the other districts. */
        var shared = 0.0
    }

    private fun loadOf(
        body: BodyState,
        state: GameState,
        district: DistrictId
    ): Load {
        val bodyDef = Catalog.bodyDef(body.id)
        val load = Load(district)
        load.cooling = FREE_DISTRICT_COOLING * bodyDef.coolingMultiplier
        for (pad in Districts.openPads(body, district)) {
            val own = padLoad(body, state, pad) ?: continue
            load.produced += own.produced
            load.demand += own.demand
            load.heat += own.heat
            load.cooling += own.cooling
            load.shared += own.shared
        }
        return load
    }

    /** What one building adds to its planet and its district. Null for one that is closed or an empty pad. */
    internal fun padLoad(
        body: BodyState,
        state: GameState,
        pad: Pad
    ): PadLoad? {
        val def = Evolutions.workingDef(pad) ?: return null
        val district = Districts.districtOf(body.id, pad.index)
        val made = Catalog.outputScale(pad.level) * DistrictLinks.outputMultiplier(body, pad.index)
        val used = Catalog.demandScale(pad.level)
        val sun = Catalog.bodyDef(body.id).solarMultiplier
        val cooling = def.coolingProvided * made
        return PadLoad(
            produced = def.powerProduced * made * sun * Overdrive.outputFactor(state, district),
            demand = def.powerDemand * used,
            heat = def.heatGenerated * used * Overdrive.heatFactor(state, district),
            cooling = cooling,
            shared = cooling * def.sharedCooling
        )
    }

    private fun resolveStatusHealth(
        lowPower: Boolean,
        hot: Boolean,
        holdingCargo: Boolean
    ): StatusHealth =
        when {
            lowPower && hot -> StatusHealth.BOTH_THROTTLED
            lowPower -> StatusHealth.POWER_SOFT_THROTTLED
            hot -> StatusHealth.HEAT_SOFT_THROTTLED
            holdingCargo -> StatusHealth.HOLDING_CARGO
            else -> StatusHealth.BALANCED
        }
}
