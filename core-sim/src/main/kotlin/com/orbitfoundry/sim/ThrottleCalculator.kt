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
    val storageCap: Double,
    val statusHealth: StatusHealth
) {
    /** What is left over. Negative when the planet needs more than it makes. */
    val sparePower: Double
        get() = powerProduced - powerDemand

    val hotDistricts: List<DistrictId>
        get() = districts.values.filter { it.isHot }.map { it.id }

    fun throttleFor(id: DistrictId): Double = min(powerThrottle, districts[id]?.thermalThrottle ?: 1.0)
}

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

    fun effectiveStorageCap(body: BodyState): Double =
        Catalog.BASE_STORAGE_CAP +
            body.builtPads().sumOf { pad ->
                val bonus = pad.activeType?.let { Catalog.moduleDef(it).storageBonus } ?: 0.0
                if (bonus > 0.0) {
                    bonus * Catalog.outputScale(pad.level) * DistrictLinks.outputMultiplier(body, pad.index)
                } else {
                    0.0
                }
            }

    fun computeBodyBudget(
        body: BodyState,
        state: GameState
    ): BodyBudget {
        val bodyDef = Catalog.bodyDef(body.id)
        var produced = 0.0
        var demand = 0.0
        val districts =
            Districts.forBody(body.id).filter { it.id in body.openDistricts }.associate { district ->
                var heat = 0.0
                var cooling = FREE_DISTRICT_COOLING * bodyDef.coolingMultiplier
                for (pad in Districts.openPads(body, district.id)) {
                    val def = pad.activeType?.let { Catalog.moduleDef(it) } ?: continue
                    val made = Catalog.outputScale(pad.level) * DistrictLinks.outputMultiplier(body, pad.index)
                    val used = Catalog.demandScale(pad.level)
                    produced += def.powerProduced * made * bodyDef.solarMultiplier
                    demand += def.powerDemand * used
                    heat += def.heatGenerated * used
                    cooling += def.coolingProvided * made
                }
                val ratio = computeRatio(cooling, heat)
                val throttle = computeSoftThrottleFromRatio(ratio)
                val temperature = Temperature.of(body.id, heat, cooling)
                district.id to DistrictBudget(district.id, heat, cooling, ratio, throttle, temperature)
            }
        val powerRatio = computeRatio(produced, demand)
        return BodyBudget(
            bodyId = body.id,
            powerProduced = produced,
            powerDemand = demand,
            powerRatio = powerRatio,
            powerThrottle = computeSoftThrottleFromRatio(powerRatio),
            districts = districts,
            storageCap = effectiveStorageCap(body),
            statusHealth =
                resolveStatusHealth(
                    lowPower = powerRatio < 1.0,
                    hot = districts.values.any { it.isHot },
                    holdingCargo = state.routes.any { it.holding && it.sourceBody == body.id }
                )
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
