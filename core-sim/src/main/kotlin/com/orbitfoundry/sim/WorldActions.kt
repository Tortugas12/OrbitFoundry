package com.orbitfoundry.sim

/** Everything that isn't about a single building. */
object WorldActions {
    fun processEvent(
        state: GameState,
        event: SimInputEvent,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        when (event) {
            is SimInputEvent.ConfigureShipment -> ShipmentActions.configure(state, event, events)
            is SimInputEvent.ClearShipment -> ShipmentActions.clear(state, event.bodyId, event.padIndex)
            is SimInputEvent.PauseShipment ->
                ShipmentActions.pause(state, event.bodyId, event.padIndex, event.isPaused)
            is SimInputEvent.LaunchShipmentNow ->
                ShipmentActions.launchNow(state, event.bodyId, event.padIndex, events)
            is SimInputEvent.TriggerOverdrive -> Overdrive.trigger(state, event.districtId, events)
            is SimInputEvent.ChooseEvolution -> Evolutions.choose(state, event, events)
            is SimInputEvent.DeliverToProject -> Projects.deliver(state, event.projectId, events)
            is SimInputEvent.LaunchProject -> Projects.launch(state, event.projectId, events)
            is SimInputEvent.StartDysonPartBuild -> DysonStation.startBuild(state, event.part, events)
            is SimInputEvent.DeployDysonPart -> DysonStation.deployPart(state, event.part, events)
            is SiloInputEvent -> SiloActions.processEvent(state, event, events)
            SimInputEvent.CatchSupplyShuttle -> SupplyShuttles.catch(state, events)
            else -> state
        }
}
