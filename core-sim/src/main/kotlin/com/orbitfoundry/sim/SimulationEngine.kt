package com.orbitfoundry.sim

object SimulationEngine {
    private const val STARTING_ORE = 120.0
    private const val STARTING_ALLOYS = 40.0
    private const val STARTING_FUEL = 20.0

    fun createInitialState(
        seed: Long = GameState.DEFAULT_SEED,
        nowEpochSec: Long = 0L
    ): GameState {
        val bodies =
            BodyId.entries.associateWith { bodyId ->
                val def = Catalog.bodyDef(bodyId)
                val slots =
                    MutableList(def.initialSlots) { idx ->
                        if (bodyId == BodyId.EARTH && idx == 0) {
                            RingSlot(
                                index = 0,
                                moduleType = ModuleType.SOLAR_ARRAY,
                                level = 1,
                                investedCost = Catalog.moduleCostForLevel(ModuleType.SOLAR_ARRAY, 1)
                            )
                        } else {
                            RingSlot(index = idx)
                        }
                    }
                val stockpiles =
                    if (bodyId == BodyId.EARTH) {
                        mapOf(
                            ResourceType.ORE to STARTING_ORE,
                            ResourceType.ALLOYS to STARTING_ALLOYS,
                            ResourceType.FUEL to STARTING_FUEL
                        )
                    } else {
                        emptyMap()
                    }
                BodyState(
                    id = bodyId,
                    unlocked = bodyId == BodyId.EARTH,
                    slotCount = def.initialSlots,
                    slots = slots,
                    stockpiles = stockpiles
                )
            }
        return GameState(
            rngState = seed,
            lastSavedEpochSec = nowEpochSec,
            currentSystem = DeterministicRng.generateStarSystem(seed, 0),
            bodies = bodies
        )
    }

    fun step(
        state: GameState,
        deltaSec: Double,
        inputEvents: List<SimInputEvent> = emptyList(),
        allowBoostSpawn: Boolean = true
    ): StepResult {
        val events = mutableListOf<SimEmittedEvent>()
        var current = state
        for (input in inputEvents) {
            current = ActionProcessor.processEvent(current, input, events)
        }
        if (deltaSec > 0.0 && !deltaSec.isNaN() && deltaSec.isFinite()) {
            val nextOverdrive = advanceOverdrive(current.overdrive, deltaSec, allowBoostSpawn)
            val bodiesAfterProd =
                BodyProductionStep.advanceBodies(
                    current.copy(overdrive = nextOverdrive),
                    deltaSec
                )
            val withProduction =
                current.copy(
                    overdrive = nextOverdrive,
                    bodies = bodiesAfterProd
                )
            val (afterCargo, cargoEvents) = CargoLogisticsStep.advanceLogistics(withProduction, deltaSec)
            events.addAll(cargoEvents)
            current =
                afterCargo.copy(
                    simTimeSec = afterCargo.simTimeSec + deltaSec,
                    totalTicksSimulated = afterCargo.totalTicksSimulated + 1L
                )
        }
        current = ProgressionHandlers.evaluateFtueAndAchievements(current, events)
        return StepResult(state = current, emittedEvents = events)
    }

    private fun advanceOverdrive(
        overdrive: OverdriveState,
        deltaSec: Double,
        allowBoostSpawn: Boolean
    ): OverdriveState {
        val nextActive = (overdrive.activeRemainingSec - deltaSec).coerceAtLeast(0.0)
        val nextCooldown = (overdrive.cooldownRemainingSec - deltaSec).coerceAtLeast(0.0)
        if (!allowBoostSpawn || overdrive.boostShuttleReady) {
            return overdrive.copy(
                activeRemainingSec = nextActive,
                cooldownRemainingSec = nextCooldown
            )
        }
        val nextSpawn = overdrive.nextBoostSpawnSec - deltaSec
        return if (nextSpawn <= 0.0) {
            overdrive.copy(
                activeRemainingSec = nextActive,
                cooldownRemainingSec = nextCooldown,
                boostShuttleReady = true,
                nextBoostSpawnSec = 0.0
            )
        } else {
            overdrive.copy(
                activeRemainingSec = nextActive,
                cooldownRemainingSec = nextCooldown,
                nextBoostSpawnSec = nextSpawn
            )
        }
    }
}
