package com.orbitfoundry.sim

/** Small builders shared by the simulation tests. */
internal object TestStates {
    private val initial = SimulationEngine.createInitialState(seed = 7L)

    /** Room for everything, so that a test is only about storage when it says so. */
    private val roomySilo = SiloState(level = 12, shares = CommonSilo.evenShares(ResourceType.entries))
    private val rich = ResourceType.entries.associateWith { 20_000.0 }

    /** Every district open, only the named pads built. */
    fun body(
        id: BodyId,
        vararg modules: Pair<Int, ModuleType>,
        stock: Map<ResourceType, Double> = emptyMap(),
        level: Int = 1
    ): BodyState {
        val placed = modules.toMap()
        return initial.body(id).copy(
            unlocked = true,
            openDistricts = Districts.forBody(id).map { it.id }.toSet(),
            pads = List(Districts.padCount(id)) { Pad(it, placed[it], if (it in placed) level else 0) },
            stockpiles = stock,
            silo = roomySilo
        )
    }

    fun stateWith(vararg bodies: BodyState): GameState = bodies.fold(initial) { state, body -> state.withBody(body) }

    /** A full Earth that uses the whole chain, with several problems for the advisor to find. */
    fun populated(level: Int = 4): GameState =
        stateWith(
            body(
                BodyId.EARTH,
                0 to ModuleType.SOLAR_ARRAY,
                1 to ModuleType.ORE_EXTRACTOR,
                2 to ModuleType.ORE_EXTRACTOR,
                4 to ModuleType.ALLOY_SMELTER,
                5 to ModuleType.COMPONENT_FAB,
                6 to ModuleType.HULL_SHIPYARD,
                7 to ModuleType.RADIATOR_FIN,
                9 to ModuleType.SOLAR_ARRAY,
                10 to ModuleType.SOLAR_ARRAY,
                13 to ModuleType.FUEL_REFINERY,
                14 to ModuleType.LAUNCH_PAD,
                stock = rich,
                level = level
            ),
            body(BodyId.MOON, 0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR)
        ).copy(
            knowledge = TechId.entries.toSet(),
            routes =
                listOf(
                    CargoRoute(
                        "route_1",
                        BodyId.EARTH,
                        RouteDestination.BodyTarget(BodyId.MOON),
                        ResourceType.ALLOYS,
                        batchSize = 20.0
                    )
                )
        )

    fun send(
        state: GameState,
        vararg events: SimInputEvent
    ): StepResult = SimulationEngine.step(state, 0.0, events.toList())

    fun rejection(result: StepResult): RejectionReason? =
        result.emittedEvents.filterIsInstance<SimEmittedEvent.ActionRejected>().firstOrNull()?.reason
}
