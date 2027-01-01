package com.orbitfoundry.sim

import kotlin.math.min

/** What a world would like to have from elsewhere. */
data class CargoRequest(
    val key: CargoKey,
    /** In stock there now. */
    val have: Double,
    /** What it would like to have in stock. */
    val wanted: Double,
    /** Already on its way. */
    val coming: Double,
    val isPaused: Boolean
) {
    val missing: Double
        get() = (wanted - have - coming).coerceAtLeast(0.0)
}

/** Worlds ask for what they need, the player says what goes first, and the ships fly by themselves. */
object Shipping {
    const val FLIGHT_SEC = 120.0

    /** A ship takes at most this much of what is there, so the world that sends keeps working. */
    private const val MAX_STOCK_SHARE = 0.25

    /** A ship waits until it can be this full, unless less than that is needed. */
    private const val WORTH_FLYING = 0.25
    private const val STOCK_AHEAD = 2.0
    private const val MAX_LAUNCHES_PER_TICK = 10
    private const val SMALLEST_LOAD = 1.0

    /**
     * Everything any world asks for right now, in the order it is sent: what the player puts first, then what projects
     * still wait for, then what is scarcest.
     */
    fun requests(state: GameState): List<CargoRequest> {
        val open = state.bodies.values.filter { it.unlocked }
        if (open.size < 2) return emptyList()
        val first = state.shipping.first.withIndex().associate { (place, key) -> key to place }
        val projects = open.associate { it.id to savedForProject(state, it.id) }

        fun isForProject(request: CargoRequest): Boolean =
            request.have + request.coming < (projects.getValue(request.key.target)[request.key.resource] ?: 0.0)

        return open.flatMap { requestsOf(it, state) }
            .sortedWith(
                compareBy(
                    { first[it.key] ?: Int.MAX_VALUE },
                    { !isForProject(it) },
                    { (it.have + it.coming) / it.wanted }
                )
            )
    }

    private fun requestsOf(
        body: BodyState,
        state: GameState
    ): List<CargoRequest> {
        val needs = StoragePlanner.needs(body, state)
        val firstLevels = firstLevelPrices(body, state)
        return needs.keys.filter { asksFor(body, it, state) }.mapNotNull { resource ->
            val space = CommonSilo.spaceFor(body.silo, resource)
            val need = maxOf(needs.getValue(resource), firstLevels[resource] ?: 0.0)
            val key = CargoKey(body.id, resource)
            val coming = state.shuttles.filter { it.target == body.id && it.resource == resource }.sumOf { it.amount }
            CargoRequest(
                key,
                body.stock(resource),
                min(need * STOCK_AHEAD, space),
                coming,
                key in state.shipping.paused
            )
                .takeIf { it.wanted - it.have >= SMALLEST_LOAD }
        }
    }

    /** Earth only asks for what it can't make. A young world is glad of any help. */
    private fun asksFor(
        body: BodyState,
        resource: ResourceType,
        state: GameState
    ): Boolean {
        val homes = Catalog.worldsOf(resource)
        if (homes.none { state.body(it).unlocked }) return false
        return if (body.id == BodyId.EARTH) body.id !in homes else homes != setOf(body.id)
    }

    /**
     * What only some worlds have comes straight from there. Everything else comes from those who have enough
     * themselves. Otherwise two worlds would keep sending each other the same goods.
     */
    private fun canSpare(
        from: BodyId,
        resource: ResourceType,
        requests: List<CargoRequest>
    ): Boolean =
        from in Catalog.worldsOf(resource) &&
            requests.none { it.key.target == from && it.key.resource == resource && it.missing > 0.0 }

    private fun firstLevelPrices(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        if (body.freePads().isEmpty()) return emptyMap()
        val prices = Catalog.availableModules(body.id, state).map { Catalog.moduleCostForLevel(it, 1) }
        return ResourceType.entries.associateWith { resource -> prices.maxOf { it[resource] ?: 0.0 } }
    }

    fun sendFirst(
        state: GameState,
        cargo: CargoKey
    ): GameState {
        val shipping = state.shipping
        return state.copy(
            shipping = shipping.copy(first = listOf(cargo) + (shipping.first - cargo), paused = shipping.paused - cargo)
        )
    }

    fun pause(
        state: GameState,
        cargo: CargoKey,
        isPaused: Boolean
    ): GameState {
        val paused = if (isPaused) state.shipping.paused + cargo else state.shipping.paused - cargo
        return state.copy(shipping = state.shipping.copy(paused = paused))
    }

    /** What one ship from this pad carries. Weak gravity lets it lift more. */
    fun cargoOf(
        body: BodyState,
        pad: Pad
    ): Double {
        val def = Evolutions.workingDef(pad) ?: return 0.0
        val boost = DistrictLinks.outputMultiplier(body, pad.index) * Catalog.bodyDef(body.id).payloadMultiplier
        return def.cargo * Catalog.outputScale(pad.level, body.id) * boost
    }

    fun fuelFor(
        body: BodyState,
        pad: Pad
    ): Double {
        val def = Evolutions.workingDef(pad) ?: return 0.0
        return def.launchFuel * Catalog.useScale(pad.level, body.id) * Catalog.bodyDef(body.id).launchFuelMultiplier
    }

    fun advance(
        state: GameState,
        deltaSec: Double
    ): Pair<GameState, List<SimEmittedEvent>> {
        val events = mutableListOf<SimEmittedEvent>()
        val landed = land(state, deltaSec, events)
        return launch(landed, deltaSec, events) to events
    }

    /** A ship unloads what there is room for and waits with the rest, so nothing is ever lost. */
    private fun land(
        state: GameState,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        if (state.shuttles.isEmpty()) return state
        var current = state
        val flying =
            state.shuttles.mapNotNull { shuttle ->
                val moved = shuttle.copy(remainingSec = (shuttle.remainingSec - deltaSec).coerceAtLeast(0.0))
                if (moved.remainingSec > 0.0) return@mapNotNull moved
                val target = current.body(moved.target)
                // Nobody lands in a storm.
                if (Weather.isStorm(target, state)) return@mapNotNull moved
                val have = target.stock(moved.resource)
                val room = (CommonSilo.spaceFor(target.silo, moved.resource) - have).coerceAtLeast(0.0)
                val unloaded = min(room, moved.amount)
                val stock = target.stockpiles + (moved.resource to have + unloaded)
                current = current.withBody(target.copy(stockpiles = stock))
                if (unloaded >= moved.amount) {
                    events.add(SimEmittedEvent.ShuttleDelivered(moved))
                    null
                } else {
                    moved.copy(amount = moved.amount - unloaded)
                }
            }
        return current.copy(shuttles = flying)
    }

    private fun launch(
        state: GameState,
        deltaSec: Double,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        var current = state
        val waits = mutableListOf<LaunchWait>()
        for (body in state.bodies.values.filter { it.unlocked }) {
            val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }
            if (pads.isEmpty()) continue
            val budget = ThrottleCalculator.computeBodyBudget(body, state)
            for (pad in pads) {
                val before = state.shipping.waits.firstOrNull { it.bodyId == body.id && it.padIndex == pad.index }
                val speed = Districts.districtOf(body.id, pad.index)?.let { budget.throttleFor(it) } ?: 1.0
                val wait = LaunchWait(body.id, pad.index, (before?.sec ?: 0.0) - deltaSec * speed)
                if (Weather.isStorm(body, state)) {
                    waits += wait.copy(sec = wait.sec.coerceAtLeast(0.0))
                    continue
                }
                val (after, left) = launchFrom(current, pad, wait, events)
                current = after
                waits += left
            }
        }
        return current.copy(shipping = current.shipping.copy(waits = waits))
    }

    /** All the ships that this pad has got ready in the meantime. */
    private fun launchFrom(
        state: GameState,
        pad: Pad,
        ready: LaunchWait,
        events: MutableList<SimEmittedEvent>
    ): Pair<GameState, LaunchWait> {
        val pause = Evolutions.workingDef(pad)?.launchSec ?: return state to ready
        var current = state
        var wait = ready.sec
        var launches = 0
        while (wait <= 0.0 && launches < MAX_LAUNCHES_PER_TICK) {
            current = launchOne(current, ready.bodyId, pad, events) ?: break
            wait += pause
            launches += 1
        }
        return current to ready.copy(sec = wait.coerceAtLeast(0.0))
    }

    /** Sends the first thing on the list that can go. Null when there is nothing to send or no fuel. */
    private fun launchOne(
        state: GameState,
        from: BodyId,
        pad: Pad,
        events: MutableList<SimEmittedEvent>
    ): GameState? {
        val source = state.body(from)
        val fuel = fuelFor(source, pad)
        if (source.stock(ResourceType.FUEL) < fuel) return null
        val capacity = cargoOf(source, pad)
        val requests = requests(state)
        val possible =
            requests.filter { it.key.target != from && !it.isPaused && canSpare(from, it.key.resource, requests) }
        val saved = savedForProject(state, from)
        val load =
            possible.firstNotNullOfOrNull { request ->
                val resource = request.key.resource
                // What the player puts first goes out even while a project waits for it.
                val kept = if (request.key == state.shipping.first.firstOrNull()) 0.0 else saved[resource] ?: 0.0
                val spare = minOf((source.stock(resource) - fuel) * MAX_STOCK_SHARE, source.stock(resource) - kept)
                val amount = minOf(capacity, request.missing, spare)
                val enough = min(request.missing, capacity * WORTH_FLYING).coerceAtLeast(SMALLEST_LOAD)
                if (amount >= enough) request.key to amount else null
            } ?: return null
        val (key, amount) = load
        val price = ActionProcessor.addMaps(mapOf(ResourceType.FUEL to fuel), mapOf(key.resource to amount))
        val shuttle =
            ShuttleInFlight(
                id = "shuttle_${state.nextShuttleSeq}",
                source = from,
                target = key.target,
                resource = key.resource,
                amount = amount,
                totalSec = FLIGHT_SEC,
                remainingSec = FLIGHT_SEC
            )
        events.add(SimEmittedEvent.ShuttleLaunched(shuttle))
        return state
            .withBody(source.copy(stockpiles = ActionProcessor.subtractCost(source.stockpiles, price)))
            .copy(shuttles = state.shuttles + shuttle, nextShuttleSeq = state.nextShuttleSeq + 1L)
    }
}

/** Other worlds would otherwise carry off the goods that a project here is waiting for. */
private fun savedForProject(
    state: GameState,
    world: BodyId
): Map<ResourceType, Double> = Projects.current(state, world)?.let { Projects.nextDelivery(state, it) }.orEmpty()
