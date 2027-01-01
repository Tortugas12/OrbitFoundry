package com.orbitfoundry.sim

/**
 * The ice of Europa. It cools everything that stands on it, the bigger the more, so a district is as warm as its
 * buildings are on average. Too warm, and the ice thins and everything there slows down, like heat does anywhere. Too
 * cold, and the drills freeze. So drills like a hot neighbor, and a hot factory likes drills around it.
 */
object Ice {
    /** What the ice takes from every building of the first level. */
    const val COOLING = 5.0

    /** Below this share of its cooling a district is too cold for drills. */
    const val COLD_LINE = 0.5

    /** The submarine has found warm springs, and the drills are fed from those. */
    const val SPRING_LINE = 0.3

    /** What a drill still does in the coldest district. */
    const val FROZEN_WORK = 0.4

    /** Less cold than this isn't worth a word. */
    private const val NOTABLE = 0.9

    private val drills = setOf(ModuleType.ORE_EXTRACTOR, ModuleType.ICE_DRILL)

    /** Things worth building just to have some warmth next to the drills. */
    private val warmers =
        listOf(
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD,
            ModuleType.FUEL_REFINERY,
            ModuleType.ROBOT_HUB
        )

    fun isDrill(type: ModuleType?): Boolean = type in drills

    fun coldLine(state: GameState): Double = if (state.journey.isDone(ProjectId.SUBMARINE)) SPRING_LINE else COLD_LINE

    /** How cold it may get in °F before the drills freeze. Null where there is no ice below. */
    fun coldLimit(
        district: DistrictId,
        state: GameState
    ): Double? =
        if (Districts.def(district).standsOnIce) {
            Catalog.bodyDef(district.bodyId).baseTemperature + Temperature.ZONE_SPAN * coldLine(state)
        } else {
            null
        }

    /** The same, but only where a drill stands that the cold would bother. */
    fun coldLimitNow(
        body: BodyState,
        district: DistrictId,
        state: GameState
    ): Double? = if (hasDrill(body, district)) coldLimit(district, state) else null

    internal fun hasDrill(
        body: BodyState,
        district: DistrictId
    ): Boolean = Districts.padIndices(district).any { isDrill(body.pads[it].activeType) }

    /** What the ice below one building takes away. */
    internal fun coolingUnder(
        bodyId: BodyId,
        pad: Pad,
        district: DistrictId?
    ): Double =
        if (district != null && Districts.def(district).standsOnIce) {
            COOLING * Catalog.useScale(pad.level, bodyId)
        } else {
            0.0
        }

    /** The share of their speed that drills have in a district, from its heat and its cooling. */
    internal fun drillWork(
        district: DistrictId,
        state: GameState,
        heat: Double,
        cooling: Double
    ): Double {
        if (!Districts.def(district).standsOnIce || cooling <= 0.0) return 1.0
        val warmth = heat / cooling / coldLine(state)
        return (FROZEN_WORK + (1.0 - FROZEN_WORK) * warmth).coerceIn(FROZEN_WORK, 1.0)
    }

    /** How the cold changes the work of one building. */
    fun workFactor(
        type: ModuleType?,
        district: DistrictBudget?
    ): Double = if (isDrill(type)) district?.drillWork ?: 1.0 else 1.0

    /** True once a drill has stood in the cold, so everybody has seen what that does. */
    internal fun hasSeenFrost(
        body: BodyState,
        state: GameState
    ): Boolean = body.unlocked && coldDistricts(body, ThrottleCalculator.computeBodyBudget(body, state)).isNotEmpty()

    /** The coldest district that has a drill in it. */
    internal fun problemOf(
        body: BodyState,
        budget: BodyBudget
    ): Problem.Freezing? =
        coldDistricts(body, budget).filter { it.drillWork < NOTABLE }.minByOrNull { it.drillWork }
            ?.let { Problem.Freezing(it.id) }

    private fun coldDistricts(
        body: BodyState,
        budget: BodyBudget
    ): List<DistrictBudget> {
        val cold = budget.districts.values.filter { it.isCold }
        return cold.filter { district -> Districts.openPads(body, district.id).any { isDrill(it.activeType) } }
    }

    /** Ways to bring warmth to a district: build it, bring it from elsewhere, or let a drill run hot. */
    internal fun waysToWarm(
        body: BodyState,
        state: GameState,
        district: DistrictId
    ): List<SimInputEvent> {
        val here = Districts.padIndices(district).toSet()
        val free = body.freePads().firstOrNull { it.index in here }
        val types = warmers.filter { Catalog.isAvailable(it, body.id, state) }
        val builds =
            free?.let { pad -> types.map { SimInputEvent.BuildModule(body.id, pad.index, it) } }.orEmpty()
        val cool = body.builtPads().filter { it.index in here && !isDrill(it.activeType) }
        val targets = cool + listOfNotNull(free)
        val warm = body.builtPads().filter { it.index !in here && it.activeType in warmers }
        val trades =
            warm.flatMap { from -> targets.map { SimInputEvent.MoveModule(body.id, from.index, it.index) } }
        return builds + trades
    }
}
