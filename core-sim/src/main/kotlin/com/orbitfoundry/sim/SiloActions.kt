package com.orbitfoundry.sim

import kotlin.math.min

/** Carries out what the player does with the common silo. */
object SiloActions {
    fun costOf(
        event: SiloInputEvent,
        silo: SiloState
    ): Map<ResourceType, Double> =
        when (event) {
            is SiloInputEvent.Upgrade -> Modernization.siloCostForLevel(silo.level + 1, event.bodyId)
            is SiloInputEvent.ChooseVersion -> CommonSilo.versionFee
            is SiloInputEvent.AssignSpace -> emptyMap()
        }

    fun processEvent(
        state: GameState,
        event: SiloInputEvent,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = state.body(event.bodyId)
        val cost = costOf(event, body.silo)
        val rejection =
            when {
                !body.unlocked -> RejectionReason.BODY_LOCKED
                !isAllowed(body.silo, event) -> refusal(event)
                !ActionProcessor.canAfford(body.stockpiles, cost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null) {
            events.add(SimEmittedEvent.ActionRejected(rejection))
            return state
        }
        val paid = body.copy(stockpiles = ActionProcessor.subtractCost(body.stockpiles, cost))
        return state.withBody(carryOut(paid, event, events))
    }

    private fun isAllowed(
        silo: SiloState,
        event: SiloInputEvent
    ): Boolean =
        when (event) {
            is SiloInputEvent.Upgrade -> silo.level < Catalog.MAX_LEVEL
            is SiloInputEvent.ChooseVersion -> CommonSilo.canPickVersion(silo) && silo.version != event.option
            is SiloInputEvent.AssignSpace ->
                event.shares.keys == silo.shares.keys && CommonSilo.isValidSplit(event.shares)
        }

    private fun refusal(event: SiloInputEvent): RejectionReason =
        when (event) {
            is SiloInputEvent.Upgrade -> RejectionReason.MAX_LEVEL_REACHED
            is SiloInputEvent.ChooseVersion -> RejectionReason.CHOICE_NOT_OPEN
            is SiloInputEvent.AssignSpace -> RejectionReason.INVALID_SPLIT
        }

    private fun carryOut(
        body: BodyState,
        event: SiloInputEvent,
        events: MutableList<SimEmittedEvent>
    ): BodyState {
        val silo = body.silo
        return when (event) {
            is SiloInputEvent.Upgrade -> {
                events.add(SimEmittedEvent.SiloUpgraded(body.id, silo.level + 1))
                val isModern = silo.isModern || Modernization.needsHelium(silo.level + 1, body.id)
                body.copy(silo = silo.copy(level = silo.level + 1, isModern = isModern))
            }
            is SiloInputEvent.ChooseVersion -> {
                events.add(SimEmittedEvent.SiloVersionChosen(body.id, event.option))
                val refit = if (silo.version == null) 0.0 else Evolutions.REFIT_SEC
                body.copy(silo = silo.copy(version = event.option, refitSec = refit))
            }
            is SiloInputEvent.AssignSpace -> {
                val lost = CommonSilo.lostWith(body, event.shares)
                events.add(SimEmittedEvent.SpaceAssigned(body.id, lost))
                val left = body.stockpiles.mapValues { (resource, have) -> have - min(lost[resource] ?: 0.0, have) }
                body.copy(silo = silo.copy(shares = event.shares), stockpiles = left)
            }
        }
    }
}
