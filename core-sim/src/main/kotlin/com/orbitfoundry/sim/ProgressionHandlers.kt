package com.orbitfoundry.sim

object ProgressionHandlers {
    private const val OVERDRIVE_DURATION_SEC = 30.0
    private const val OVERDRIVE_COOLDOWN_SEC = 90.0
    private const val BLUEPRINTS_PER_JUMP = 1
    private const val FTUE_MIN_MODULES_FOR_ZOOM = 3

    fun processEvent(
        state: GameState,
        event: SimInputEvent,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        when (event) {
            is SimInputEvent.CreateOrUpdateRoute -> handleRouteUpdate(state, event, events)
            is SimInputEvent.ToggleRoute -> handleToggleRoute(state, event, events)
            is SimInputEvent.RemoveRoute -> state.copy(routes = state.routes.filterNot { it.id == event.routeId })
            is SimInputEvent.SelectTech -> handleSelectTech(state, event, events)
            SimInputEvent.TriggerOverdrive -> handleOverdrive(state, events)
            SimInputEvent.ClaimBoostShuttle -> handleClaimBoost(state, events)
            SimInputEvent.TriggerFtlJump -> handleFtlJump(state, events)
            is SimInputEvent.SelectFtlPerk -> handleSelectFtlPerk(state, event, events)
            SimInputEvent.MarkZoomedOutForFtue -> handleFtueZoomOut(state)
            else -> state
        }

    fun evaluateFtueAndAchievements(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val earth = state.bodies.getValue(BodyId.EARTH)
        val earthModules = earth.slots.mapNotNull { it.moduleType }
        val nextFtue = computeNextFtue(state.ftueStep, earthModules)
        val newAchievements = computeNewAchievements(state, earthModules)
        for (id in newAchievements) {
            events.add(SimEmittedEvent.AchievementUnlocked(id))
        }
        return if (nextFtue == state.ftueStep && newAchievements.isEmpty()) {
            state
        } else {
            state.copy(
                ftueStep = nextFtue,
                achievements = AchievementFlags(state.achievements.unlockedIds + newAchievements)
            )
        }
    }

    private fun handleRouteUpdate(
        state: GameState,
        event: SimInputEvent.CreateOrUpdateRoute,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val source = ActionProcessor.requireUnlockedBody(state, event.sourceBody, events) ?: return state
        val hasPad = source.slots.any { it.moduleType == ModuleType.LAUNCH_PAD && it.level > 0 }
        if (!hasPad) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.NO_LAUNCH_PAD))
            return state
        }
        if (!isValidDestination(state, event.sourceBody, event.destination)) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INVALID_ROUTE))
            return state
        }
        val clampedBatch = event.batchSize.coerceIn(Catalog.MIN_BATCH_SIZE, Catalog.MAX_BATCH_SIZE)
        val routeId = event.routeId ?: "route_${state.nextRouteSeq}"
        val nextSeq = if (event.routeId == null) state.nextRouteSeq + 1 else state.nextRouteSeq
        val existingIdx = state.routes.indexOfFirst { it.id == routeId }
        // Editing a route keeps its cooldown and paused state, so edits cannot force extra launches.
        val base =
            state.routes.getOrNull(existingIdx)
                ?: CargoRoute(routeId, event.sourceBody, event.destination, event.resource, clampedBatch)
        val newRoute =
            base.copy(
                sourceBody = event.sourceBody,
                destination = event.destination,
                resource = event.resource,
                batchSize = clampedBatch
            )
        val updatedRoutes =
            if (existingIdx >= 0) {
                state.routes.toMutableList().apply { set(existingIdx, newRoute) }
            } else {
                state.routes + newRoute
            }
        events.add(SimEmittedEvent.RouteUpdated(routeId))
        return state.copy(routes = updatedRoutes, nextRouteSeq = nextSeq)
    }

    private fun handleToggleRoute(
        state: GameState,
        event: SimInputEvent.ToggleRoute,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val updated =
            state.routes.map { route ->
                if (route.id == event.routeId) route.copy(enabled = event.enabled) else route
            }
        events.add(SimEmittedEvent.RouteUpdated(event.routeId))
        return state.copy(routes = updated)
    }

    private fun handleSelectTech(
        state: GameState,
        event: SimInputEvent.SelectTech,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (event.techChoiceId in state.selectedTechs) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.TECH_ALREADY_SELECTED))
            return state
        }
        if (state.selectedTechs.any { it.pairId == event.techChoiceId.pairId }) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.TECH_CONFLICT))
            return state
        }
        events.add(SimEmittedEvent.TechSelected(event.techChoiceId))
        return state.copy(selectedTechs = state.selectedTechs + event.techChoiceId)
    }

    private fun handleOverdrive(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (state.overdrive.cooldownRemainingSec > 0.0) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.OVERDRIVE_ON_COOLDOWN))
            return state
        }
        events.add(SimEmittedEvent.OverdriveActivated)
        return state.copy(
            overdrive =
                state.overdrive.copy(
                    activeRemainingSec = OVERDRIVE_DURATION_SEC,
                    cooldownRemainingSec = OVERDRIVE_COOLDOWN_SEC
                )
        )
    }

    private fun handleClaimBoost(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (!state.overdrive.boostShuttleReady) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.BOOST_NOT_READY))
            return state
        }
        val reward = BoostShuttleCalculator.calculate(state)
        val target = state.bodies.getValue(reward.targetBody)
        val updatedTarget = target.copy(stockpiles = ActionProcessor.addMaps(target.stockpiles, reward.delivered))
        events.add(SimEmittedEvent.BoostShuttleClaimed(reward.delivered, reward.wasCapped))
        return state.copy(
            rngState = reward.nextRngState,
            bodies = state.bodies + (reward.targetBody to updatedTarget),
            overdrive =
                state.overdrive.copy(
                    boostShuttleReady = false,
                    nextBoostSpawnSec = OverdriveState.DEFAULT_BOOST_SPAWN_SEC
                )
        )
    }

    private fun handleFtlJump(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (!state.dyson.isComplete) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.DYSON_INCOMPLETE))
            return state
        }
        val payout = FtlPrestige.previewRelicPayout(state)
        val archived =
            ArchivedSystem(
                info = state.currentSystem,
                completedAtSimSec = state.simTimeSec,
                relicsEarned = payout.totalRelics,
                blueprintsEarned = BLUEPRINTS_PER_JUMP
            )
        val nextPrestige =
            state.prestige.copy(
                starChartRelics = state.prestige.starChartRelics + payout.totalRelics,
                ftlBlueprints = state.prestige.ftlBlueprints + BLUEPRINTS_PER_JUMP,
                jumpsCompleted = state.prestige.jumpsCompleted + 1,
                archivedSystems = state.prestige.archivedSystems + archived
            )
        val (_, nextSeed) = DeterministicRng.nextLong(state.rngState)
        val fresh =
            SimulationEngine.createInitialState(
                seed = nextSeed,
                nowEpochSec = state.lastSavedEpochSec
            )
        val nextSystem = DeterministicRng.generateStarSystem(nextSeed, nextPrestige.jumpsCompleted)
        val unlockedAchievements = state.achievements.unlockedIds + "ftl_pioneer"
        val pendingChoice = !FtlPrestige.allPerksMaxed(state)
        val bodiesWithHeadStart = addEarthBonusSlots(fresh.bodies, FtlPrestige.earthBonusSlots(state))
        events.add(SimEmittedEvent.FtlJumpCompleted(nextSystem.name, nextPrestige.jumpsCompleted))
        return fresh.copy(
            currentSystem = nextSystem,
            bodies = bodiesWithHeadStart,
            prestige = nextPrestige,
            settings = state.settings,
            ftueStep = FtueStep.COMPLETE,
            achievements = AchievementFlags(unlockedAchievements),
            ftlBlueprintPerksUnlocked = state.ftlBlueprintPerksUnlocked,
            pendingFtlPerkChoice = pendingChoice
        )
    }

    private fun handleSelectFtlPerk(
        state: GameState,
        event: SimInputEvent.SelectFtlPerk,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (!state.pendingFtlPerkChoice) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.NO_PENDING_FTL_PERK))
            return state
        }
        val currentRank = FtlPrestige.rankOf(state, event.perkId)
        if (currentRank >= event.perkId.maxRank) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.PERK_MAXED))
            return state
        }
        val newRank = currentRank + 1
        val updatedPerks = state.ftlBlueprintPerksUnlocked + (event.perkId to newRank)
        var updatedState =
            state.copy(
                ftlBlueprintPerksUnlocked = updatedPerks,
                pendingFtlPerkChoice = false
            )
        if (event.perkId == FtlBlueprintPerkId.ORBITAL_HEAD_START) {
            updatedState =
                updatedState.copy(
                    bodies = addEarthBonusSlots(updatedState.bodies, FtlPrestige.HEAD_START_SLOTS_PER_RANK)
                )
        }
        events.add(SimEmittedEvent.FtlPerkSelected(event.perkId, newRank))
        return updatedState
    }

    private fun addEarthBonusSlots(
        bodies: Map<BodyId, BodyState>,
        bonusSlots: Int
    ): Map<BodyId, BodyState> {
        if (bonusSlots <= 0) return bodies
        val earth = bodies.getValue(BodyId.EARTH)
        val targetCount = (earth.slotCount + bonusSlots).coerceAtMost(Catalog.EARTH_ABSOLUTE_MAX_SLOTS)
        if (targetCount <= earth.slotCount) return bodies
        val extra = (earth.slotCount until targetCount).map { RingSlot(index = it) }
        return bodies + (BodyId.EARTH to earth.copy(slotCount = targetCount, slots = earth.slots + extra))
    }

    private fun handleFtueZoomOut(state: GameState): GameState =
        if (state.ftueStep == FtueStep.ZOOM_OUT_SOLAR_SYSTEM) {
            state.copy(ftueStep = FtueStep.COMPLETE)
        } else {
            state
        }

    private fun computeNextFtue(
        current: FtueStep,
        earthModules: List<ModuleType>
    ): FtueStep =
        when (current) {
            FtueStep.BUILD_ORE_EXTRACTOR -> {
                if (ModuleType.ORE_EXTRACTOR in earthModules) FtueStep.BUILD_ALLOY_SMELTER else current
            }
            FtueStep.BUILD_ALLOY_SMELTER -> {
                if (ModuleType.ALLOY_SMELTER in earthModules) FtueStep.EXPAND_PRODUCTION else current
            }
            FtueStep.EXPAND_PRODUCTION -> {
                if (earthModules.size >= FTUE_MIN_MODULES_FOR_ZOOM) FtueStep.ZOOM_OUT_SOLAR_SYSTEM else current
            }
            FtueStep.ZOOM_OUT_SOLAR_SYSTEM, FtueStep.COMPLETE -> current
        }

    private fun computeNewAchievements(
        state: GameState,
        earthModules: List<ModuleType>
    ): List<String> {
        val unlocked = state.achievements.unlockedIds
        val earned = mutableListOf<String>()
        if ("first_module" !in unlocked && earthModules.size >= 2) {
            earned.add("first_module")
        }
        if ("earth_foundry" !in unlocked && ModuleType.HULL_SHIPYARD in earthModules) {
            earned.add("earth_foundry")
        }
        if ("moon_outpost" !in unlocked && state.bodies.getValue(BodyId.MOON).unlocked) {
            earned.add("moon_outpost")
        }
        if ("solar_network" !in unlocked && state.routes.isNotEmpty()) {
            earned.add("solar_network")
        }
        if ("dyson_architect" !in unlocked && state.dyson.isComplete) {
            earned.add("dyson_architect")
        }
        return earned
    }

    private fun isValidDestination(
        state: GameState,
        source: BodyId,
        destination: RouteDestination
    ): Boolean =
        when (destination) {
            RouteDestination.DysonEscrow -> true
            is RouteDestination.BodyTarget -> {
                destination.bodyId != source && state.bodies.getValue(destination.bodyId).unlocked
            }
        }
}
