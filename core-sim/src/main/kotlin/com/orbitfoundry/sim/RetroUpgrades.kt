package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

@Serializable
enum class RetroUpgradeId {
    COMPACT_FUSION,
    MASS_ASSISTED_LAUNCHES,
    HIGH_OUTPUT_SOLAR_GLASS,
    SHORT_HOP_MASS_DRIVERS,
    EXPANDED_RING_FRAMES,
    HEAVY_FREIGHTERS,
    SUPERCOOLED_RADIATORS
}

data class RetroUpgradeDef(
    val id: RetroUpgradeId,
    val originBody: BodyId,
    val targetBodies: List<BodyId>,
    val affectedBodies: List<BodyId>,
    val resource: ResourceType,
    val requiredAmount: Double
)

object RetroUpgrades {
    const val COMPACT_FUSION_POWER_MULT = 2.2
    const val MASS_ASSISTED_LAUNCH_FUEL_MULT = 0.5
    const val SOLAR_GLASS_OUTPUT_MULT = 2.5
    const val SOLAR_GLASS_MARS_COOLING_MULT = 1.25
    const val SOLAR_GLASS_MARS_STORM_SOLAR_FACTOR = 0.75
    const val SHORT_HOP_TRANSIT_MULT = 0.6
    const val EXPANDED_RING_FRAME_SLOTS = 2
    const val EXPANDED_RING_FRAME_STORAGE_SCALE = 2.0
    const val HEAVY_FREIGHTERS_PAYLOAD_MULT = 3.0
    const val SUPERCOOLED_HEAT_MULT = 0.55

    private val solarGlassTargets = setOf(BodyId.EARTH, BodyId.MOON)
    private val expandedFrameTargets = listOf(BodyId.EARTH, BodyId.MOON, BodyId.MARS)

    private val definitions: List<RetroUpgradeDef> =
        listOf(
            RetroUpgradeDef(
                id = RetroUpgradeId.COMPACT_FUSION,
                originBody = BodyId.MOON,
                targetBodies = listOf(BodyId.EARTH),
                affectedBodies = listOf(BodyId.EARTH),
                resource = ResourceType.HELIUM3,
                requiredAmount = 150.0
            ),
            RetroUpgradeDef(
                id = RetroUpgradeId.MASS_ASSISTED_LAUNCHES,
                originBody = BodyId.MOON,
                targetBodies = listOf(BodyId.EARTH),
                affectedBodies = listOf(BodyId.EARTH),
                resource = ResourceType.HELIUM3,
                requiredAmount = 450.0
            ),
            RetroUpgradeDef(
                id = RetroUpgradeId.HIGH_OUTPUT_SOLAR_GLASS,
                originBody = BodyId.MARS,
                targetBodies = listOf(BodyId.EARTH, BodyId.MOON),
                affectedBodies = listOf(BodyId.EARTH, BodyId.MOON, BodyId.MARS),
                resource = ResourceType.SILICA,
                requiredAmount = 300.0
            ),
            RetroUpgradeDef(
                id = RetroUpgradeId.SHORT_HOP_MASS_DRIVERS,
                originBody = BodyId.MARS,
                targetBodies = listOf(BodyId.EARTH, BodyId.MOON),
                affectedBodies = listOf(BodyId.EARTH, BodyId.MOON, BodyId.MARS),
                resource = ResourceType.SILICA,
                requiredAmount = 900.0
            ),
            RetroUpgradeDef(
                id = RetroUpgradeId.EXPANDED_RING_FRAMES,
                originBody = BodyId.ASTEROID_BELT,
                targetBodies = expandedFrameTargets,
                affectedBodies = expandedFrameTargets,
                resource = ResourceType.TITANIUM,
                requiredAmount = 400.0
            ),
            RetroUpgradeDef(
                id = RetroUpgradeId.HEAVY_FREIGHTERS,
                originBody = BodyId.ASTEROID_BELT,
                targetBodies = expandedFrameTargets,
                affectedBodies = BodyId.entries,
                resource = ResourceType.TITANIUM,
                requiredAmount = 1_200.0
            ),
            RetroUpgradeDef(
                id = RetroUpgradeId.SUPERCOOLED_RADIATORS,
                originBody = BodyId.EUROPA,
                targetBodies = BodyId.entries,
                affectedBodies = BodyId.entries,
                resource = ResourceType.CRYO_ICE,
                requiredAmount = 500.0
            )
        )

    private val byId: Map<RetroUpgradeId, RetroUpgradeDef> = definitions.associateBy { it.id }

    fun all(): List<RetroUpgradeDef> = definitions

    fun def(id: RetroUpgradeId): RetroUpgradeDef = byId.getValue(id)

    fun forOrigin(bodyId: BodyId): List<RetroUpgradeDef> = definitions.filter { it.originBody == bodyId }

    fun nextForOrigin(
        bodyId: BodyId,
        state: GameState
    ): RetroUpgradeDef? = definitions.firstOrNull { it.originBody == bodyId && it.id !in state.retroUpgradesUnlocked }

    fun nextAffecting(
        bodyId: BodyId,
        state: GameState
    ): RetroUpgradeDef? =
        definitions.firstOrNull {
            bodyId in it.affectedBodies &&
                it.id !in state.retroUpgradesUnlocked &&
                state.bodies.getValue(it.originBody).unlocked
        }

    fun progressFraction(
        state: GameState,
        id: RetroUpgradeId
    ): Double {
        if (id in state.retroUpgradesUnlocked) return 1.0
        val required = def(id).requiredAmount
        if (required <= 0.0) return 1.0
        return ((state.retroEscrow[id] ?: 0.0) / required).coerceIn(0.0, 1.0)
    }

    fun fusionPowerMultiplier(
        bodyId: BodyId,
        state: GameState
    ): Double =
        if (bodyId == BodyId.EARTH && RetroUpgradeId.COMPACT_FUSION in state.retroUpgradesUnlocked) {
            COMPACT_FUSION_POWER_MULT
        } else {
            1.0
        }

    fun solarOutputMultiplier(
        bodyId: BodyId,
        state: GameState
    ): Double =
        if (bodyId in solarGlassTargets && RetroUpgradeId.HIGH_OUTPUT_SOLAR_GLASS in state.retroUpgradesUnlocked) {
            SOLAR_GLASS_OUTPUT_MULT
        } else {
            1.0
        }

    fun marsCoolingMultiplier(
        bodyId: BodyId,
        state: GameState
    ): Double =
        if (bodyId == BodyId.MARS && RetroUpgradeId.HIGH_OUTPUT_SOLAR_GLASS in state.retroUpgradesUnlocked) {
            SOLAR_GLASS_MARS_COOLING_MULT
        } else {
            1.0
        }

    fun marsStormSolarFactor(state: GameState): Double =
        if (RetroUpgradeId.HIGH_OUTPUT_SOLAR_GLASS in state.retroUpgradesUnlocked) {
            SOLAR_GLASS_MARS_STORM_SOLAR_FACTOR
        } else {
            BodyRules.STORM_SOLAR_FACTOR
        }

    fun launchFuelMultiplier(
        source: BodyId,
        destination: RouteDestination?,
        state: GameState
    ): Double {
        if (RetroUpgradeId.SHORT_HOP_MASS_DRIVERS in state.retroUpgradesUnlocked &&
            RetroRingSupport.isShortHop(source, destination)
        ) {
            return 0.0
        }
        return if (source == BodyId.EARTH && RetroUpgradeId.MASS_ASSISTED_LAUNCHES in state.retroUpgradesUnlocked) {
            MASS_ASSISTED_LAUNCH_FUEL_MULT
        } else {
            1.0
        }
    }

    fun transitDurationMultiplier(
        source: BodyId,
        destination: RouteDestination,
        state: GameState
    ): Double =
        if (RetroUpgradeId.SHORT_HOP_MASS_DRIVERS in state.retroUpgradesUnlocked &&
            RetroRingSupport.isShortHop(source, destination)
        ) {
            SHORT_HOP_TRANSIT_MULT
        } else {
            1.0
        }

    fun payloadMultiplier(state: GameState): Double =
        if (RetroUpgradeId.HEAVY_FREIGHTERS in state.retroUpgradesUnlocked) {
            HEAVY_FREIGHTERS_PAYLOAD_MULT
        } else {
            1.0
        }

    fun heatGenerationMultiplier(state: GameState): Double =
        if (RetroUpgradeId.SUPERCOOLED_RADIATORS in state.retroUpgradesUnlocked) {
            SUPERCOOLED_HEAT_MULT
        } else {
            1.0
        }
}

data class RetroDeliveryInput(
    val sourceBody: BodyId,
    val targetBody: BodyId,
    val resource: ResourceType,
    val amount: Double,
    val unlocked: Set<RetroUpgradeId>,
    val escrow: Map<RetroUpgradeId, Double>
)

data class RetroDeliveryUpdate(
    val retroUpgradesUnlocked: Set<RetroUpgradeId>,
    val retroEscrow: Map<RetroUpgradeId, Double>,
    val unlockedNow: List<RetroUpgradeId>
)

object RetroRingSupport {
    private val innerBodies = setOf(BodyId.EARTH, BodyId.MOON, BodyId.MARS)
    private val expandedFrameTargets = listOf(BodyId.EARTH, BodyId.MOON, BodyId.MARS)

    fun isShortHop(
        source: BodyId,
        destination: RouteDestination?
    ): Boolean =
        destination is RouteDestination.BodyTarget &&
            source in innerBodies &&
            destination.bodyId in innerBodies

    fun absoluteMaxSlots(bodyId: BodyId): Int =
        if (bodyId == BodyId.EARTH) Catalog.EARTH_ABSOLUTE_MAX_SLOTS else Catalog.OUTER_ABSOLUTE_MAX_SLOTS

    fun maxSlotsForBody(
        bodyId: BodyId,
        state: GameState
    ): Int {
        val baseMax = Catalog.bodyDef(bodyId).maxSlots
        val retroBonus = extraSlotsForBody(bodyId, state)
        val ftlBonus = if (bodyId == BodyId.EARTH) FtlPrestige.earthBonusSlots(state) else 0
        return (baseMax + retroBonus + ftlBonus).coerceAtMost(absoluteMaxSlots(bodyId))
    }

    fun extraSlotsForBody(
        bodyId: BodyId,
        state: GameState
    ): Int =
        if (bodyId in expandedFrameTargets && RetroUpgradeId.EXPANDED_RING_FRAMES in state.retroUpgradesUnlocked) {
            RetroUpgrades.EXPANDED_RING_FRAME_SLOTS
        } else {
            0
        }

    fun storageScale(state: GameState): Double =
        if (RetroUpgradeId.EXPANDED_RING_FRAMES in state.retroUpgradesUnlocked) {
            RetroUpgrades.EXPANDED_RING_FRAME_STORAGE_SCALE
        } else {
            1.0
        }

    fun recordDelivery(
        input: RetroDeliveryInput,
        bodies: MutableMap<BodyId, BodyState>,
        events: MutableList<SimEmittedEvent>
    ): RetroDeliveryUpdate {
        if (input.amount <= 0.0 || !input.amount.isFinite()) {
            return RetroDeliveryUpdate(input.unlocked, input.escrow, emptyList())
        }
        val eligible =
            RetroUpgrades.all().filter { def ->
                def.id !in input.unlocked &&
                    def.originBody == input.sourceBody &&
                    def.resource == input.resource &&
                    input.targetBody in def.targetBodies
            }
        if (eligible.isEmpty()) {
            return RetroDeliveryUpdate(input.unlocked, input.escrow, emptyList())
        }
        val nextEscrow = input.escrow.toMutableMap()
        val nextUnlocked = input.unlocked.toMutableSet()
        val newlyUnlocked = mutableListOf<RetroUpgradeId>()
        for (def in eligible) {
            val updated = (nextEscrow[def.id] ?: 0.0) + input.amount
            nextEscrow[def.id] = updated
            if (updated >= def.requiredAmount) {
                nextUnlocked.add(def.id)
                newlyUnlocked.add(def.id)
                events.add(SimEmittedEvent.RetroUpgradeUnlocked(def.id, def.affectedBodies))
                if (def.id == RetroUpgradeId.EXPANDED_RING_FRAMES) {
                    applyExpandedRingFrames(bodies)
                }
            }
        }
        return RetroDeliveryUpdate(nextUnlocked, nextEscrow, newlyUnlocked)
    }

    private fun applyExpandedRingFrames(bodies: MutableMap<BodyId, BodyState>) {
        for (bodyId in expandedFrameTargets) {
            val body = bodies[bodyId] ?: continue
            val maxAllowed = absoluteMaxSlots(bodyId)
            val targetCount = (body.slotCount + RetroUpgrades.EXPANDED_RING_FRAME_SLOTS).coerceAtMost(maxAllowed)
            if (targetCount > body.slotCount) {
                val extra =
                    (body.slotCount until targetCount).map { idx ->
                        RingSlot(index = idx)
                    }
                bodies[bodyId] = body.copy(slotCount = targetCount, slots = body.slots + extra)
            }
        }
    }
}
