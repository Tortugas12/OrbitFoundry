package com.orbitfoundry.sim

/**
 * Codes for trying things out, typed into the settings. Upper and lower case and spaces don't matter.
 *
 * - `SPACEPORT`: all of Earth is open and built, with the way to space still ahead.
 * - `LIFTOFF`: the Moon rocket stands ready to go.
 * - `MOON`: the crew lands on the Moon.
 * - `FUSION`: the same, and Earth knows how to build Fusion Reactors.
 * - `MARS`: the Moon is built up as well, and the crew lands on Mars.
 * - `ROBOTS`: the same, and every world knows how to build Robot Hubs.
 * - `LEVEL 10`: every building and silo is at this level, 1 to 25.
 * - `FILL`: every silo is full.
 * - `HOUR`: one hour goes by at full speed.
 *
 * Codes belong to the standard game. In any other difficulty or challenge mode they do nothing.
 */
object CheatCodes {
    private const val PLAN_LEVEL = 10
    private const val HOUR_MINUTES = 60
    private const val MINUTE_SEC = 60.0
    private const val LEVEL_WORD = "LEVEL"

    /** What goes on the pads that are still free. */
    private val earthPlan =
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

    internal fun enter(
        state: GameState,
        text: String,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val isStandard = state.difficulty == Difficulty.RELAXED
        val code = if (isStandard) text.filterNot { it.isWhitespace() }.uppercase() else ""
        val after =
            when {
                code == "HOUR" -> hourLater(state, events)
                code in jumps -> jumps.getValue(code)(state)
                else -> levelIn(code)?.let { atLevel(state, it) } ?: state
            }
        val worked = after != state
        events.add(if (worked) SimEmittedEvent.CodeWorked else rejected)
        return after
    }

    private val jumps: Map<String, (GameState) -> GameState> =
        mapOf(
            "SPACEPORT" to { builtUp(it, BodyId.EARTH, earthPlan) },
            "LIFTOFF" to {
                val ready = withRoad(builtUp(it, BodyId.EARTH, earthPlan), ProjectId.SATELLITE)
                readyFor(ready, ProjectId.MOON_LANDING)
            },
            "MOON" to { withRoad(builtUp(it, BodyId.EARTH, earthPlan), ProjectId.MOON_LANDING) },
            "FUSION" to ::withFusion,
            "MARS" to ::onMars,
            "ROBOTS" to ::withRobots,
            "FILL" to { onWorlds(it, ::filled) }
        )

    private val rejected = SimEmittedEvent.ActionRejected(RejectionReason.UNKNOWN_CODE)

    private fun levelIn(code: String): Int? =
        code.removePrefix(LEVEL_WORD).toIntOrNull()?.takeIf {
            code.startsWith(LEVEL_WORD) && it in 1..Catalog.MAX_LEVEL
        }

    private fun onWorlds(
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
                atLevel(built, maxOf(built.level, PLAN_LEVEL), body.id)
            }
        val open = Districts.forBody(world).map { it.id }.toSet()
        val goods = body.silo.known + plan.flatMap { Catalog.moduleDef(it).outputsPerSec.keys }
        val silo = atLevel(body.silo, maxOf(body.silo.level, PLAN_LEVEL), body.id)
        val shares = CommonSilo.evenShares(goods.distinct())
        return state.withBody(filled(body.copy(pads = pads, openDistricts = open, silo = silo.copy(shares = shares))))
    }

    /** Harvesters, a little of everything and enough batteries for the night. */
    private val moonPlan =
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

    private fun onMars(state: GameState): GameState {
        val fused = withFusion(state)
        val events = mutableListOf<SimEmittedEvent>()
        val moon = Landing.settle(fused, events).let { builtUp(it, BodyId.MOON, moonPlan) }
        return withRoad(moon, ProjectId.MARS_LANDING)
    }

    private fun withRobots(state: GameState): GameState {
        val built = withRoad(onMars(state), ProjectId.ROBOTICS)
        val silica = listOf(ResourceType.SILICA)
        val ready =
            listOf(BodyId.EARTH, BodyId.MOON).fold(built) { current, world ->
                val roomy = StoragePlanner.withRoomFor(current.body(world), current, silica)
                current.withBody(filled(roomy))
            }
        return ready.copy(knowledge = ready.knowledge + TechId.ROBOTICS)
    }

    private fun withRoad(
        state: GameState,
        last: ProjectId
    ): GameState {
        val done =
            ProjectId.entries.filter { it <= last }.associateWith {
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

    private fun withFusion(state: GameState): GameState {
        val built = withRoad(builtUp(state, BodyId.EARTH, earthPlan), ProjectId.FUSION)
        val earth = StoragePlanner.withRoomFor(built.body(BodyId.EARTH), built, listOf(ResourceType.HELIUM3))
        return built.withBody(filled(earth)).copy(knowledge = built.knowledge + TechId.FUSION)
    }

    private fun filled(body: BodyState): BodyState =
        body.copy(
            stockpiles =
                body.stockpiles +
                    body.silo.known.associateWith { maxOf(body.stock(it), CommonSilo.spaceFor(body.silo, it)) }
        )

    private fun hourLater(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        (1..HOUR_MINUTES).fold(state) { current, _ ->
            val step = SimulationEngine.step(current, MINUTE_SEC, shuttlesFly = false)
            events.addAll(step.emittedEvents)
            step.state
        }

    private fun atLevel(
        state: GameState,
        level: Int
    ): GameState {
        val raised =
            onWorlds(state) { body ->
                val pads = body.pads.map { if (it.activeType == null) it else atLevel(it, level, body.id) }
                body.copy(pads = pads, silo = atLevel(body.silo, level, body.id))
            }
        // What is taken down again gives everything back, and that needs a place.
        return raised.bodies.values.filter { it.unlocked }.fold(raised) { current, body ->
            val sources = (1..level).mapNotNull { Modernization.sourceFor(it, body.id) }.distinct()
            val new = sources.mapNotNull { Modernization.materialOf(it) }.filter { it !in body.silo.shares }
            current.withBody(StoragePlanner.withRoomFor(body, current, new))
        }
    }

    /** As if the levels had been paid for, so taking the building down gives back the right amount. */
    private fun atLevel(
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

    private fun atLevel(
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
