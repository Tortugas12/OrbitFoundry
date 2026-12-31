package com.orbitfoundry.sim

/**
 * Codes for trying things out, typed into the settings. Upper and lower case and spaces don't matter.
 *
 * - `SPACEPORT`: all of Earth is open and built, with the way to space still ahead.
 * - `LIFTOFF`: the Moon rocket stands ready to go.
 * - `MOON`: the crew lands on the Moon.
 * - `FUSION`: the same, and Earth knows how to build Fusion Reactors.
 * - `LEVEL 10`: every building and silo is at this level, 1 to 25.
 * - `FILL`: every silo is full.
 * - `HOUR`: one hour goes by at full speed.
 *
 * Codes belong to the standard game. In any other difficulty or challenge mode they do nothing.
 */
object CheatCodes {
    private const val EARTH_LEVEL = 10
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
            when (code) {
                "SPACEPORT" -> builtUpEarth(state)
                "LIFTOFF" ->
                    withRoad(
                        builtUpEarth(state),
                        ProjectId.SATELLITE
                    ).let { readyFor(it, ProjectId.MOON_LANDING) }
                "MOON" -> withRoad(builtUpEarth(state), ProjectId.MOON_LANDING)
                "FUSION" -> withFusion(state)
                "FILL" -> onWorlds(state, ::filled)
                "HOUR" -> hourLater(state, events)
                else -> levelIn(code)?.let { level -> atLevel(state, level) } ?: state
            }
        val worked = after != state
        events.add(if (worked) SimEmittedEvent.CodeWorked else rejected)
        return after
    }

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
    private fun builtUpEarth(state: GameState): GameState {
        val earth = state.body(BodyId.EARTH)
        val pads =
            earth.pads.map { pad ->
                val type = pad.moduleType ?: earthPlan[pad.index]
                val built = if (pad.moduleType == null) Pad(pad.index, type) else pad
                atLevel(built, maxOf(built.level, EARTH_LEVEL), earth.id)
            }
        val open = Districts.forBody(BodyId.EARTH).map { it.id }.toSet()
        val goods = earth.silo.known + earthPlan.flatMap { Catalog.moduleDef(it).outputsPerSec.keys }
        val silo = atLevel(earth.silo, maxOf(earth.silo.level, EARTH_LEVEL), earth.id)
        val shares = CommonSilo.evenShares(goods.distinct())
        return state.withBody(filled(earth.copy(pads = pads, openDistricts = open, silo = silo.copy(shares = shares))))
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
        val built = withRoad(builtUpEarth(state), ProjectId.FUSION)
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
        if (!Modernization.needsHelium(level, BodyId.EARTH)) return raised
        // What is taken down again gives its Helium-3 back, and that needs a place.
        val earth = raised.body(BodyId.EARTH)
        return raised.withBody(StoragePlanner.withRoomFor(earth, raised, listOf(ResourceType.HELIUM3)))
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
            isModern = Modernization.needsHelium(level, bodyId)
        )
}
