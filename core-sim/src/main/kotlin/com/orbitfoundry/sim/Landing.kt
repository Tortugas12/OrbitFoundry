package com.orbitfoundry.sim

/** What happens when the crew sets foot on a new world. */
object Landing {
    private data class Arrival(
        val world: BodyId,
        val project: ProjectId,
        /** Enough for a first extractor, a first factory and the next district. The rest can follow from home. */
        val kit: Map<ResourceType, Double>,
        /** What the crew learns by getting there. */
        val teaches: TechId? = null
    )

    private val arrivals =
        listOf(
            Arrival(
                world = BodyId.MOON,
                project = ProjectId.MOON_LANDING,
                kit =
                    mapOf(ResourceType.ORE to 600.0, ResourceType.ALLOYS to 700.0, ResourceType.COMPONENTS to 200.0),
                teaches = TechId.ROCKETRY
            ),
            Arrival(
                world = BodyId.MARS,
                project = ProjectId.MARS_LANDING,
                kit =
                    mapOf(
                        ResourceType.ORE to 2_000.0,
                        ResourceType.ALLOYS to 2_400.0,
                        ResourceType.COMPONENTS to 800.0,
                        ResourceType.HELIUM3 to 300.0
                    ),
                teaches = TechId.WIND_POWER
            ),
            Arrival(
                world = BodyId.BELT,
                project = ProjectId.BELT_LANDING,
                kit =
                    mapOf(
                        ResourceType.ORE to 4_000.0,
                        ResourceType.ALLOYS to 5_000.0,
                        ResourceType.COMPONENTS to 1_600.0,
                        ResourceType.HELIUM3 to 600.0
                    )
            ),
            Arrival(
                world = BodyId.EUROPA,
                project = ProjectId.EUROPA_LANDING,
                kit =
                    mapOf(
                        ResourceType.ORE to 8_000.0,
                        ResourceType.ALLOYS to 10_000.0,
                        ResourceType.COMPONENTS to 3_200.0,
                        ResourceType.HELIUM3 to 1_000.0
                    )
            )
        )

    /** Follows from the project being done, so a landing from an older save counts as well. */
    fun settle(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        arrivals.fold(state) { current, arrival ->
            val isDue = !current.body(arrival.world).unlocked && current.journey.isDone(arrival.project)
            if (isDue) settle(current, arrival, events) else current
        }

    private fun settle(
        state: GameState,
        arrival: Arrival,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        events.add(SimEmittedEvent.WorldReached(arrival.world))
        val world = state.body(arrival.world)
        val solar = ModuleType.SOLAR_ARRAY
        val panel = Pad(0, solar, level = 1, investedCost = Catalog.moduleCostForLevel(solar, 1))
        val settled =
            world.copy(
                unlocked = true,
                pads = world.pads.map { if (it.index == panel.index) panel else it },
                stockpiles = arrival.kit,
                silo = CommonSilo.start.copy(shares = CommonSilo.evenShares(arrival.kit.keys)),
                landedAtSec = state.simTimeSec
            )
        val learned = state.withBody(settled).copy(knowledge = state.knowledge + setOfNotNull(arrival.teaches))
        return makeRoomAtHome(learned, arrival.world)
    }

    /** From now on all the older worlds can use what the new one has. */
    private fun makeRoomAtHome(
        state: GameState,
        newWorld: BodyId
    ): GameState {
        val material = Modernization.materialOf(newWorld) ?: return state
        return BodyId.entries.filter { it < newWorld && state.body(it).unlocked }.fold(state) { current, world ->
            current.withBody(StoragePlanner.withRoomFor(current.body(world), current, listOf(material)))
        }
    }
}
