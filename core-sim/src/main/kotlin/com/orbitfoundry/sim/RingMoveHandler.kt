package com.orbitfoundry.sim

/** Free rearranging, so trying a better layout never costs levels or resources. */
object RingMoveHandler {
    fun handleMove(
        state: GameState,
        event: SimInputEvent.MoveModule,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = ActionProcessor.requireUnlockedBody(state, event.bodyId, events) ?: return state
        val from = body.slots.getOrNull(event.fromSlot)
        val to = body.slots.getOrNull(event.toSlot)
        if (from?.moduleType == null || to == null || from == to) {
            val emptySource = from != null && from.moduleType == null
            val reason = if (emptySource) RejectionReason.SLOT_EMPTY else RejectionReason.INVALID_SLOT
            events.add(SimEmittedEvent.ActionRejected(reason))
            return state
        }
        val swapped =
            body.slots.map { slot ->
                when (slot.index) {
                    to.index -> from.copy(index = to.index)
                    from.index -> to.copy(index = from.index)
                    else -> slot
                }
            }
        events.add(SimEmittedEvent.ModuleMoved(event.bodyId, event.fromSlot, event.toSlot))
        return state.copy(bodies = state.bodies + (event.bodyId to body.copy(slots = swapped)))
    }
}
