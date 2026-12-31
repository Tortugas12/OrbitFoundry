package com.orbitfoundry.sim

/** Works out how much space each resource needs, and where it could come from without losing any goods. */
object StoragePlanner {
    private const val WORTH_MOVING = 0.001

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
        return body.silo.known.associateWith { resource -> prices.maxOfOrNull { it[resource] ?: 0.0 } ?: 0.0 }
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
        val unused = (total - space.values.sum()).coerceAtLeast(0.0)
        val spare = loose.values.sum()
        val missing = wanted - (space[resource] ?: 0.0)
        val moved = minOf(missing, unused + spare)
        if (moved <= total * WORTH_MOVING) return null
        val taken = if (spare <= 0.0) 0.0 else (moved - unused).coerceAtLeast(0.0) / spare
        val shares =
            space.mapValues { (other, room) ->
                val after = if (other == resource) room + moved else room - (loose[other] ?: 0.0) * taken
                (after / total).coerceIn(0.0, 1.0)
            }
        return SiloInputEvent.AssignSpace(body.id, shares)
    }
}
