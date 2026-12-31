package com.orbitfoundry.sim

object SimulationEngine {
    private val startingStock =
        mapOf(ResourceType.ORE to 200.0, ResourceType.ALLOYS to 80.0)

    fun createInitialState(
        seed: Long = GameState.DEFAULT_SEED,
        nowEpochSec: Long = 0L
    ): GameState =
        GameState(
            rngState = seed,
            lastSavedEpochSec = nowEpochSec,
            bodies = BodyId.entries.associateWith { newBody(it) }
        )

    private fun newBody(id: BodyId): BodyState {
        val isEarth = id == BodyId.EARTH
        val firstSolar =
            Pad(0, ModuleType.SOLAR_ARRAY, 1, Catalog.moduleCostForLevel(ModuleType.SOLAR_ARRAY, 1))
        return BodyState(
            id = id,
            unlocked = isEarth,
            openDistricts = setOf(Districts.firstOf(id)),
            pads = List(Districts.padCount(id)) { if (isEarth && it == 0) firstSolar else Pad(it) },
            stockpiles = if (isEarth) startingStock else emptyMap()
        )
    }

    fun step(
        state: GameState,
        deltaSec: Double,
        inputEvents: List<SimInputEvent> = emptyList(),
        shuttlesFly: Boolean = true
    ): StepResult {
        val events = mutableListOf<SimEmittedEvent>()
        var current = state
        for (input in inputEvents) {
            current = ActionProcessor.processEvent(current, input, events)
        }
        if (deltaSec > 0.0 && deltaSec.isFinite()) {
            val ready = current.copy(overdrive = cool(current.overdrive, deltaSec))
            val flown = if (shuttlesFly) SupplyShuttles.advance(ready, deltaSec) else ready
            val produced = flown.copy(bodies = BodyProductionStep.advanceBodies(flown, deltaSec))
            val (moved, cargoEvents) = CargoLogisticsStep.advanceLogistics(produced, deltaSec)
            events.addAll(cargoEvents)
            current =
                moved.copy(
                    simTimeSec = moved.simTimeSec + deltaSec,
                    totalTicksSimulated = moved.totalTicksSimulated + 1L
                )
        }
        return StepResult(state = Achievements.evaluate(current, events), emittedEvents = events)
    }

    private fun cool(
        overdrive: OverdriveState,
        deltaSec: Double
    ): OverdriveState =
        overdrive.copy(
            activeRemainingSec = (overdrive.activeRemainingSec - deltaSec).coerceAtLeast(0.0),
            cooldownRemainingSec = (overdrive.cooldownRemainingSec - deltaSec).coerceAtLeast(0.0)
        )
}
