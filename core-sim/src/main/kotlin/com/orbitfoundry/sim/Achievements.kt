package com.orbitfoundry.sim

object Achievements {
    fun evaluate(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val already = state.achievements.unlockedIds
        val earned = earnedIds(state) - already
        if (earned.isEmpty()) return state
        earned.forEach { events.add(SimEmittedEvent.AchievementUnlocked(it)) }
        return state.copy(achievements = AchievementFlags(already + earned))
    }

    private fun earnedIds(state: GameState): Set<String> {
        val built = state.body(BodyId.EARTH).builtPads().mapNotNull { it.activeType }
        return setOfNotNull(
            "first_module".takeIf { built.size >= 2 },
            "earth_foundry".takeIf { ModuleType.HULL_SHIPYARD in built },
            "moon_outpost".takeIf { state.body(BodyId.MOON).unlocked },
            "solar_network".takeIf { state.routes.isNotEmpty() }
        )
    }
}
