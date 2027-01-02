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

    /** A world as the crew will find it. */
    internal fun newBody(id: BodyId): BodyState {
        val isEarth = id == BodyId.EARTH
        val firstSolar =
            Pad(0, ModuleType.SOLAR_ARRAY, 1, Catalog.moduleCostForLevel(ModuleType.SOLAR_ARRAY, 1))
        return BodyState(
            id = id,
            unlocked = isEarth,
            openDistricts = setOf(Districts.firstOf(id)),
            pads = List(Districts.padCount(id)) { if (isEarth && it == 0) firstSolar else Pad(it) },
            stockpiles = if (isEarth) startingStock else emptyMap(),
            silo = CommonSilo.start
        )
    }

    fun step(
        state: GameState,
        deltaSec: Double,
        inputEvents: List<SimInputEvent> = emptyList(),
        shuttlesFly: Boolean = true,
        pace: Double = 1.0
    ): StepResult {
        val events = mutableListOf<SimEmittedEvent>()
        var current = state
        for (input in inputEvents) {
            current = ActionProcessor.processEvent(current, input, events)
        }
        if (deltaSec > 0.0 && deltaSec.isFinite()) {
            val ready = current.copy(overdrive = Overdrive.cool(current.overdrive, deltaSec))
            val flown = if (shuttlesFly) SupplyShuttles.advance(ready, deltaSec) else ready
            val produced = flown.copy(bodies = BodyProductionStep.advanceBodies(flown, deltaSec, pace))
            val (moved, cargoEvents) = Shipping.advance(produced, deltaSec)
            events.addAll(cargoEvents)
            val built = DysonStation.advance(moved, deltaSec, events)
            current =
                built.copy(
                    simTimeSec = built.simTimeSec + deltaSec,
                    totalTicksSimulated = built.totalTicksSimulated + 1L
                )
        }
        val settled = StoragePlanner.prepareUpgrades(Landing.settle(current, events))
        val inspired = Crew.listen(Projects.findIdeas(settled, events), events)
        return StepResult(state = Achievements.evaluate(inspired, events), emittedEvents = events)
    }
}
