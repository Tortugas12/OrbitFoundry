package com.orbitfoundry.sim

object RouteAndBoostHandlers {
    private const val OVERDRIVE_DURATION_SEC = 30.0
    private const val OVERDRIVE_COOLDOWN_SEC = 90.0

    fun processEvent(
        state: GameState,
        event: SimInputEvent,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        when (event) {
            is SimInputEvent.CreateOrUpdateRoute -> updateRoute(state, event, events)
            is SimInputEvent.ToggleRoute -> {
                events.add(SimEmittedEvent.RouteUpdated(event.routeId))
                state.copy(
                    routes = state.routes.map { if (it.id == event.routeId) it.copy(enabled = event.enabled) else it }
                )
            }
            is SimInputEvent.RemoveRoute -> state.copy(routes = state.routes.filterNot { it.id == event.routeId })
            SimInputEvent.TriggerOverdrive -> triggerOverdrive(state, events)
            SimInputEvent.ClaimBoostShuttle -> claimBoost(state, events)
            else -> state
        }

    private fun updateRoute(
        state: GameState,
        event: SimInputEvent.CreateOrUpdateRoute,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val rejection = routeProblem(state, event)
        if (rejection != null) {
            events.add(SimEmittedEvent.ActionRejected(rejection))
            return state
        }
        val batch = event.batchSize.coerceIn(Catalog.MIN_BATCH_SIZE, Catalog.MAX_BATCH_SIZE)
        val routeId = event.routeId ?: "route_${state.nextRouteSeq}"
        // Editing a route keeps its cooldown and paused state, so edits cannot force extra launches.
        val existing = state.routes.firstOrNull { it.id == routeId }
        val route =
            (existing ?: CargoRoute(routeId, event.sourceBody, event.destination, event.resource, batch)).copy(
                sourceBody = event.sourceBody,
                destination = event.destination,
                resource = event.resource,
                batchSize = batch
            )
        events.add(SimEmittedEvent.RouteUpdated(routeId))
        return state.copy(
            routes =
                if (existing == null) {
                    state.routes + route
                } else {
                    state.routes.map { if (it.id == routeId) route else it }
                },
            nextRouteSeq = if (event.routeId == null) state.nextRouteSeq + 1 else state.nextRouteSeq
        )
    }

    private fun routeProblem(
        state: GameState,
        event: SimInputEvent.CreateOrUpdateRoute
    ): RejectionReason? {
        val source = state.body(event.sourceBody)
        val target = (event.destination as RouteDestination.BodyTarget).bodyId
        return when {
            !source.unlocked -> RejectionReason.BODY_LOCKED
            source.pads.none { it.activeType == ModuleType.LAUNCH_PAD } -> RejectionReason.NO_LAUNCH_PAD
            target == source.id || !state.body(target).unlocked -> RejectionReason.INVALID_ROUTE
            else -> null
        }
    }

    private fun triggerOverdrive(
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

    private fun claimBoost(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (!state.overdrive.boostShuttleReady) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.BOOST_NOT_READY))
            return state
        }
        val reward = BoostShuttleCalculator.calculate(state)
        val target = state.body(reward.targetBody)
        events.add(SimEmittedEvent.BoostShuttleClaimed(reward.delivered, reward.wasCapped))
        return state
            .withBody(target.copy(stockpiles = ActionProcessor.addMaps(target.stockpiles, reward.delivered)))
            .copy(
                rngState = reward.nextRngState,
                overdrive =
                    state.overdrive.copy(
                        boostShuttleReady = false,
                        nextBoostSpawnSec = OverdriveState.BOOST_RESPAWN_SEC
                    )
            )
    }
}
