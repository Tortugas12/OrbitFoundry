package com.orbitfoundry.sim

/** Reactors burn Helium-3 and don't care about the sun. Without any they still give a little, so nothing gets stuck. */
object Fusion {
    const val UNFUELED_OUTPUT = 0.35

    /** The same at every level, because the panel keeps its level. */
    val conversionCost: Map<ResourceType, Double> =
        mapOf(ResourceType.COMPONENTS to 2_000.0, ResourceType.HELIUM3 to 100.0)

    fun burnPerSec(
        body: BodyState,
        state: GameState
    ): Double =
        body.pads.sumOf { pad ->
            if (pad.activeType != ModuleType.FUSION_REACTOR) return@sumOf 0.0
            val rate = Evolutions.workingDef(pad)?.inputsPerSec?.get(ResourceType.HELIUM3) ?: 0.0
            val push = Overdrive.outputFactor(state, Districts.districtOf(body.id, pad.index))
            rate * Catalog.outputScale(pad.level, body.id) * push
        }

    /** For how much of [deltaSec] there is Helium-3, from 0 to 1. */
    fun fueledShare(
        body: BodyState,
        state: GameState,
        deltaSec: Double = 1.0
    ): Double {
        val needed = burnPerSec(body, state) * deltaSec
        return if (needed <= 0.0) 1.0 else (body.stock(ResourceType.HELIUM3) / needed).coerceIn(0.0, 1.0)
    }

    fun outputWith(fueledShare: Double): Double = UNFUELED_OUTPUT + (1.0 - UNFUELED_OUTPUT) * fueledShare

    internal fun convert(
        body: BodyState,
        event: SimInputEvent.ConvertToFusion,
        state: GameState
    ): ActionProcessor.Outcome {
        val pad =
            body.pads.getOrNull(event.padIndex)
                ?: return ActionProcessor.Outcome.Rejected(RejectionReason.INVALID_PAD)
        val fusion = ModuleType.FUSION_REACTOR
        val rejection =
            when {
                pad.activeType == null -> RejectionReason.PAD_EMPTY
                pad.activeType != ModuleType.SOLAR_ARRAY || !Catalog.isAvailable(fusion, body.id, state) ->
                    RejectionReason.MODULE_NOT_AVAILABLE
                !ActionProcessor.canAfford(body.stockpiles, conversionCost) -> RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null) return ActionProcessor.Outcome.Rejected(rejection)
        val converted =
            pad.copy(moduleType = fusion, investedCost = ActionProcessor.addMaps(pad.investedCost, conversionCost))
        val after =
            body.copy(
                pads = ActionProcessor.replacePad(body.pads, converted),
                stockpiles = ActionProcessor.subtractCost(body.stockpiles, conversionCost)
            )
        return ActionProcessor.Outcome.Done(
            StoragePlanner.withRoomFor(after, state, CommonSilo.newGoodsOf(body, fusion)),
            SimEmittedEvent.ConvertedToFusion(body.id, pad.index)
        )
    }

    /** What the player could do for more power from Helium-3. */
    internal fun waysToGrow(
        body: BodyState,
        state: GameState
    ): List<SimInputEvent> {
        val raises = body.pads.filter { it.activeType == ModuleType.FUSION_REACTOR }
        val converts = body.pads.filter { it.activeType == ModuleType.SOLAR_ARRAY && TechId.FUSION in state.knowledge }
        return raises.map { SimInputEvent.UpgradeModule(body.id, it.index) } +
            converts.map { SimInputEvent.ConvertToFusion(body.id, it.index) }
    }
}
