package com.orbitfoundry.sim

/** Built-in destination Landing Pad queries (one berth per world + orbital queue). */
object LandingPads {
    /** The visiting ship currently docked and unloading on [bodyId]'s built-in Landing Pad, if any. */
    fun dockedShuttle(
        state: GameState,
        bodyId: BodyId
    ): ShuttleInFlight? = state.shuttles.firstOrNull { it.isUnloading && it.target == bodyId }

    /** Ships waiting in orbit above [bodyId] for its Landing Pad berth or storm to clear. */
    fun waitingShuttles(
        state: GameState,
        bodyId: BodyId
    ): List<ShuttleInFlight> =
        state.shuttles.filter { !it.isReturning && !it.isUnloading && it.target == bodyId && it.remainingSec <= 0.0 }

    /** Resources on [shuttle] that cannot unload because [target]'s silo share for them is full. */
    fun blockedResources(
        target: BodyState,
        shuttle: ShuttleInFlight
    ): List<ResourceType> = blockedResourcesFor(target, shuttle)

    /** Per-second conveyor outflow rates from [body]'s built-in Landing Pad into its Common Silo. */
    fun unloadRates(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        val shuttle = dockedShuttle(state, body.id) ?: return emptyMap()
        val rate = unloadRatePerSec(body, shuttle, state)
        val open =
            shuttle.effectiveCargo.entries.mapNotNull { (res, amount) ->
                val room = (CommonSilo.spaceFor(body.silo, res) - body.stock(res)).coerceAtLeast(0.0)
                if (amount > SHIPPING_EPS && room > SHIPPING_EPS) res to amount else null
            }
        val total = open.sumOf { it.second }
        if (total <= SHIPPING_EPS || rate <= SHIPPING_EPS) return emptyMap()
        return open.associate { (res, amount) -> res to rate * (amount / total) }
    }
}
