package com.orbitfoundry.sim

/** What the codes build. A world the player has built stays as it is, only higher. */
internal object CheatWorlds {
    private const val PLAN_LEVEL = 10

    /** What the player has built stays as it is, only higher. */
    private fun builtUp(
        state: GameState,
        world: BodyId,
        plan: List<ModuleType>
    ): GameState {
        val body = state.body(world)
        val pads =
            body.pads.map { pad ->
                val type = pad.moduleType ?: plan[pad.index]
                val built = if (pad.moduleType == null) Pad(pad.index, type) else pad
                CheatLevels.atLevel(built, maxOf(built.level, PLAN_LEVEL), body.id)
            }
        val open = Districts.forBody(world).map { it.id }.toSet()
        val goods = body.silo.known + plan.flatMap { Catalog.moduleDef(it).outputsPerSec.keys }
        val silo = CheatLevels.atLevel(body.silo, maxOf(body.silo.level, PLAN_LEVEL), body.id)
        val shares = CommonSilo.evenShares(goods.distinct())
        return state.withBody(
            CheatLevels.filled(body.copy(pads = pads, openDistricts = open, silo = silo.copy(shares = shares)))
        )
    }

    fun withSpaceport(state: GameState): GameState = builtUp(state, BodyId.EARTH, CheatPlans.earth)

    fun readyForMoon(state: GameState): GameState =
        readyFor(withRoad(withSpaceport(state), ProjectId.SATELLITE), ProjectId.MOON_LANDING)

    fun onMoon(state: GameState): GameState = withRoad(withSpaceport(state), ProjectId.MOON_LANDING)

    fun onMars(state: GameState): GameState {
        val moon = builtUp(Landing.settle(withFusion(state), mutableListOf()), BodyId.MOON, CheatPlans.moon)
        return withRoad(moon, ProjectId.MARS_LANDING)
    }

    fun withRobots(state: GameState): GameState =
        knowing(onMars(state), ProjectId.ROBOTICS, TechId.ROBOTICS, ResourceType.SILICA)

    fun onBelt(state: GameState): GameState {
        val mars = builtUp(Landing.settle(withRobots(state), mutableListOf()), BodyId.MARS, CheatPlans.mars)
        return withRoad(mars, ProjectId.BELT_LANDING)
    }

    fun withReclaimers(state: GameState): GameState =
        knowing(onBelt(state), ProjectId.RECYCLING, TechId.RECYCLING, ResourceType.TITANIUM)

    fun onEuropa(state: GameState): GameState {
        val belt = builtUp(Landing.settle(withReclaimers(state), mutableListOf()), BodyId.BELT, CheatPlans.belt)
        return withRoad(belt, ProjectId.EUROPA_LANDING)
    }

    fun withSuperconductors(state: GameState): GameState =
        knowing(onEuropa(state), ProjectId.SUPERCONDUCTION, TechId.SUPERCONDUCTORS, ResourceType.CRYO_ICE)

    fun readyForSphere(state: GameState): GameState {
        val settled = Landing.settle(withSuperconductors(state), mutableListOf())
        return Projects.findIdeas(builtUp(settled, BodyId.EUROPA, CheatPlans.europa), mutableListOf())
    }

    fun readyToSwitchOn(state: GameState): GameState =
        readyFor(withRoad(readyForSphere(state), ProjectId.DYSON_STATION), ProjectId.DYSON_CORE)

    /** Every world the crew has built up gets the material the new machine is made of. */
    private fun knowing(
        state: GameState,
        last: ProjectId,
        tech: TechId,
        material: ResourceType
    ): GameState {
        val built = withRoad(state, last)
        val older = built.bodies.values.filter { it.unlocked }.map { it.id }
        val ready =
            older.fold(built) { current, world ->
                val roomy = StoragePlanner.withRoomFor(current.body(world), current, listOf(material))
                current.withBody(CheatLevels.filled(roomy))
            }
        return ready.copy(knowledge = ready.knowledge + tech)
    }

    fun withFusion(state: GameState): GameState {
        val built = withRoad(withSpaceport(state), ProjectId.FUSION)
        val earth = StoragePlanner.withRoomFor(built.body(BodyId.EARTH), built, listOf(ResourceType.HELIUM3))
        return built.withBody(CheatLevels.filled(earth)).copy(knowledge = built.knowledge + TechId.FUSION)
    }
}

/** As if every project up to this one had been built. */
private fun withRoad(
    state: GameState,
    last: ProjectId
): GameState {
    // What there is to do on a world nobody has been to yet is left to the player.
    val before = ProjectId.entries.filter { it < last && state.body(Projects.def(it).district.bodyId).unlocked }
    val done =
        (before + last).associateWith {
            ProjectState(delivered = Projects.def(it).deliveries.size, isDone = true)
        }
    return state.copy(journey = JourneyState(state.journey.projects + done))
}

private fun readyFor(
    state: GameState,
    id: ProjectId
): GameState =
    if (state.journey.isDone(id)) {
        state
    } else {
        val ready = ProjectState(delivered = Projects.def(id).deliveries.size)
        state.copy(journey = JourneyState(state.journey.projects + (id to ready)))
    }

/** What goes on the pads that are still free, one building for each. */
private object CheatPlans {
    val earth =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.RADIATOR_FIN,
            ModuleType.ALLOY_SMELTER,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD,
            ModuleType.RADIATOR_FIN,
            ModuleType.SOLAR_ARRAY,
            ModuleType.SOLAR_ARRAY,
            ModuleType.SOLAR_ARRAY,
            ModuleType.RADIATOR_FIN,
            ModuleType.FUEL_REFINERY,
            ModuleType.LAUNCH_PAD,
            ModuleType.SOLAR_ARRAY
        )

    /** Harvesters, a little of everything and enough batteries for the night. */
    val moon =
        listOf(
            ModuleType.FUSION_REACTOR,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.ALLOY_SMELTER,
            ModuleType.RADIATOR_FIN,
            ModuleType.FUEL_REFINERY,
            ModuleType.LAUNCH_PAD,
            ModuleType.SOLAR_ARRAY,
            ModuleType.SOLAR_ARRAY
        )

    /** Built for storms, with a turbine and a battery to get through them. */
    val mars =
        listOf(
            ModuleType.FUSION_REACTOR,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.SILICA_SIFTER,
            ModuleType.RADIATOR_FIN,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD,
            ModuleType.ROBOT_HUB,
            ModuleType.RADIATOR_FIN,
            ModuleType.WIND_TURBINE,
            ModuleType.WIND_TURBINE,
            ModuleType.BATTERY_BANK,
            ModuleType.LAUNCH_PAD,
            ModuleType.FUEL_REFINERY,
            ModuleType.FUSION_REACTOR
        )

    /** Hot factories keep the drills beside them from freezing. */
    val europa =
        listOf(
            // The crew has brought this one along.
            ModuleType.SOLAR_ARRAY,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.ALLOY_SMELTER,
            ModuleType.ICE_DRILL,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD,
            ModuleType.SUPERCONDUCTOR,
            ModuleType.RADIATOR_FIN,
            ModuleType.FUSION_REACTOR,
            ModuleType.FUSION_REACTOR,
            ModuleType.RADIATOR_FIN,
            ModuleType.SOLAR_ARRAY,
            ModuleType.FUEL_REFINERY,
            ModuleType.LAUNCH_PAD,
            ModuleType.SOLAR_ARRAY
        )

    /** Miners on some of the rocks, while new ones drift in on the others. */
    val belt =
        listOf(
            ModuleType.TITANIUM_MINER,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.RADIATOR_FIN,
            ModuleType.FUSION_REACTOR,
            ModuleType.RADIATOR_FIN,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.RECLAIMER,
            ModuleType.RADIATOR_FIN,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.TITANIUM_MINER,
            ModuleType.FUSION_REACTOR,
            ModuleType.RADIATOR_FIN,
            ModuleType.FUSION_REACTOR,
            ModuleType.RADIATOR_FIN,
            ModuleType.LAUNCH_PAD,
            ModuleType.FUEL_REFINERY
        )
}

internal object CheatLevels {
    fun onWorlds(
        state: GameState,
        change: (BodyState) -> BodyState
    ): GameState =
        state.copy(
            bodies =
                state.bodies.mapValues {
                        (_, body) ->
                    if (body.unlocked) change(body) else body
                }
        )

    fun filled(body: BodyState): BodyState =
        body.copy(
            stockpiles =
                body.stockpiles +
                    body.silo.known.associateWith { maxOf(body.stock(it), CommonSilo.spaceFor(body.silo, it)) }
        )

    /** As if the levels had been paid for, so taking the building down gives back the right amount. */
    fun atLevel(
        pad: Pad,
        level: Int,
        bodyId: BodyId
    ): Pad {
        val type = pad.moduleType ?: return pad

        fun price(levels: IntRange) =
            levels.fold(emptyMap<ResourceType, Double>()) { sum, step ->
                ActionProcessor.addMaps(sum, Modernization.costForLevel(type, step, bodyId))
            }
        val paid = ActionProcessor.addMaps(pad.investedCost, price(pad.level + 1..level))
        return pad.copy(
            level = level,
            investedCost = ActionProcessor.subtractCost(paid, price(level + 1..pad.level)).filterValues { it > 0.0 },
            version = pad.version.takeIf { level >= EvolutionTier.VERSION.level },
            specialty = pad.specialty.takeIf { level >= EvolutionTier.SPECIALTY.level },
            refitSec = 0.0
        )
    }

    fun atLevel(
        silo: SiloState,
        level: Int,
        bodyId: BodyId
    ): SiloState =
        silo.copy(
            level = level,
            version = silo.version.takeIf { level >= EvolutionTier.VERSION.level },
            refitSec = 0.0,
            isModern = false,
            look = Modernization.sourceFor(level, bodyId)
        )
}
