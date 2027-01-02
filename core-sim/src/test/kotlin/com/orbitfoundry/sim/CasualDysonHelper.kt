package com.orbitfoundry.sim

/** Teaches the simulated CasualPlayer how to ship materials to and build parts at the Solar Construction Station. */
internal object CasualDysonHelper {
    fun actOnStation(
        state: GameState,
        send: (SimInputEvent) -> Boolean
    ) {
        val station = state.dysonStation
        if (!station.deployed) return
        station.readyToDeploy?.let { part ->
            send(SimInputEvent.DeployDysonPart(part))
            return
        }
        if (station.activeBuild == null) {
            DysonSphere.parts.firstOrNull { DysonStation.canStartBuild(state, it) }?.let { part ->
                send(SimInputEvent.StartDysonPartBuild(part))
                return
            }
        }
        shipMissingToStation(state, send)
    }

    private fun shipMissingToStation(
        state: GameState,
        send: (SimInputEvent) -> Boolean
    ) {
        val station = state.dysonStation
        val nextPart =
            DysonSphere.parts.firstOrNull {
                DysonStation.isPartUnlocked(state, it) && it != station.activeBuild && it != station.readyToDeploy
            } ?: return
        val missing = DysonStation.missingMaterials(state, nextPart)
        if (missing.isEmpty()) return
        val inbound = remainingInbound(state).toMutableMap()
        for (world in BodyId.entries.filter { state.body(it).unlocked }) {
            tryShipFromWorld(state, world, missing, inbound, send)
        }
    }

    private fun tryShipFromWorld(
        state: GameState,
        world: BodyId,
        missing: Map<ResourceType, Double>,
        inbound: MutableMap<ResourceType, Double>,
        send: (SimInputEvent) -> Boolean
    ) {
        val body = state.body(world)
        val pad =
            body.pads.firstOrNull {
                it.activeType == ModuleType.LAUNCH_PAD &&
                    Shipping.shipmentAt(state, world, it.index)?.toDysonStation != true &&
                    MissionPlanner.activeShuttleFor(state, world, it.index) == null
            } ?: return
        val produced =
            body.pads.mapNotNull { it.activeType }.flatMap { Catalog.moduleDef(it).outputsPerSec.keys }.toSet()
        val manifest = mutableMapOf<ResourceType, Double>()
        for ((res, totalMissing) in missing) {
            val stillNeeded = totalMissing - (inbound[res] ?: 0.0)
            if (stillNeeded > 1.0 && res in produced) {
                manifest[res] = stillNeeded
                inbound[res] = (inbound[res] ?: 0.0) + stillNeeded
            }
        }
        if (manifest.isNotEmpty()) {
            send(
                SimInputEvent.ConfigureShipment(
                    bodyId = world,
                    padIndex = pad.index,
                    target = BodyId.EARTH,
                    manifest = manifest,
                    toDysonStation = true
                )
            )
        }
    }

    private fun remainingInbound(state: GameState): Map<ResourceType, Double> {
        val result = mutableMapOf<ResourceType, Double>()
        for (m in DysonStation.activeMissions(state)) {
            for ((res, target) in m.manifest) {
                val left = (target - (m.delivered[res] ?: 0.0)).coerceAtLeast(0.0)
                if (left > 0.0) result[res] = (result[res] ?: 0.0) + left
            }
        }
        return result
    }

    val marsWishlist =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.SILICA_SIFTER,
            ModuleType.ALLOY_SMELTER,
            ModuleType.LAUNCH_PAD,
            ModuleType.COMPONENT_FAB,
            ModuleType.FUEL_REFINERY
        )

    val beltWishlist =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.TITANIUM_MINER,
            ModuleType.ALLOY_SMELTER,
            ModuleType.LAUNCH_PAD,
            ModuleType.COMPONENT_FAB
        )

    val europaWishlist =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.ICE_DRILL,
            ModuleType.ALLOY_SMELTER,
            ModuleType.LAUNCH_PAD,
            ModuleType.COMPONENT_FAB
        )

    val moonWishlist =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.ALLOY_SMELTER,
            ModuleType.LAUNCH_PAD
        )

    val earthWishlist =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.FUEL_REFINERY,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB
        )
}
