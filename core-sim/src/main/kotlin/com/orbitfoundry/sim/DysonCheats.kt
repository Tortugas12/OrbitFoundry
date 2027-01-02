package com.orbitfoundry.sim

/**
 * Step-by-step Dyson Sphere cheat codes so every stage can be inspected directly:
 * - `STATION`: deploys the Solar Construction Station with all 5 worlds ready to ship.
 * - `RING`, `COLLECTOR`, `SAIL`, `COOLING`, `CONTROL`, `CORE`: completes prior parts and places that part in
 *   `readyToDeploy` at the Station so you can trigger its deployment cinematic and test its perk.
 */
internal object DysonCheats {
    private fun doneProject(id: ProjectId): ProjectState =
        ProjectState(delivered = Projects.def(id).deliveries.size, isDone = true)

    fun withStation(state: GameState): GameState {
        val base = CheatWorlds.readyForSphere(state)
        val deploy = ProjectId.DYSON_STATION_DEPLOY
        val projects = base.journey.projects + (deploy to doneProject(deploy))
        val station =
            base.dysonStation.copy(
                deployed = true,
                vault = DysonSphere.partCost(ProjectId.DYSON_RING),
                activeBuild = null,
                buildRemainingSec = 0.0,
                buildTotalSec = 0.0,
                readyToDeploy = null
            )
        return Projects.findIdeas(base.copy(journey = JourneyState(projects), dysonStation = station), mutableListOf())
    }

    fun readyForPart(
        state: GameState,
        part: ProjectId
    ): GameState {
        val base = withStation(state)
        val prior = DysonSphere.parts.filter { it < part }
        val done = prior.associateWith { doneProject(it) }
        val nextVault = DysonSphere.partCost(part)
        val ready = ProjectState(delivered = Projects.def(part).deliveries.size, isDone = false)
        val projects = base.journey.projects - DysonSphere.parts.toSet() + done + (part to ready)
        val station =
            base.dysonStation.copy(
                deployed = true,
                vault = nextVault,
                activeBuild = null,
                buildRemainingSec = 0.0,
                buildTotalSec = 0.0,
                readyToDeploy = part
            )
        return Projects.findIdeas(base.copy(journey = JourneyState(projects), dysonStation = station), mutableListOf())
    }
}
