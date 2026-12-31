package com.orbitfoundry.sim

object ActionProcessor {
    private const val FLOAT_EPSILON = 1e-9

    fun processEvent(
        state: GameState,
        event: SimInputEvent,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        when (event) {
            is SimInputEvent.BuildModule -> handleBuild(state, event, events)
            is SimInputEvent.UpgradeModule -> handleUpgrade(state, event, events)
            is SimInputEvent.DismantleModule -> handleDismantle(state, event, events)
            is SimInputEvent.SwapModule -> handleSwap(state, event, events)
            is SimInputEvent.MoveModule -> RingMoveHandler.handleMove(state, event, events)
            is SimInputEvent.ExpandRingSlot -> handleExpandSlot(state, event, events)
            is SimInputEvent.UnlockBody -> handleUnlockBody(state, event, events)
            is SimInputEvent.UpdateSettings -> state.copy(settings = event.settings)
            else -> ProgressionHandlers.processEvent(state, event, events)
        }

    private fun handleBuild(
        state: GameState,
        event: SimInputEvent.BuildModule,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = requireUnlockedBody(state, event.bodyId, events) ?: return state
        val cost = Catalog.moduleCostForLevel(event.moduleType, 1)
        val slot = body.slots.getOrNull(event.slotIndex)
        val rejection =
            when {
                slot == null -> RejectionReason.INVALID_SLOT
                slot.moduleType != null -> RejectionReason.SLOT_OCCUPIED
                !Catalog.isModuleAllowedOnBody(event.moduleType, body.id) -> RejectionReason.MODULE_NOT_ALLOWED_ON_BODY
                !canAfford(body.stockpiles, cost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null) {
            events.add(SimEmittedEvent.ActionRejected(rejection))
            return state
        }
        val built = RingSlot(index = event.slotIndex, moduleType = event.moduleType, level = 1, investedCost = cost)
        val updatedBody =
            body.copy(
                slots = replaceSlot(body.slots, built),
                stockpiles = subtractCost(body.stockpiles, cost)
            )
        events.add(SimEmittedEvent.ModuleBuilt(event.bodyId, event.slotIndex, event.moduleType))
        return state.copy(bodies = state.bodies + (event.bodyId to updatedBody))
    }

    private fun handleUpgrade(
        state: GameState,
        event: SimInputEvent.UpgradeModule,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = requireUnlockedBody(state, event.bodyId, events) ?: return state
        val slot = body.slots.getOrNull(event.slotIndex)
        val moduleType = slot?.moduleType
        val cost = moduleType?.let { Catalog.moduleCostForLevel(it, slot.level + 1) } ?: emptyMap()
        val rejection =
            when {
                slot == null -> RejectionReason.INVALID_SLOT
                moduleType == null -> RejectionReason.SLOT_EMPTY
                slot.level >= Catalog.moduleDef(moduleType).maxLevel -> RejectionReason.MAX_LEVEL_REACHED
                !canAfford(body.stockpiles, cost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null || slot == null || moduleType == null) {
            events.add(SimEmittedEvent.ActionRejected(rejection ?: RejectionReason.INVALID_SLOT))
            return state
        }
        val updatedSlot = slot.copy(level = slot.level + 1, investedCost = addMaps(slot.investedCost, cost))
        val updatedBody =
            body.copy(
                slots = replaceSlot(body.slots, updatedSlot),
                stockpiles = subtractCost(body.stockpiles, cost)
            )
        events.add(SimEmittedEvent.ModuleUpgraded(event.bodyId, slot.index, updatedSlot.level))
        return state.copy(bodies = state.bodies + (event.bodyId to updatedBody))
    }

    private fun handleDismantle(
        state: GameState,
        event: SimInputEvent.DismantleModule,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = requireUnlockedBody(state, event.bodyId, events) ?: return state
        val slot = body.slots.getOrNull(event.slotIndex)
        if (slot == null || slot.moduleType == null) {
            val reason = if (slot == null) RejectionReason.INVALID_SLOT else RejectionReason.SLOT_EMPTY
            events.add(SimEmittedEvent.ActionRejected(reason))
            return state
        }
        val refund = slot.investedCost
        val updatedBody =
            body.copy(
                slots = replaceSlot(body.slots, RingSlot(index = slot.index)),
                stockpiles = addMaps(body.stockpiles, refund)
            )
        events.add(SimEmittedEvent.ModuleDismantled(event.bodyId, slot.index, refund))
        return state.copy(bodies = state.bodies + (event.bodyId to updatedBody))
    }

    private fun handleSwap(
        state: GameState,
        event: SimInputEvent.SwapModule,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = requireUnlockedBody(state, event.bodyId, events) ?: return state
        val slot = body.slots.getOrNull(event.slotIndex)
        val newCost = Catalog.moduleCostForLevel(event.newModuleType, 1)
        val refundedPool = if (slot != null) addMaps(body.stockpiles, slot.investedCost) else body.stockpiles
        val rejection =
            when {
                slot == null -> RejectionReason.INVALID_SLOT
                slot.moduleType == null -> RejectionReason.SLOT_EMPTY
                !Catalog.isModuleAllowedOnBody(event.newModuleType, event.bodyId) ->
                    RejectionReason.MODULE_NOT_ALLOWED_ON_BODY
                !canAfford(refundedPool, newCost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null || slot == null) {
            events.add(SimEmittedEvent.ActionRejected(rejection ?: RejectionReason.INVALID_SLOT))
            return state
        }
        val updatedSlot =
            RingSlot(
                index = slot.index,
                moduleType = event.newModuleType,
                level = 1,
                investedCost = newCost
            )
        val updatedBody =
            body.copy(
                slots = replaceSlot(body.slots, updatedSlot),
                stockpiles = subtractCost(refundedPool, newCost)
            )
        events.add(SimEmittedEvent.ModuleSwapped(event.bodyId, slot.index, event.newModuleType))
        return state.copy(bodies = state.bodies + (event.bodyId to updatedBody))
    }

    private fun handleExpandSlot(
        state: GameState,
        event: SimInputEvent.ExpandRingSlot,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = requireUnlockedBody(state, event.bodyId, events) ?: return state
        if (body.slotCount >= RetroRingSupport.maxSlotsForBody(event.bodyId, state)) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.MAX_SLOTS_REACHED))
            return state
        }
        val cost = Catalog.expandSlotCost(event.bodyId, body.slotCount)
        if (!canAfford(body.stockpiles, cost)) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INSUFFICIENT_RESOURCES))
            return state
        }
        val updatedBody =
            body.copy(
                slotCount = body.slotCount + 1,
                slots = body.slots + RingSlot(index = body.slotCount),
                stockpiles = subtractCost(body.stockpiles, cost)
            )
        events.add(SimEmittedEvent.SlotExpanded(event.bodyId, updatedBody.slotCount))
        return state.copy(bodies = state.bodies + (event.bodyId to updatedBody))
    }

    private fun handleUnlockBody(
        state: GameState,
        event: SimInputEvent.UnlockBody,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = state.bodies.getValue(event.bodyId)
        if (body.unlocked) return state
        val cost = Catalog.bodyDef(event.bodyId).unlockCost
        if (!canAfford(combinedStockpiles(state), cost)) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INSUFFICIENT_RESOURCES))
            return state
        }
        val updatedBodies = deductAcrossBodies(state.bodies, cost).toMutableMap()
        val starterKit = Catalog.unlockStarterKit(event.bodyId)
        updatedBodies[event.bodyId] =
            body.copy(
                unlocked = true,
                stockpiles = addMaps(body.stockpiles, starterKit)
            )
        val unlockedCount = updatedBodies.values.count { it.unlocked }
        events.add(SimEmittedEvent.BodyUnlocked(event.bodyId))
        return state.copy(
            bodies = updatedBodies,
            scaledBaseStorageTier = maxOf(state.scaledBaseStorageTier, unlockedCount)
        )
    }

    fun requireUnlockedBody(
        state: GameState,
        bodyId: BodyId,
        events: MutableList<SimEmittedEvent>
    ): BodyState? {
        val body = state.bodies.getValue(bodyId)
        if (!body.unlocked) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.BODY_LOCKED))
            return null
        }
        return body
    }

    fun combinedStockpiles(state: GameState): Map<ResourceType, Double> {
        val totals = mutableMapOf<ResourceType, Double>()
        for (body in state.bodies.values) {
            if (!body.unlocked) continue
            for ((res, amount) in body.stockpiles) {
                totals[res] = (totals[res] ?: 0.0) + amount
            }
        }
        return totals
    }

    fun addMaps(
        base: Map<ResourceType, Double>,
        addition: Map<ResourceType, Double>
    ): Map<ResourceType, Double> {
        val result = base.toMutableMap()
        for ((res, amount) in addition) {
            result[res] = (result[res] ?: 0.0) + amount
        }
        return result
    }

    private fun replaceSlot(
        slots: List<RingSlot>,
        updated: RingSlot
    ): List<RingSlot> = slots.map { if (it.index == updated.index) updated else it }

    private fun deductAcrossBodies(
        bodies: Map<BodyId, BodyState>,
        cost: Map<ResourceType, Double>
    ): Map<BodyId, BodyState> {
        val mutableBodies = bodies.toMutableMap()
        val remainingCost = cost.toMutableMap()
        for (bodyId in BodyId.entries) {
            val body = mutableBodies.getValue(bodyId)
            if (!body.unlocked) continue
            val updatedStock = body.stockpiles.toMutableMap()
            for ((res, needed) in remainingCost.toMap()) {
                if (needed <= 0.0) continue
                val have = updatedStock[res] ?: 0.0
                val taken = kotlin.math.min(have, needed)
                updatedStock[res] = (have - taken).coerceAtLeast(0.0)
                remainingCost[res] = (needed - taken).coerceAtLeast(0.0)
            }
            mutableBodies[bodyId] = body.copy(stockpiles = updatedStock)
        }
        return mutableBodies
    }

    private fun canAfford(
        pool: Map<ResourceType, Double>,
        cost: Map<ResourceType, Double>
    ): Boolean = cost.all { (res, needed) -> (pool[res] ?: 0.0) + FLOAT_EPSILON >= needed }

    private fun subtractCost(
        pool: Map<ResourceType, Double>,
        cost: Map<ResourceType, Double>
    ): Map<ResourceType, Double> {
        val result = pool.toMutableMap()
        for ((res, needed) in cost) {
            result[res] = ((result[res] ?: 0.0) - needed).coerceAtLeast(0.0)
        }
        return result
    }
}
