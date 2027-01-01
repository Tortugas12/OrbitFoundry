package com.orbitfoundry.sim

/** Works out how much space each resource needs, and where it could come from without losing any goods. */
object StoragePlanner {
    private const val WORTH_MOVING = 0.001
    private const val SMALLEST_SLICE = 0.01

    /** Compared to an even split. */
    private const val NEWCOMER_PART = 0.5

    /** What a new resource has at the very least. */
    private const val SMALLEST_START = 0.05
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
            if (pad.level < Catalog.MAX_LEVEL) prices += Modernization.costForLevel(type, pad.level + 1, body.id)
        }
        if (body.silo.level < Catalog.MAX_LEVEL) prices += Modernization.siloCostForLevel(body.silo.level + 1, body.id)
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

    /**
     * Everything new gets some space right away, so nobody has to find out why it doesn't arrive. It comes from space
     * nobody needs, and only where there is too little of that from everyone. No goods are lost: what lies above a
     * smaller space stays until it is used up.
     */
    fun withRoomFor(
        body: BodyState,
        state: GameState,
        resources: Collection<ResourceType>
    ): BodyState {
        val ready = body.copy(silo = CommonSilo.withPlacesFor(body.silo, resources))
        return resources
            .filter { CommonSilo.spaceFor(ready.silo, it) <= 0.0 }
            .fold(ready) { current, resource -> welcome(current, state, resource) }
    }

    /**
     * Young worlds don't make everything their next upgrades take. Those goods get a place in time, because ships only
     * bring what has one.
     */
    fun prepareUpgrades(state: GameState): GameState =
        state.bodies.values.filter { it.unlocked && it.id != BodyId.EARTH }.fold(state) { current, body ->
            val next = body.pads.maxOf { it.level } + 1
            val new = Catalog.laterGoodsFor(next).filter { it !in body.silo.shares }
            if (new.isEmpty()) current else current.withBody(withRoomFor(body, current, new))
        }

    private fun welcome(
        body: BodyState,
        state: GameState,
        resource: ResourceType
    ): BodyState {
        val fair = NEWCOMER_PART / body.silo.shares.size
        val wanted = maxOf(CommonSilo.capacity(body.silo) * fair, needs(body, state)[resource] ?: 0.0)
        val spared = makeRoom(body, state, resource, wanted)?.shares ?: body.silo.shares
        val missing = SMALLEST_START - spared.getValue(resource)
        if (missing <= 0.0) return body.copy(silo = body.silo.copy(shares = spared))
        val kept = (1.0 - SMALLEST_START) / (1.0 - spared.getValue(resource))
        val shares = spared.mapValues { (other, share) -> if (other == resource) SMALLEST_START else share * kept }
        return body.copy(silo = body.silo.copy(shares = shares))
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

    /** What takes more space than there is for it. */
    internal fun problemOf(
        body: BodyState,
        state: GameState
    ): Problem.StorageTooSmall? =
        needs(body, state).entries
            .firstOrNull { (resource, needed) -> needed > CommonSilo.spaceFor(body.silo, resource) }
            ?.let { Problem.StorageTooSmall(it.key, it.value) }
}
