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

    /** Follows from the state alone, so nothing has to be saved and no goal can be missed. */
    fun current(state: GameState): Goal? {
        val earth = state.body(BodyId.EARTH)
        return earthRoad.firstNotNullOfOrNull { step ->
            when (step) {
                is Step.Build ->
                    Goal.BuildFirst(step.type).takeIf { earth.pads.none { pad -> pad.activeType == step.type } }
                is Step.Open -> openGoal(earth, step.district)
            }
        } ?: Projects.current(state)?.let { projectGoal(state, earth, it) } ?: nextLevelGoal(earth)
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
