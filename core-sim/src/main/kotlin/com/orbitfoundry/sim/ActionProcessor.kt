package com.orbitfoundry.sim

object ActionProcessor {
    private const val FLOAT_EPSILON = 1e-9

    private sealed interface Outcome {
        data class Done(val body: BodyState, val event: SimEmittedEvent) : Outcome

        data class Rejected(val reason: RejectionReason) : Outcome
    }

    fun processEvent(
        state: GameState,
        event: SimInputEvent,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        when (event) {
            is SimInputEvent.BuildModule -> onBody(state, event.bodyId, events) { build(it, event, state) }
            is SimInputEvent.UpgradeModule -> onBody(state, event.bodyId, events) { upgrade(it, event) }
            is SimInputEvent.DismantleModule -> onBody(state, event.bodyId, events) { dismantle(it, event) }
            is SimInputEvent.SwapModule -> onBody(state, event.bodyId, events) { swap(it, event, state) }
            is SimInputEvent.MoveModule -> onBody(state, event.bodyId, events) { move(it, event) }
            is SimInputEvent.OpenDistrict -> onBody(state, event.districtId.bodyId, events) { open(it, event) }
            is SimInputEvent.UpdateSettings -> state.copy(settings = event.settings)
            is SimInputEvent.ConvertToFusion -> onBody(state, event.bodyId, events) { convert(it, event, state) }
            else -> WorldActions.processEvent(state, event, events)
        }

    /** What an action costs right now. Swapping also hands back the old building's cost. */
    fun costOf(
        state: GameState,
        event: SimInputEvent
    ): Map<ResourceType, Double> =
        when (event) {
            is SimInputEvent.BuildModule -> Catalog.moduleCostForLevel(event.moduleType, 1)
            is SimInputEvent.SwapModule -> Catalog.moduleCostForLevel(event.newModuleType, 1)
            is SimInputEvent.UpgradeModule ->
                state.body(event.bodyId).pads.getOrNull(event.padIndex)?.let { pad ->
                    pad.activeType?.let { Catalog.moduleCostForLevel(it, pad.level + 1) }
                } ?: emptyMap()
            is SimInputEvent.OpenDistrict -> Districts.def(event.districtId).openCost
            is SimInputEvent.ConvertToFusion -> Fusion.conversionCost
            is SimInputEvent.DeliverToProject -> Projects.nextDelivery(state, event.projectId).orEmpty()
            is SimInputEvent.ChooseEvolution ->
                state.body(event.bodyId).pads.getOrNull(event.padIndex)?.activeType
                    ?.let { Evolutions.fee(it, event.tier) }.orEmpty()
            is SiloInputEvent -> SiloActions.costOf(event, state.body(event.bodyId).silo)
            else -> emptyMap()
        }

    fun canAfford(
        pool: Map<ResourceType, Double>,
        cost: Map<ResourceType, Double>
    ): Boolean = cost.all { (res, needed) -> (pool[res] ?: 0.0) + FLOAT_EPSILON >= needed }

    fun combinedStockpiles(state: GameState): Map<ResourceType, Double> =
        state.bodies.values.filter { it.unlocked }.fold(emptyMap()) { total, body -> addMaps(total, body.stockpiles) }

    fun addMaps(
        base: Map<ResourceType, Double>,
        addition: Map<ResourceType, Double>
    ): Map<ResourceType, Double> = base + addition.mapValues { (resource, amount) -> (base[resource] ?: 0.0) + amount }

    private fun onBody(
        state: GameState,
        bodyId: BodyId,
        events: MutableList<SimEmittedEvent>,
        action: (BodyState) -> Outcome
    ): GameState {
        val body = state.body(bodyId)
        val outcome = if (body.unlocked) action(body) else Outcome.Rejected(RejectionReason.BODY_LOCKED)
        return when (outcome) {
            is Outcome.Done -> {
                events.add(outcome.event)
                state.withBody(outcome.body)
            }
            is Outcome.Rejected -> {
                events.add(SimEmittedEvent.ActionRejected(outcome.reason))
                state
            }
        }
    }

    private fun build(
        body: BodyState,
        event: SimInputEvent.BuildModule,
        state: GameState
    ): Outcome {
        val cost = Catalog.moduleCostForLevel(event.moduleType, 1)
        val rejection =
            when {
                body.pads.getOrNull(event.padIndex) == null -> RejectionReason.INVALID_PAD
                !body.isPadOpen(event.padIndex) -> RejectionReason.DISTRICT_LOCKED
                body.pads[event.padIndex].moduleType != null -> RejectionReason.PAD_OCCUPIED
                !Catalog.isAvailable(event.moduleType, body.id, state) -> RejectionReason.MODULE_NOT_AVAILABLE
                !canAfford(body.stockpiles, cost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null) return Outcome.Rejected(rejection)
        val built = Pad(event.padIndex, event.moduleType, level = 1, investedCost = cost)
        return Outcome.Done(
            body.copy(
                pads = replacePad(body.pads, built),
                stockpiles = subtractCost(body.stockpiles, cost),
                silo = CommonSilo.withGoodsOf(body.silo, event.moduleType)
            ),
            SimEmittedEvent.ModuleBuilt(body.id, event.padIndex, event.moduleType)
        )
    }

    private fun upgrade(
        body: BodyState,
        event: SimInputEvent.UpgradeModule
    ): Outcome {
        val pad = body.pads.getOrNull(event.padIndex) ?: return Outcome.Rejected(RejectionReason.INVALID_PAD)
        val type = pad.activeType ?: return Outcome.Rejected(RejectionReason.PAD_EMPTY)
        val cost = Catalog.moduleCostForLevel(type, pad.level + 1)
        val rejection =
            when {
                pad.level >= Catalog.MAX_LEVEL -> RejectionReason.MAX_LEVEL_REACHED
                !canAfford(body.stockpiles, cost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null) return Outcome.Rejected(rejection)
        val raised = pad.copy(level = pad.level + 1, investedCost = addMaps(pad.investedCost, cost))
        return Outcome.Done(
            body.copy(pads = replacePad(body.pads, raised), stockpiles = subtractCost(body.stockpiles, cost)),
            SimEmittedEvent.ModuleUpgraded(body.id, pad.index, type, raised.level)
        )
    }

    private fun dismantle(
        body: BodyState,
        event: SimInputEvent.DismantleModule
    ): Outcome {
        val pad = body.pads.getOrNull(event.padIndex) ?: return Outcome.Rejected(RejectionReason.INVALID_PAD)
        if (pad.moduleType == null) return Outcome.Rejected(RejectionReason.PAD_EMPTY)
        val refund = pad.investedCost
        return Outcome.Done(
            body.copy(pads = replacePad(body.pads, Pad(pad.index)), stockpiles = addMaps(body.stockpiles, refund)),
            SimEmittedEvent.ModuleDismantled(body.id, pad.index, refund)
        )
    }

    private fun swap(
        body: BodyState,
        event: SimInputEvent.SwapModule,
        state: GameState
    ): Outcome {
        val pad = body.pads.getOrNull(event.padIndex) ?: return Outcome.Rejected(RejectionReason.INVALID_PAD)
        val cost = Catalog.moduleCostForLevel(event.newModuleType, 1)
        val refundedPool = addMaps(body.stockpiles, pad.investedCost)
        val rejection =
            when {
                pad.moduleType == null -> RejectionReason.PAD_EMPTY
                !Catalog.isAvailable(event.newModuleType, body.id, state) -> RejectionReason.MODULE_NOT_AVAILABLE
                !canAfford(refundedPool, cost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null) return Outcome.Rejected(rejection)
        val swapped = Pad(pad.index, event.newModuleType, level = 1, investedCost = cost)
        return Outcome.Done(
            body.copy(
                pads = replacePad(body.pads, swapped),
                stockpiles = subtractCost(refundedPool, cost),
                silo = CommonSilo.withGoodsOf(body.silo, event.newModuleType)
            ),
            SimEmittedEvent.ModuleSwapped(body.id, pad.index, event.newModuleType)
        )
    }

    private fun convert(
        body: BodyState,
        event: SimInputEvent.ConvertToFusion,
        state: GameState
    ): Outcome {
        val pad = body.pads.getOrNull(event.padIndex) ?: return Outcome.Rejected(RejectionReason.INVALID_PAD)
        val fusion = ModuleType.FUSION_REACTOR
        val rejection =
            when {
                pad.activeType == null -> RejectionReason.PAD_EMPTY
                pad.activeType != ModuleType.SOLAR_ARRAY || !Catalog.isAvailable(fusion, body.id, state) ->
                    RejectionReason.MODULE_NOT_AVAILABLE
                !canAfford(body.stockpiles, Fusion.conversionCost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null) return Outcome.Rejected(rejection)
        val converted =
            pad.copy(moduleType = fusion, investedCost = addMaps(pad.investedCost, Fusion.conversionCost))
        return Outcome.Done(
            body.copy(
                pads = replacePad(body.pads, converted),
                stockpiles = subtractCost(body.stockpiles, Fusion.conversionCost),
                silo = CommonSilo.withGoodsOf(body.silo, fusion)
            ),
            SimEmittedEvent.ConvertedToFusion(body.id, pad.index)
        )
    }

    /** Free, so trying a better layout never costs levels or resources. */
    private fun move(
        body: BodyState,
        event: SimInputEvent.MoveModule
    ): Outcome {
        val from = body.pads.getOrNull(event.fromPad)
        val to = body.pads.getOrNull(event.toPad)
        return when {
            from == null || to == null || from.index == to.index -> Outcome.Rejected(RejectionReason.INVALID_PAD)
            from.moduleType == null -> Outcome.Rejected(RejectionReason.PAD_EMPTY)
            !body.isPadOpen(to.index) -> Outcome.Rejected(RejectionReason.DISTRICT_LOCKED)
            else -> {
                val traded = replacePad(body.pads, from.copy(index = to.index))
                Outcome.Done(
                    body.copy(pads = replacePad(traded, to.copy(index = from.index))),
                    SimEmittedEvent.ModuleMoved(body.id, from.index, to.index)
                )
            }
        }
    }

    private fun open(
        body: BodyState,
        event: SimInputEvent.OpenDistrict
    ): Outcome {
        val cost = Districts.def(event.districtId).openCost
        return when {
            !Districts.canOpen(body, event.districtId) -> Outcome.Rejected(RejectionReason.DISTRICT_LOCKED)
            !canAfford(body.stockpiles, cost) -> Outcome.Rejected(RejectionReason.INSUFFICIENT_RESOURCES)
            else ->
                Outcome.Done(
                    body.copy(
                        openDistricts = body.openDistricts + event.districtId,
                        stockpiles = subtractCost(body.stockpiles, cost)
                    ),
                    SimEmittedEvent.DistrictOpened(event.districtId)
                )
        }
    }

    private fun replacePad(
        pads: List<Pad>,
        updated: Pad
    ): List<Pad> = pads.map { if (it.index == updated.index) updated else it }

    internal fun subtractCost(
        pool: Map<ResourceType, Double>,
        cost: Map<ResourceType, Double>
    ): Map<ResourceType, Double> =
        pool + cost.mapValues { (resource, needed) -> ((pool[resource] ?: 0.0) - needed).coerceAtLeast(0.0) }
}
