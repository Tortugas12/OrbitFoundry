package com.orbitfoundry.sim

import kotlin.math.pow

data class BodyDefinition(
    val id: BodyId,
    val initialSlots: Int,
    val maxSlots: Int,
    val solarMultiplier: Double,
    val coolingMultiplier: Double,
    val launchFuelMultiplier: Double,
    val unlockCost: Map<ResourceType, Double>,
    val specialtyResource: ResourceType?,
    /** Earth's industry: neighbouring supply links are worth this much more. */
    val supplyLinkMultiplier: Double = 1.0,
    /** The Moon's weak gravity: shuttles lift this much more cargo. */
    val payloadMultiplier: Double = 1.0,
    /** Europa's ice is hard work: every module draws this much more power. */
    val powerDemandMultiplier: Double = 1.0,
    /** Europa's ocean absorbs any amount of heat. */
    val freeCooling: Boolean = false
)

data class ModuleDefinition(
    val type: ModuleType,
    val baseCost: Map<ResourceType, Double>,
    val powerProduced: Double = 0.0,
    val powerDemand: Double = 0.0,
    val heatGenerated: Double = 0.0,
    val coolingProvided: Double = 0.0,
    val storageBonus: Double = 0.0,
    val inputsPerSec: Map<ResourceType, Double> = emptyMap(),
    val outputsPerSec: Map<ResourceType, Double> = emptyMap(),
    val maxLevel: Int = Catalog.DEFAULT_MAX_MODULE_LEVEL,
    val restrictedBody: BodyId? = null
)

object Catalog {
    const val DEFAULT_MAX_MODULE_LEVEL = 10
    const val BASE_STORAGE_CAP = 50_000.0
    const val SILO_STORAGE_PER_LEVEL = 100_000.0
    const val SILO_HEADROOM_PER_LEVEL = 0.25
    const val EARTH_ABSOLUTE_MAX_SLOTS = 18
    const val OUTER_ABSOLUTE_MAX_SLOTS = 12
    const val LEVEL_OUTPUT_STEP = 0.55
    const val LEVEL_UTILITY_STEP = 0.45
    const val COST_GROWTH_FACTOR = 2.5
    const val ROUTE_COOLDOWN_SEC = 60.0
    const val BASE_LAUNCH_FUEL = 4.0
    const val DEFAULT_BATCH_SIZE = 40.0
    const val MIN_BATCH_SIZE = 5.0
    const val MAX_BATCH_SIZE = 500.0

    private const val EARTH_BASE_SLOTS = 8
    private const val EARTH_MAX_SLOTS = 12
    private const val OUTER_BASE_SLOTS = 6
    private const val OUTER_MAX_SLOTS = 10

    private const val TRANSIT_INNER_SEC = 60.0
    private const val TRANSIT_MID_SEC = 120.0
    private const val TRANSIT_OUTER_SEC = 180.0
    private const val TRANSIT_DEEP_SEC = 240.0
    private const val TRANSIT_DYSON_SEC = 180.0

    private const val EXPAND_BASE_ALLOYS = 40.0
    private const val EXPAND_BASE_COMPONENTS = 12.0
    private const val EXPAND_GROWTH = 1.55

    private val bodyDefinitions: Map<BodyId, BodyDefinition> =
        mapOf(
            BodyId.EARTH to
                BodyDefinition(
                    id = BodyId.EARTH,
                    initialSlots = EARTH_BASE_SLOTS,
                    maxSlots = EARTH_MAX_SLOTS,
                    solarMultiplier = 1.0,
                    coolingMultiplier = 1.0,
                    launchFuelMultiplier = 1.0,
                    unlockCost = emptyMap(),
                    specialtyResource = null,
                    supplyLinkMultiplier = 2.0
                ),
            BodyId.MOON to
                BodyDefinition(
                    id = BodyId.MOON,
                    initialSlots = OUTER_BASE_SLOTS,
                    maxSlots = OUTER_MAX_SLOTS,
                    solarMultiplier = 1.0,
                    coolingMultiplier = 0.65,
                    launchFuelMultiplier = 0.5,
                    unlockCost =
                        mapOf(
                            ResourceType.ORE to 300.0,
                            ResourceType.ALLOYS to 150.0,
                            ResourceType.FUEL to 60.0
                        ),
                    specialtyResource = ResourceType.HELIUM3,
                    payloadMultiplier = 1.5
                ),
            BodyId.MARS to
                BodyDefinition(
                    id = BodyId.MARS,
                    initialSlots = OUTER_BASE_SLOTS,
                    maxSlots = OUTER_MAX_SLOTS,
                    solarMultiplier = 0.65,
                    coolingMultiplier = 0.80,
                    launchFuelMultiplier = 0.75,
                    unlockCost =
                        mapOf(
                            ResourceType.ALLOYS to 12_000.0,
                            ResourceType.COMPONENTS to 6_000.0,
                            ResourceType.FUEL to 6_000.0
                        ),
                    specialtyResource = ResourceType.SILICA
                ),
            BodyId.ASTEROID_BELT to
                BodyDefinition(
                    id = BodyId.ASTEROID_BELT,
                    initialSlots = OUTER_BASE_SLOTS,
                    maxSlots = OUTER_MAX_SLOTS,
                    solarMultiplier = 0.35,
                    coolingMultiplier = 0.90,
                    launchFuelMultiplier = 0.15,
                    unlockCost =
                        mapOf(
                            ResourceType.ALLOYS to 30_000.0,
                            ResourceType.COMPONENTS to 16_000.0,
                            ResourceType.HULLS to 12_000.0,
                            ResourceType.FUEL to 12_000.0
                        ),
                    specialtyResource = ResourceType.TITANIUM
                ),
            BodyId.EUROPA to
                BodyDefinition(
                    id = BodyId.EUROPA,
                    initialSlots = OUTER_BASE_SLOTS,
                    maxSlots = OUTER_MAX_SLOTS,
                    solarMultiplier = 0.20,
                    coolingMultiplier = 1.65,
                    launchFuelMultiplier = 0.85,
                    unlockCost =
                        mapOf(
                            ResourceType.ALLOYS to 40_000.0,
                            ResourceType.COMPONENTS to 25_000.0,
                            ResourceType.HULLS to 18_000.0,
                            ResourceType.TITANIUM to 20_000.0,
                            ResourceType.FUEL to 20_000.0
                        ),
                    specialtyResource = ResourceType.CRYO_ICE,
                    powerDemandMultiplier = 1.5,
                    freeCooling = true
                )
        )

    private val moduleDefinitions: Map<ModuleType, ModuleDefinition> =
        mapOf(
            ModuleType.SOLAR_ARRAY to
                ModuleDefinition(
                    type = ModuleType.SOLAR_ARRAY,
                    baseCost = mapOf(ResourceType.ORE to 20.0, ResourceType.ALLOYS to 8.0),
                    powerProduced = 12.0,
                    heatGenerated = 2.0
                ),
            ModuleType.FUSION_REACTOR to
                ModuleDefinition(
                    type = ModuleType.FUSION_REACTOR,
                    baseCost = mapOf(ResourceType.ALLOYS to 45.0, ResourceType.COMPONENTS to 18.0),
                    powerProduced = 36.0,
                    heatGenerated = 12.0
                ),
            ModuleType.RADIATOR_FIN to
                ModuleDefinition(
                    type = ModuleType.RADIATOR_FIN,
                    baseCost = mapOf(ResourceType.ORE to 18.0, ResourceType.ALLOYS to 10.0),
                    powerDemand = 1.0,
                    coolingProvided = 14.0
                ),
            ModuleType.CRYO_SINK to
                ModuleDefinition(
                    type = ModuleType.CRYO_SINK,
                    baseCost = mapOf(ResourceType.ALLOYS to 40.0, ResourceType.COMPONENTS to 16.0),
                    powerDemand = 3.0,
                    coolingProvided = 32.0
                ),
            ModuleType.ORE_EXTRACTOR to
                ModuleDefinition(
                    type = ModuleType.ORE_EXTRACTOR,
                    baseCost = mapOf(ResourceType.ORE to 25.0),
                    powerDemand = 4.0,
                    heatGenerated = 2.0,
                    outputsPerSec = mapOf(ResourceType.ORE to 2.0)
                ),
            ModuleType.ALLOY_SMELTER to
                ModuleDefinition(
                    type = ModuleType.ALLOY_SMELTER,
                    baseCost = mapOf(ResourceType.ORE to 35.0, ResourceType.ALLOYS to 10.0),
                    powerDemand = 6.0,
                    heatGenerated = 5.0,
                    inputsPerSec = mapOf(ResourceType.ORE to 1.5),
                    outputsPerSec = mapOf(ResourceType.ALLOYS to 0.8)
                ),
            ModuleType.COMPONENT_FAB to
                ModuleDefinition(
                    type = ModuleType.COMPONENT_FAB,
                    baseCost = mapOf(ResourceType.ALLOYS to 30.0),
                    powerDemand = 8.0,
                    heatGenerated = 6.0,
                    inputsPerSec = mapOf(ResourceType.ALLOYS to 0.6),
                    outputsPerSec = mapOf(ResourceType.COMPONENTS to 0.4)
                ),
            ModuleType.HULL_SHIPYARD to
                ModuleDefinition(
                    type = ModuleType.HULL_SHIPYARD,
                    baseCost = mapOf(ResourceType.ALLOYS to 55.0, ResourceType.COMPONENTS to 25.0),
                    powerDemand = 10.0,
                    heatGenerated = 8.0,
                    inputsPerSec = mapOf(ResourceType.COMPONENTS to 0.3),
                    outputsPerSec = mapOf(ResourceType.HULLS to 0.15)
                ),
            ModuleType.FUEL_REFINERY to
                ModuleDefinition(
                    type = ModuleType.FUEL_REFINERY,
                    baseCost = mapOf(ResourceType.ORE to 30.0, ResourceType.ALLOYS to 12.0),
                    powerDemand = 5.0,
                    heatGenerated = 4.0,
                    inputsPerSec = mapOf(ResourceType.ORE to 0.4),
                    outputsPerSec = mapOf(ResourceType.FUEL to 0.6)
                ),
            ModuleType.HELIUM3_HARVESTER to
                ModuleDefinition(
                    type = ModuleType.HELIUM3_HARVESTER,
                    baseCost = mapOf(ResourceType.ALLOYS to 35.0, ResourceType.COMPONENTS to 12.0),
                    powerDemand = 6.0,
                    heatGenerated = 4.0,
                    outputsPerSec = mapOf(ResourceType.HELIUM3 to 0.4),
                    restrictedBody = BodyId.MOON
                ),
            ModuleType.SILICA_REFINERY to
                ModuleDefinition(
                    type = ModuleType.SILICA_REFINERY,
                    baseCost = mapOf(ResourceType.ALLOYS to 40.0, ResourceType.COMPONENTS to 16.0),
                    powerDemand = 6.0,
                    heatGenerated = 5.0,
                    outputsPerSec = mapOf(ResourceType.SILICA to 0.6),
                    restrictedBody = BodyId.MARS
                ),
            ModuleType.TITANIUM_MINER to
                ModuleDefinition(
                    type = ModuleType.TITANIUM_MINER,
                    baseCost = mapOf(ResourceType.ALLOYS to 45.0, ResourceType.COMPONENTS to 20.0),
                    powerDemand = 7.0,
                    heatGenerated = 4.0,
                    outputsPerSec = mapOf(ResourceType.TITANIUM to 0.5),
                    restrictedBody = BodyId.ASTEROID_BELT
                ),
            ModuleType.CRYO_EXTRACTOR to
                ModuleDefinition(
                    type = ModuleType.CRYO_EXTRACTOR,
                    baseCost = mapOf(ResourceType.ALLOYS to 50.0, ResourceType.COMPONENTS to 22.0),
                    powerDemand = 6.0,
                    coolingProvided = 8.0,
                    outputsPerSec = mapOf(ResourceType.CRYO_ICE to 0.5),
                    restrictedBody = BodyId.EUROPA
                ),
            ModuleType.CARGO_SILO to
                ModuleDefinition(
                    type = ModuleType.CARGO_SILO,
                    baseCost = mapOf(ResourceType.ORE to 30.0, ResourceType.ALLOYS to 15.0),
                    powerDemand = 1.0,
                    heatGenerated = 0.5,
                    storageBonus = SILO_STORAGE_PER_LEVEL
                ),
            ModuleType.LAUNCH_PAD to
                ModuleDefinition(
                    type = ModuleType.LAUNCH_PAD,
                    baseCost = mapOf(ResourceType.ALLOYS to 35.0, ResourceType.COMPONENTS to 10.0),
                    powerDemand = 4.0,
                    heatGenerated = 2.0
                )
        )

    private val dysonSegmentCostMap: Map<ResourceType, Double> =
        mapOf(
            ResourceType.ALLOYS to 4_200.0,
            ResourceType.COMPONENTS to 1_500.0,
            ResourceType.HULLS to 1_000.0,
            ResourceType.HELIUM3 to 2_800.0,
            ResourceType.SILICA to 2_800.0,
            ResourceType.TITANIUM to 2_800.0,
            ResourceType.CRYO_ICE to 2_800.0
        )

    fun bodyDef(bodyId: BodyId): BodyDefinition = bodyDefinitions.getValue(bodyId)

    fun moduleDef(type: ModuleType): ModuleDefinition = moduleDefinitions.getValue(type)

    fun allBodies(): List<BodyDefinition> = BodyId.entries.map { bodyDef(it) }

    fun allowedModulesForBody(bodyId: BodyId): List<ModuleType> =
        ModuleType.entries.filter { isModuleAllowedOnBody(it, bodyId) }

    fun isModuleAllowedOnBody(
        type: ModuleType,
        bodyId: BodyId
    ): Boolean {
        val restricted = moduleDef(type).restrictedBody
        return restricted == null || restricted == bodyId
    }

    fun producerOf(resource: ResourceType): ModuleType? =
        ModuleType.entries.firstOrNull { resource in moduleDef(it).outputsPerSec }

    fun moduleCostForLevel(
        type: ModuleType,
        targetLevel: Int
    ): Map<ResourceType, Double> {
        val safeLevel = targetLevel.coerceAtLeast(1)
        val scale = COST_GROWTH_FACTOR.pow(safeLevel - 1)
        return moduleDef(type).baseCost.mapValues { (_, base) ->
            kotlin.math.ceil(base * scale)
        }
    }

    fun expandSlotCost(
        bodyId: BodyId,
        currentSlots: Int
    ): Map<ResourceType, Double> {
        val def = bodyDef(bodyId)
        val expansionIndex = (currentSlots - def.initialSlots).coerceAtLeast(0)
        val scale = EXPAND_GROWTH.pow(expansionIndex)
        return mapOf(
            ResourceType.ALLOYS to kotlin.math.ceil(EXPAND_BASE_ALLOYS * scale),
            ResourceType.COMPONENTS to kotlin.math.ceil(EXPAND_BASE_COMPONENTS * scale)
        )
    }

    fun dysonSegmentCost(): Map<ResourceType, Double> = dysonSegmentCostMap

    private const val STARTER_ORE = 160.0
    private const val STARTER_ALLOYS = 220.0
    private const val STARTER_COMPONENTS = 80.0
    private const val STARTER_FUEL = 80.0
    private const val DISTANCE_OUTER = 3

    fun transitDurationSec(
        source: BodyId,
        destination: RouteDestination
    ): Double =
        when (destination) {
            RouteDestination.DysonEscrow -> TRANSIT_DYSON_SEC
            is RouteDestination.BodyTarget -> {
                val distance = kotlin.math.abs(source.index - destination.bodyId.index)
                when (distance) {
                    0, 1 -> TRANSIT_INNER_SEC
                    2 -> TRANSIT_MID_SEC
                    DISTANCE_OUTER -> TRANSIT_OUTER_SEC
                    else -> TRANSIT_DEEP_SEC
                }
            }
        }

    fun productionLevelScale(level: Int): Double = 1.0 + (level - 1).coerceAtLeast(0) * LEVEL_OUTPUT_STEP

    fun utilityLevelScale(level: Int): Double = 1.0 + (level - 1).coerceAtLeast(0) * LEVEL_UTILITY_STEP

    fun unlockStarterKit(bodyId: BodyId): Map<ResourceType, Double> =
        if (bodyId == BodyId.EARTH) {
            emptyMap()
        } else {
            mapOf(
                ResourceType.ORE to STARTER_ORE,
                ResourceType.ALLOYS to STARTER_ALLOYS,
                ResourceType.COMPONENTS to STARTER_COMPONENTS,
                ResourceType.FUEL to STARTER_FUEL
            )
        }

    fun dysonResources(): List<ResourceType> = dysonSegmentCostMap.keys.toList()
}
