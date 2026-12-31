package com.orbitfoundry.sim

/** What happens when the crew sets foot on a new world. */
object Landing {
    /** Enough for a first extractor, a first factory and the next district. The rest can follow from Earth. */
    private val starterKit =
        mapOf(ResourceType.ORE to 600.0, ResourceType.ALLOYS to 700.0, ResourceType.COMPONENTS to 200.0)

    /** Follows from the project being done, so a landing from an older save counts as well. */
    fun settle(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val moon = state.body(BodyId.MOON)
        if (moon.unlocked || !state.journey.isDone(ProjectId.MOON_LANDING)) return state
        events.add(SimEmittedEvent.WorldReached(moon.id))
        val solar = ModuleType.SOLAR_ARRAY
        val panel = Pad(0, solar, level = 1, investedCost = Catalog.moduleCostForLevel(solar, 1))
        val settled =
            moon.copy(
                unlocked = true,
                pads = moon.pads.map { if (it.index == panel.index) panel else it },
                stockpiles = starterKit,
                silo = CommonSilo.start.copy(shares = CommonSilo.evenShares(starterKit.keys)),
                landedAtSec = state.simTimeSec
            )
        return makeRoomAtHome(state.withBody(settled)).copy(knowledge = state.knowledge + TechId.ROCKETRY)
    }

    /** From now on Earth can use what the Moon has. */
    private fun makeRoomAtHome(state: GameState): GameState =
        state.withBody(StoragePlanner.withRoomFor(state.body(BodyId.EARTH), state, listOf(ResourceType.HELIUM3)))
}
