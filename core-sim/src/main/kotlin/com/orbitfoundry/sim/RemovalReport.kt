package com.orbitfoundry.sim

/** What a planet looks like without one of its buildings, and what comes back for it. */
data class RemovalReport(
    val refund: Map<ResourceType, Double>,
    /** For everything the planet makes or uses, how fast its stock changes with the building and without it. */
    val rates: Map<ResourceType, Change>,
    val powerMade: Change,
    val powerNeeded: Change,
    val effect: ActionEffect,
    /** More comes back than there is space for. It stays, but no more is made until some of it is used. */
    val overfillsSilo: Boolean,
    /** What was paid for a version or a specialty doesn't come back. */
    val losesChoice: Boolean
) {
    companion object {
        /** Null for an empty pad. */
        fun of(
            state: GameState,
            bodyId: BodyId,
            padIndex: Int
        ): RemovalReport? {
            val body = state.body(bodyId)
            val pad = body.pads.getOrNull(padIndex)
            val effect = ActionPreview.of(state, bodyId, SimInputEvent.DismantleModule(bodyId, padIndex))
            if (pad == null || effect == null) return null
            // The goods that come back are left out, or a silo full of them would look like a factory at rest.
            val without = body.copy(pads = body.pads.map { if (it.index == padIndex) Pad(padIndex) else it })
            val old = BodyProductionStep.observedRatesPerSec(body, state)
            val new = BodyProductionStep.observedRatesPerSec(without, state.withBody(without))
            val budget = ThrottleCalculator.computeBodyBudget(body, state)
            val left = ThrottleCalculator.computeBodyBudget(without, state.withBody(without))
            return RemovalReport(
                refund = pad.investedCost.filterValues { it > 0.0 },
                rates = (old.keys + new.keys).sorted().associateWith { Change(old[it] ?: 0.0, new[it] ?: 0.0) },
                powerMade = Change(budget.powerProduced, left.powerProduced),
                powerNeeded = Change(budget.powerDemand, left.powerDemand),
                effect = effect,
                overfillsSilo =
                    pad.investedCost.any { (resource, amount) ->
                        body.stock(resource) + amount > CommonSilo.spaceFor(body.silo, resource)
                    },
                losesChoice = pad.version != null || pad.specialty != null
            )
        }
    }
}
