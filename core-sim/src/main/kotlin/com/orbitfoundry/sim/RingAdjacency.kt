package com.orbitfoundry.sim

enum class LinkKind {
    /** The neighbour produces something this module consumes. */
    SUPPLY,

    /** A radiator or sink drawing heat straight from a hot neighbour. */
    COOLING,

    /** Two of the same module side by side. */
    MATCHED
}

/** A bonus that [slotIndex] receives because of the module in [neighborIndex]. */
data class SlotLink(
    val slotIndex: Int,
    val neighborIndex: Int,
    val neighborType: ModuleType,
    val kind: LinkKind,
    val bonus: Double
)

/** What placing a module in a slot would earn it, and what it would add to the modules either side. */
data class PlacementPreview(
    val ownBonus: Double,
    val neighborBonus: Double
)

/**
 * Slots form a closed ring, so each has exactly two neighbours. Links only ever add a bonus: an unlinked module works
 * at its normal rate.
 */
object RingAdjacency {
    const val SUPPLY_BONUS = 0.15
    const val COOLING_BONUS = 0.15
    const val MATCHED_BONUS = 0.05
    private const val HOT_MODULE_HEAT = 4.0

    private val coolers = setOf(ModuleType.RADIATOR_FIN, ModuleType.CRYO_SINK)

    fun neighborIndices(
        slotIndex: Int,
        slotCount: Int
    ): List<Int> = listOf((slotIndex + slotCount - 1) % slotCount, (slotIndex + 1) % slotCount)

    fun linksFor(
        body: BodyState,
        slotIndex: Int
    ): List<SlotLink> {
        val type = activeType(body, slotIndex) ?: return emptyList()
        return neighborIndices(slotIndex, body.slots.size).mapNotNull { neighbor ->
            val neighborType = activeType(body, neighbor)
            val kind = neighborType?.let { linkKind(type, it, body.id) }
            if (neighborType == null || kind == null) {
                null
            } else {
                SlotLink(slotIndex, neighbor, neighborType, kind, bonusFor(kind, body.id))
            }
        }
    }

    fun allLinks(body: BodyState): List<SlotLink> = body.slots.flatMap { linksFor(body, it.index) }

    fun slotMultiplier(
        body: BodyState,
        slotIndex: Int
    ): Double = 1.0 + linksFor(body, slotIndex).sumOf { it.bonus }

    fun preview(
        body: BodyState,
        slotIndex: Int,
        type: ModuleType
    ): PlacementPreview {
        val placed = withModule(body, slotIndex, type)
        val vacated = withModule(body, slotIndex, null)
        val neighbors = neighborIndices(slotIndex, body.slots.size)
        val gained = neighbors.sumOf { slotMultiplier(placed, it) - slotMultiplier(vacated, it) }
        return PlacementPreview(ownBonus = slotMultiplier(placed, slotIndex) - 1.0, neighborBonus = gained)
    }

    fun isCooler(type: ModuleType): Boolean = type in coolers

    private fun withModule(
        body: BodyState,
        slotIndex: Int,
        type: ModuleType?
    ): BodyState {
        val level = if (type == null) 0 else 1
        return body.copy(
            slots = body.slots.map { if (it.index == slotIndex) RingSlot(slotIndex, type, level) else it }
        )
    }

    private fun activeType(
        body: BodyState,
        slotIndex: Int
    ): ModuleType? = body.slots.getOrNull(slotIndex)?.takeIf { it.level > 0 }?.moduleType

    private fun linkKind(
        type: ModuleType,
        neighborType: ModuleType,
        bodyId: BodyId
    ): LinkKind? {
        val def = Catalog.moduleDef(type)
        val neighborDef = Catalog.moduleDef(neighborType)
        val cools = isCooler(type) && !Catalog.bodyDef(bodyId).freeCooling
        val hasOutput = def.outputsPerSec.isNotEmpty() || def.powerProduced > 0.0
        return when {
            def.inputsPerSec.keys.any { it in neighborDef.outputsPerSec } -> LinkKind.SUPPLY
            cools && neighborDef.heatGenerated >= HOT_MODULE_HEAT -> LinkKind.COOLING
            type == neighborType && (hasOutput || cools) -> LinkKind.MATCHED
            else -> null
        }
    }

    private fun bonusFor(
        kind: LinkKind,
        bodyId: BodyId
    ): Double =
        when (kind) {
            LinkKind.SUPPLY -> SUPPLY_BONUS * Catalog.bodyDef(bodyId).supplyLinkMultiplier
            LinkKind.COOLING -> COOLING_BONUS
            LinkKind.MATCHED -> MATCHED_BONUS
        }
}
