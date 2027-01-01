package com.orbitfoundry.sim

/** The next step on the road, with how far along it is. */
sealed interface Goal {
    val progress: Double

    data class BuildFirst(val type: ModuleType) : Goal {
        override val progress: Double = 0.0
    }

    /** [resource] is the one furthest from done. */
    data class OpenDistrict(
        val district: DistrictId,
        val resource: ResourceType,
        val have: Double,
        val needed: Double,
        override val progress: Double
    ) : Goal

    /** [resource] is the one furthest from done. */
    data class Deliver(
        val project: ProjectId,
        val resource: ResourceType,
        val have: Double,
        val needed: Double,
        override val progress: Double
    ) : Goal

    data class Launch(val project: ProjectId) : Goal {
        override val progress: Double = 1.0
    }

    data class ReachLevel(
        val padIndex: Int,
        val type: ModuleType,
        val level: Int,
        val targetLevel: Int
    ) : Goal {
        override val progress: Double = level.toDouble() / targetLevel
    }
}

object GoalTracker {
    private sealed interface Step {
        data class Build(val type: ModuleType) : Step

        data class Open(val district: DistrictId) : Step
    }

    private val earthRoad: List<Step> =
        listOf(
            Step.Build(ModuleType.ORE_EXTRACTOR),
            Step.Build(ModuleType.ALLOY_SMELTER),
            Step.Open(DistrictId.EARTH_FOUNDRY_ROW),
            Step.Build(ModuleType.COMPONENT_FAB),
            Step.Open(DistrictId.EARTH_POWER_RIDGE),
            Step.Build(ModuleType.HULL_SHIPYARD),
            Step.Open(DistrictId.EARTH_SPACEPORT),
            Step.Build(ModuleType.FUEL_REFINERY)
        )

    private val moonRoad: List<Step> =
        listOf(
            Step.Build(ModuleType.ORE_EXTRACTOR),
            Step.Open(DistrictId.MOON_WORKS),
            Step.Build(ModuleType.HELIUM3_HARVESTER),
            Step.Build(ModuleType.LAUNCH_PAD),
            Step.Open(DistrictId.MOON_BRIGHT_RIDGE)
        )

    private val marsRoad: List<Step> =
        listOf(
            Step.Build(ModuleType.ORE_EXTRACTOR),
            Step.Build(ModuleType.SILICA_SIFTER),
            Step.Open(DistrictId.MARS_CANYON),
            Step.Build(ModuleType.ALLOY_SMELTER),
            Step.Open(DistrictId.MARS_WINDY_RIM),
            Step.Build(ModuleType.LAUNCH_PAD),
            Step.Open(DistrictId.MARS_PORT)
        )

    private val beltRoad: List<Step> =
        listOf(
            Step.Build(ModuleType.TITANIUM_MINER),
            Step.Build(ModuleType.ORE_EXTRACTOR),
            Step.Open(DistrictId.BELT_WORKS),
            Step.Build(ModuleType.ALLOY_SMELTER),
            Step.Open(DistrictId.BELT_DOCK),
            Step.Build(ModuleType.LAUNCH_PAD),
            Step.Open(DistrictId.BELT_FAR_ROCKS)
        )

    private val europaRoad: List<Step> =
        listOf(
            Step.Build(ModuleType.ORE_EXTRACTOR),
            Step.Build(ModuleType.ICE_DRILL),
            Step.Build(ModuleType.ALLOY_SMELTER),
            Step.Open(DistrictId.EUROPA_RIDGE),
            Step.Open(DistrictId.EUROPA_RIFT),
            Step.Build(ModuleType.LAUNCH_PAD),
            Step.Open(DistrictId.EUROPA_HARBOR)
        )

    /**
     * The next step on one world. Follows from the state alone, so nothing has to be saved and no goal can be missed.
     */
    fun current(
        state: GameState,
        bodyId: BodyId = BodyId.EARTH
    ): Goal? {
        val body = state.body(bodyId)
        // Supplies for the Moon have to leave from somewhere.
        val port = Step.Build(ModuleType.LAUNCH_PAD).takeIf { TechId.ROCKETRY in state.knowledge }
        val road =
            when (bodyId) {
                BodyId.EARTH -> earthRoad + listOfNotNull(port)
                BodyId.MOON -> moonRoad
                BodyId.MARS -> marsRoad
                BodyId.BELT -> beltRoad
                BodyId.EUROPA -> europaRoad
            }
        val project = Projects.current(state, bodyId)
        return road.firstNotNullOfOrNull { step ->
            when (step) {
                is Step.Build ->
                    Goal.BuildFirst(step.type).takeIf { body.pads.none { pad -> pad.activeType == step.type } }
                is Step.Open -> openGoal(body, step.district)
            }
        } ?: project?.let { projectGoal(state, body, it) } ?: nextLevelGoal(body)
    }

    /**
     * The best pad for a first [type]: a free one that fits, or any free one. On a full planet the lowest building that
     * has a twin, because swapping that one breaks nothing and gives back everything paid for it.
     */
    fun placeFor(
        body: BodyState,
        type: ModuleType
    ): Int? {
        val counts = body.builtPads().groupingBy { it.activeType }.eachCount()
        val places =
            body.freePads().ifEmpty {
                val twins = body.builtPads().filter { (counts[it.activeType] ?: 0) > 1 }
                twins.filter { pad -> pad.level == twins.minOf { it.level } }
            }
        val fitting =
            places.firstOrNull { pad ->
                Districts.districtOf(body.id, pad.index)?.let { Districts.isFit(it, type) } == true
            }
        return (fitting ?: places.firstOrNull())?.index
    }

    private fun projectGoal(
        state: GameState,
        body: BodyState,
        id: ProjectId
    ): Goal {
        val shares =
            Projects.nextDelivery(state, id).orEmpty().map { (resource, needed) ->
                val have = body.stock(resource)
                Goal.Deliver(id, resource, have, needed, (have / needed).coerceIn(0.0, 1.0))
            }
        return shares.minByOrNull { it.progress } ?: Goal.Launch(id)
    }

    private fun openGoal(
        body: BodyState,
        district: DistrictId
    ): Goal.OpenDistrict? {
        if (district in body.openDistricts) return null
        val shares =
            Districts.def(district).openCost.map { (resource, needed) ->
                Goal.OpenDistrict(
                    district = district,
                    resource = resource,
                    have = body.stock(resource),
                    needed = needed,
                    progress = (body.stock(resource) / needed).coerceIn(0.0, 1.0)
                )
            }
        return shares.minByOrNull { it.progress }
    }

    private fun nextLevelGoal(body: BodyState): Goal.ReachLevel? =
        body.builtPads()
            .mapNotNull { pad ->
                val type = pad.activeType
                val target = Catalog.nextMilestone(pad.level)
                if (type == null || target == null) null else Goal.ReachLevel(pad.index, type, pad.level, target)
            }.maxWithOrNull(compareBy<Goal.ReachLevel> { it.progress }.thenByDescending { it.padIndex })
}
