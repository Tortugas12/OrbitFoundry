package com.orbitfoundry.sim

import kotlin.math.min

data class DistrictBudget(
    val id: DistrictId,
    val heat: Double,
    val cooling: Double,
    val thermalRatio: Double,
    val thermalThrottle: Double,
    /** In °F. */
    val temperature: Double,
    /** What the cold leaves of the speed of a drill, see [Ice]. */
    val drillWork: Double = 1.0
) {
    val isHot: Boolean
        get() = thermalRatio < 1.0

    /** Too cold for drills. */
    val isCold: Boolean
        get() = drillWork < 1.0
}

/** Power is one grid for the whole planet. Heat stays in its district and slows everything there, solar panels too. */
data class BodyBudget(
    val bodyId: BodyId,
    val powerProduced: Double,
    val powerDemand: Double,
    val powerRatio: Double,
    val powerThrottle: Double,
    val districts: Map<DistrictId, DistrictBudget>,
    val statusHealth: StatusHealth,
    /** All the energy the batteries can hold, in power for one second. */
    val batteryCapacity: Double = 0.0,
    /** Going into the batteries, or coming out of them when negative. */
    val batteryFlow: Double = 0.0
) {
    /** What is left over. Negative when the planet needs more than it makes. */
    val sparePower: Double
        get() = powerProduced - powerDemand

    /** With what comes out of the batteries. */
    val powerFromAll: Double
        get() = powerProduced + (-batteryFlow).coerceAtLeast(0.0)

    val hotDistricts: List<DistrictId>
        get() = districts.values.filter { it.isHot }.map { it.id }

    fun throttleFor(id: DistrictId): Double = min(powerThrottle, districts[id]?.thermalThrottle ?: 1.0)
}

/** The share of one building in the power, heat and cooling around it. */
internal data class PadLoad(
    /** Before heat takes its share. */
    val produced: Double,
    val demand: Double,
    val heat: Double,
    val cooling: Double,
    /** Cooling that also reaches the other districts. */
    val shared: Double,
    /** Energy it can hold. */
    val storage: Double,
    /** What the ice below it takes away. */
    val ice: Double = 0.0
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

    /** Batteries and reactors have to last for all of [deltaSec]. */
    fun computeBodyBudget(
        body: BodyState,
        state: GameState,
        deltaSec: Double = 1.0
    ): BodyBudget {
        val fueled = Fusion.fueledShare(body, state, deltaSec)
        val loads =
            Districts.forBody(body.id)
                .filter { it.id in body.openDistricts }
                .map { loadOf(body, state, it.id, fueled) }
        val demand = loads.sumOf { it.demand }
        val piped = loads.sumOf { it.shared }
        val districts =
            loads.associate { load ->
                val cooling = load.cooling + piped - load.shared
                val ratio = computeRatio(cooling, load.heat)
                val throttle = computeSoftThrottleFromRatio(ratio)
                val temperature = Temperature.of(body.id, load.heat, cooling)
                val drills = Ice.drillWork(load.id, state, load.heat, cooling)
                load.id to DistrictBudget(load.id, load.heat, cooling, ratio, throttle, temperature, drills)
            }
        val produced = loads.sumOf { it.produced * districts.getValue(it.id).thermalThrottle }
        val capacity = loads.sumOf { it.storage }
        val charge = min(body.charge, capacity)
        val spare = produced - demand
        val flow = if (spare >= 0.0) min(spare, (capacity - charge) / deltaSec) else -min(-spare, charge / deltaSec)
        val powerRatio = computeRatio(produced + (-flow).coerceAtLeast(0.0), demand)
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
                    holdingCargo = state.shuttles.any { it.remainingSec <= 0.0 && it.target == body.id }
                ),
            batteryCapacity = capacity,
            batteryFlow = flow
        )
    }

    private class Load(val id: DistrictId) {
        var produced = 0.0
        var demand = 0.0
        var heat = 0.0
        var cooling = 0.0

        /** Cooling that also reaches the other districts. */
        var shared = 0.0
        var storage = 0.0
    }

    private fun loadOf(
        body: BodyState,
        state: GameState,
        district: DistrictId,
        fueled: Double
    ): Load {
        val bodyDef = Catalog.bodyDef(body.id)
        val load = Load(district)
        load.cooling = FREE_DISTRICT_COOLING * bodyDef.coolingMultiplier * Weather.coolingFactor(body, state)
        for (pad in Districts.openPads(body, district)) {
            val own = padLoad(body, state, pad, fueled) ?: continue
            load.produced += own.produced
            load.demand += own.demand
            load.heat += own.heat
            load.cooling += own.cooling + own.ice
            load.shared += own.shared
            load.storage += own.storage
        }
        return load
    }

    /** What one building adds to its planet and its district. Null for one that is closed or an empty pad. */
    internal fun padLoad(
        body: BodyState,
        state: GameState,
        pad: Pad,
        fueled: Double = Fusion.fueledShare(body, state)
    ): PadLoad? {
        val def = Evolutions.workingDef(pad) ?: return null
        val district = Districts.districtOf(body.id, pad.index)
        val used = Catalog.useScale(pad.level, body.id)
        val made = Catalog.outputScale(pad.level, body.id) * DistrictLinks.outputMultiplier(body, pad.index)
        val source =
            when (def.type) {
                ModuleType.SOLAR_ARRAY -> Nights.sunAt(body, state, district)
                ModuleType.FUSION_REACTOR -> Fusion.outputWith(fueled)
                ModuleType.WIND_TURBINE -> Weather.windAt(body, state)
                else -> 1.0
            }
        val cooling = def.coolingProvided * made * Weather.coolingFactor(body, state)
        return PadLoad(
            produced =
                def.powerProduced * made * source * Overdrive.outputFactor(state, district) *
                    DysonSphere.powerFactor(state),
            demand =
                def.powerDemand * used * DistrictLinks.powerMultiplier(body, pad.index) *
                    DysonSphere.powerDemandFactor(state),
            heat = def.heatGenerated * used * Overdrive.heatFactor(state, district),
            cooling = cooling,
            shared = cooling * (def.sharedCooling + (district?.let { Districts.def(it).windShare } ?: 0.0)),
            storage = def.storage * made,
            ice = Ice.coolingUnder(body.id, pad, district)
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
