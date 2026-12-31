package com.orbitfoundry.sim

/** Everything that isn't about a single building. */
object WorldActions {
    fun processEvent(
        state: GameState,
        event: SimInputEvent,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        when (event) {
            is SimInputEvent.SendFirst -> Shipping.sendFirst(state, event.cargo)
            is SimInputEvent.PauseCargo -> Shipping.pause(state, event.cargo, event.isPaused)
            is SimInputEvent.TriggerOverdrive -> Overdrive.trigger(state, event.districtId, events)
            is SimInputEvent.ChooseEvolution -> Evolutions.choose(state, event, events)
            is SimInputEvent.DeliverToProject -> Projects.deliver(state, event.projectId, events)
            is SimInputEvent.LaunchProject -> Projects.launch(state, event.projectId, events)
            is SiloInputEvent -> SiloActions.processEvent(state, event, events)
            SimInputEvent.CatchSupplyShuttle -> SupplyShuttles.catch(state, events)
            else -> state
        }
}
