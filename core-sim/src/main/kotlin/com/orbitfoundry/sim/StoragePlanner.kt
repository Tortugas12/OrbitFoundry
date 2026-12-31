package com.orbitfoundry.sim

/** Works out how much space each resource needs, and where it could come from without losing any goods. */
object StoragePlanner {
    private const val WORTH_MOVING = 0.001
    private const val SMALLEST_SLICE = 0.01
    private const val LAUNCHES_AHEAD = 10.0
    private const val REACTOR_SEC_AHEAD = 7_200.0

    /** The most that has to be in stock at one moment for anything that can be bought next. */
    fun needs(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        val prices = mutableListOf<Map<ResourceType, Double>>()
        for (pad in body.builtPads()) {
            val type = pad.activeType ?: continue
            if (pad.level < Catalog.MAX_LEVEL) prices += Catalog.moduleCostForLevel(type, pad.level + 1)
        }
        if (body.silo.level < Catalog.MAX_LEVEL) prices += CommonSilo.costForLevel(body.silo.level + 1)
        Districts.nextToOpen(body)?.let { prices += it.openCost }
        for (project in ProjectId.entries) {
            val isHere = Projects.def(project).district.bodyId == body.id
            if (isHere) Projects.nextDelivery(state, project)?.let { prices += it }
        }
        prices += supplies(body, state)
        val canConvert = TechId.FUSION in state.knowledge && body.pads.any { it.activeType == ModuleType.SOLAR_ARRAY }
        if (canConvert) prices += Fusion.conversionCost
        return body.silo.known.associateWith { resource -> prices.maxOfOrNull { it[resource] ?: 0.0 } ?: 0.0 }
    }

    /** What launches and reactors use up in the next while. */
    private fun supplies(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        val launches =
            body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }.sumOf { Shipping.fuelFor(body, it) }
        return mapOf(
            ResourceType.FUEL to launches * LAUNCHES_AHEAD,
            ResourceType.HELIUM3 to Fusion.burnPerSec(body, state) * REACTOR_SEC_AHEAD
        )
    }

    /** A split that brings [resource] closer to [wanted], or null when no other resource has space to spare. */
    fun makeRoom(
        body: BodyState,
        state: GameState,
        resource: ResourceType,
        wanted: Double
    ): SiloInputEvent.AssignSpace? {
        val total = CommonSilo.capacity(body.silo)
        val needs = needs(body, state)
        val space = body.silo.known.associateWith { CommonSilo.spaceFor(body.silo, it) }
        val loose =
            (space - resource).mapValues { (other, room) ->
                (room - maxOf(body.stock(other), needs[other] ?: 0.0)).coerceAtLeast(0.0)
            }
        val spare = loose.values.sum()
        // Never less than a slice one can see, so that a first small delivery already gets a proper place.
        val missing = maxOf(wanted, total * SMALLEST_SLICE) - (space[resource] ?: 0.0)
        val moved = minOf(missing, spare)
        if (moved <= total * WORTH_MOVING) return null
        val taken = moved / spare
        val shares =
            space.mapValues { (other, room) ->
                val after = if (other == resource) room + moved else room - (loose[other] ?: 0.0) * taken
                (after / total).coerceIn(0.0, 1.0)
            }
        return SiloInputEvent.AssignSpace(body.id, shares)
    }
}
