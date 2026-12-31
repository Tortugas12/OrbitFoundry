package com.orbitfoundry.sim

import kotlin.math.ceil
import kotlin.math.pow

data class BodyDefinition(
    val id: BodyId,
    val solarMultiplier: Double,
    val coolingMultiplier: Double,
    val launchFuelMultiplier: Double,
    /** Earth's industry: supply links are worth this much more. */
    val supplyLinkMultiplier: Double = 1.0,
    /** The Moon's weak gravity: shuttles lift this much more cargo. */
    val payloadMultiplier: Double = 1.0,
    /** In °F, with nothing running. */
    val baseTemperature: Double = 70.0
)

data class ModuleDefinition(
    val type: ModuleType,
    val baseCost: Map<ResourceType, Double>,
    val powerProduced: Double = 0.0,
    val powerDemand: Double = 0.0,
    val heatGenerated: Double = 0.0,
    val coolingProvided: Double = 0.0,
    /** This share of its cooling also reaches every other open district. */
    val sharedCooling: Double = 0.0,
    val storageBonus: Double = 0.0,
    val inputsPerSec: Map<ResourceType, Double> = emptyMap(),
    val outputsPerSec: Map<ResourceType, Double> = emptyMap(),
    /** Knowledge needed before this can be built. */
    val requires: TechId? = null
)

object Catalog {
    const val MAX_LEVEL = 25
    const val COST_GROWTH_FACTOR = 1.5
    const val BASE_STORAGE_CAP = 50_000.0
    const val ROUTE_COOLDOWN_SEC = 60.0
    const val BASE_LAUNCH_FUEL = 4.0
    const val DEFAULT_BATCH_SIZE = 40.0
    const val MIN_BATCH_SIZE = 5.0
    const val MAX_BATCH_SIZE = 500.0
    const val TRANSIT_SEC = 60.0

    /** Levels where a building takes a big step and changes its look. */
    val milestoneLevels: List<Int> = listOf(5, 10, 20)

    private const val LEVEL_STEP = 0.20
    private val outputSteps = mapOf(5 to 1.5, 10 to 1.5, 20 to 2.0)
    private val demandSteps = mapOf(5 to 1.25, 10 to 1.25, 20 to 1.5)

    private val bodyDefinitions: Map<BodyId, BodyDefinition> =
        mapOf(
            BodyId.EARTH to
                BodyDefinition(
                    id = BodyId.EARTH,
                    solarMultiplier = 1.0,
                    coolingMultiplier = 1.0,
                    launchFuelMultiplier = 1.0,
                    supplyLinkMultiplier = 2.0
                ),
            BodyId.MOON to
                BodyDefinition(
                    id = BodyId.MOON,
                    solarMultiplier = 1.0,
                    coolingMultiplier = 0.65,
                    launchFuelMultiplier = 0.5,
                    payloadMultiplier = 1.5
                )
        )

    private val moduleDefinitions: Map<ModuleType, ModuleDefinition> =
        listOf(
            ModuleDefinition(
                type = ModuleType.ORE_EXTRACTOR,
                baseCost = mapOf(ResourceType.ORE to 50.0),
                powerDemand = 4.0,
                heatGenerated = 2.0,
                outputsPerSec = mapOf(ResourceType.ORE to 2.0)
            ),
            ModuleDefinition(
                type = ModuleType.ALLOY_SMELTER,
                baseCost = mapOf(ResourceType.ORE to 70.0, ResourceType.ALLOYS to 20.0),
                powerDemand = 6.0,
                heatGenerated = 5.0,
                inputsPerSec = mapOf(ResourceType.ORE to 1.5),
                outputsPerSec = mapOf(ResourceType.ALLOYS to 0.8)
            ),
            ModuleDefinition(
                type = ModuleType.COMPONENT_FAB,
                baseCost = mapOf(ResourceType.ALLOYS to 60.0),
                powerDemand = 8.0,
                heatGenerated = 6.0,
                inputsPerSec = mapOf(ResourceType.ALLOYS to 0.6),
                outputsPerSec = mapOf(ResourceType.COMPONENTS to 0.4)
            ),
            ModuleDefinition(
                type = ModuleType.HULL_SHIPYARD,
                baseCost = mapOf(ResourceType.ALLOYS to 110.0, ResourceType.COMPONENTS to 50.0),
                powerDemand = 10.0,
                heatGenerated = 8.0,
                inputsPerSec = mapOf(ResourceType.COMPONENTS to 0.3),
                outputsPerSec = mapOf(ResourceType.HULLS to 0.15)
            ),
            ModuleDefinition(
                type = ModuleType.FUEL_REFINERY,
                baseCost = mapOf(ResourceType.ORE to 60.0, ResourceType.ALLOYS to 24.0),
                powerDemand = 5.0,
                heatGenerated = 4.0,
                inputsPerSec = mapOf(ResourceType.ORE to 0.4),
                outputsPerSec = mapOf(ResourceType.FUEL to 0.6)
            ),
            ModuleDefinition(
                type = ModuleType.SOLAR_ARRAY,
                baseCost = mapOf(ResourceType.ORE to 40.0, ResourceType.ALLOYS to 16.0),
                powerProduced = 14.0,
                heatGenerated = 2.0
            ),
            ModuleDefinition(
                type = ModuleType.RADIATOR_FIN,
                baseCost = mapOf(ResourceType.ORE to 36.0, ResourceType.ALLOYS to 20.0),
                powerDemand = 1.0,
                coolingProvided = 14.0
            ),
            ModuleDefinition(
                type = ModuleType.CARGO_SILO,
                baseCost = mapOf(ResourceType.ORE to 60.0, ResourceType.ALLOYS to 30.0),
                powerDemand = 1.0,
                heatGenerated = 0.5,
                storageBonus = 40_000.0
            ),
            ModuleDefinition(
                type = ModuleType.LAUNCH_PAD,
                baseCost = mapOf(ResourceType.ALLOYS to 70.0, ResourceType.COMPONENTS to 20.0),
                powerDemand = 4.0,
                heatGenerated = 2.0,
                requires = TechId.ROCKETRY
            )
        ).associateBy { it.type }

    fun bodyDef(bodyId: BodyId): BodyDefinition = bodyDefinitions.getValue(bodyId)

    fun moduleDef(type: ModuleType): ModuleDefinition = moduleDefinitions.getValue(type)

    fun isAvailable(
        type: ModuleType,
        state: GameState
    ): Boolean {
        val needed = moduleDef(type).requires
        return needed == null || needed in state.knowledge
    }

    fun availableModules(state: GameState): List<ModuleType> = ModuleType.entries.filter { isAvailable(it, state) }

    fun producerOf(resource: ResourceType): ModuleType? =
        ModuleType.entries.firstOrNull { resource in moduleDef(it).outputsPerSec }

    fun moduleCostForLevel(
        type: ModuleType,
        targetLevel: Int
    ): Map<ResourceType, Double> {
        val scale = COST_GROWTH_FACTOR.pow(targetLevel.coerceAtLeast(1) - 1)
        return moduleDef(type).baseCost.mapValues { (_, base) -> ceil(base * scale) }
    }

    /** What a building makes: goods, power, cooling or storage. Also scales the goods it uses. */
    fun outputScale(level: Int): Double = levelScale(level, outputSteps)

    /** The power it draws and the heat it gives off grow more slowly, so a higher level is always a better one. */
    fun demandScale(level: Int): Double = levelScale(level, demandSteps)

    fun nextMilestone(level: Int): Int? = milestoneLevels.firstOrNull { it > level }

    private fun levelScale(
        level: Int,
        steps: Map<Int, Double>
    ): Double {
        val linear = 1.0 + (level - 1).coerceAtLeast(0) * LEVEL_STEP
        return steps.entries.fold(linear) { scale, (at, factor) -> if (level >= at) scale * factor else scale }
    }
}
