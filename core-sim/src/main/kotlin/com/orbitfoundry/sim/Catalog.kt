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
    /** Where the sun sets, solar panels stand still in the dark. On Earth only the sky changes. */
    val hasNights: Boolean = false,
    /** Dust storms come and go, see [Weather]. */
    val hasStorms: Boolean = false,
    /** Its districts lie on rocks that run low, see [Deposits]. */
    val hasRocks: Boolean = false,
    /** What wind turbines get in calm weather. 0 where there is no air. */
    val windMultiplier: Double = 0.0,
    /** Machines get better with every new world. Everything one makes and works through grows by this. */
    val machineScale: Double = 1.0,
    /** Its power, heat and launch fuel grow by this, and that is less. */
    val machineUse: Double = 1.0,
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
    val inputsPerSec: Map<ResourceType, Double> = emptyMap(),
    val outputsPerSec: Map<ResourceType, Double> = emptyMap(),
    /** Energy it can hold, in power for one second. */
    val storage: Double = 0.0,
    /** What one ship from here carries. */
    val cargo: Double = 0.0,
    /** Fuel for one launch. */
    val launchFuel: Double = 0.0,
    /** Time from one launch to the next. */
    val launchSec: Double = 0.0,
    /** Knowledge needed before this can be built. */
    val requires: TechId? = null,
    /** The worlds where it is of any use. */
    val worlds: Set<BodyId> = BodyId.entries.toSet(),
    /** Every other factory in its district makes this much more, without using more. The best one counts. */
    val help: Double = 0.0,
    /** Every other factory in its district needs about this much less. The best one counts. */
    val saves: Double = 0.0,
    /** Every other building in its district runs on about this much less power. The best one counts. */
    val savesPower: Double = 0.0,
    /** Helps every open district of its world. */
    val helpsEverywhere: Boolean = false
)

private data class LaterGoods(
    val resource: ResourceType,
    val fromLevel: Int,
    val share: Double
)

object Catalog {
    const val MAX_LEVEL = 25
    const val COST_GROWTH_FACTOR = 1.5

    /** Levels where a building takes a big step and changes its look. */
    val milestoneLevels: List<Int> = listOf(5, 10, 20)

    private const val LEVEL_STEP = 0.20
    private val steps = mapOf(5 to 1.5, 10 to 1.5, 20 to 2.0)

    /** From these levels on an upgrade also takes goods from further down the chain, as a share of its first price. */
    private val laterGoods =
        listOf(
            LaterGoods(ResourceType.COMPONENTS, fromLevel = 6, share = 0.35),
            LaterGoods(ResourceType.HULLS, fromLevel = 9, share = 0.15)
        )

    private val bodyDefinitions: Map<BodyId, BodyDefinition> =
        mapOf(
            BodyId.EARTH to
                BodyDefinition(
                    id = BodyId.EARTH,
                    solarMultiplier = 1.0,
                    coolingMultiplier = 1.0,
                    launchFuelMultiplier = 1.0,
                    supplyLinkMultiplier = 2.0,
                    windMultiplier = 1.0
                ),
            BodyId.MOON to
                BodyDefinition(
                    id = BodyId.MOON,
                    solarMultiplier = 1.0,
                    coolingMultiplier = 0.65,
                    launchFuelMultiplier = 0.5,
                    payloadMultiplier = 1.5,
                    hasNights = true,
                    machineScale = 1.5,
                    machineUse = 1.3
                ),
            BodyId.MARS to
                BodyDefinition(
                    id = BodyId.MARS,
                    solarMultiplier = 0.6,
                    coolingMultiplier = 0.8,
                    launchFuelMultiplier = 0.7,
                    payloadMultiplier = 1.25,
                    hasStorms = true,
                    windMultiplier = 0.6,
                    machineScale = 2.2,
                    machineUse = 1.7
                ),
            BodyId.BELT to
                BodyDefinition(
                    id = BodyId.BELT,
                    solarMultiplier = 0.45,
                    coolingMultiplier = 0.75,
                    launchFuelMultiplier = 0.4,
                    payloadMultiplier = 1.5,
                    hasRocks = true,
                    machineScale = 3.2,
                    machineUse = 2.2
                ),
            BodyId.EUROPA to
                BodyDefinition(
                    id = BodyId.EUROPA,
                    solarMultiplier = 0.35,
                    coolingMultiplier = 1.0,
                    launchFuelMultiplier = 0.5,
                    payloadMultiplier = 1.5,
                    machineScale = 4.5,
                    machineUse = 2.8,
                    // The top of the target zone is where ice melts.
                    baseTemperature = -18.0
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
                powerProduced = 12.0,
                heatGenerated = 1.0
            ),
            ModuleDefinition(
                type = ModuleType.RADIATOR_FIN,
                baseCost = mapOf(ResourceType.ORE to 36.0, ResourceType.ALLOYS to 20.0),
                powerDemand = 1.0,
                coolingProvided = 14.0
            ),
            ModuleDefinition(
                type = ModuleType.LAUNCH_PAD,
                baseCost = mapOf(ResourceType.ALLOYS to 70.0, ResourceType.COMPONENTS to 20.0),
                powerDemand = 4.0,
                heatGenerated = 2.0,
                cargo = 400.0,
                launchFuel = 40.0,
                launchSec = 60.0,
                requires = TechId.ROCKETRY
            ),
            ModuleDefinition(
                type = ModuleType.HELIUM3_HARVESTER,
                baseCost = mapOf(ResourceType.ALLOYS to 80.0, ResourceType.COMPONENTS to 30.0),
                powerDemand = 7.0,
                heatGenerated = 3.0,
                outputsPerSec = mapOf(ResourceType.HELIUM3 to 0.25),
                worlds = setOf(BodyId.MOON)
            ),
            ModuleDefinition(
                type = ModuleType.BATTERY_BANK,
                baseCost = mapOf(ResourceType.ALLOYS to 50.0, ResourceType.COMPONENTS to 20.0),
                heatGenerated = 1.0,
                storage = 43_200.0,
                worlds = setOf(BodyId.MOON, BodyId.MARS)
            ),
            ModuleDefinition(
                type = ModuleType.FUSION_REACTOR,
                baseCost = mapOf(ResourceType.ALLOYS to 60.0, ResourceType.COMPONENTS to 40.0),
                powerProduced = 35.0,
                heatGenerated = 3.0,
                inputsPerSec = mapOf(ResourceType.HELIUM3 to 0.02),
                requires = TechId.FUSION
            ),
            ModuleDefinition(
                type = ModuleType.SILICA_SIFTER,
                baseCost = mapOf(ResourceType.ALLOYS to 100.0, ResourceType.COMPONENTS to 40.0),
                powerDemand = 7.0,
                heatGenerated = 3.0,
                outputsPerSec = mapOf(ResourceType.SILICA to 0.25),
                worlds = setOf(BodyId.MARS)
            ),
            ModuleDefinition(
                type = ModuleType.WIND_TURBINE,
                baseCost = mapOf(ResourceType.COMPONENTS to 50.0, ResourceType.SILICA to 30.0),
                powerProduced = 22.0,
                heatGenerated = 1.0,
                coolingProvided = 6.0,
                requires = TechId.WIND_POWER,
                worlds = setOf(BodyId.EARTH, BodyId.MARS)
            ),
            ModuleDefinition(
                type = ModuleType.ROBOT_HUB,
                baseCost = mapOf(ResourceType.COMPONENTS to 90.0, ResourceType.SILICA to 60.0),
                powerDemand = 7.0,
                heatGenerated = 4.0,
                requires = TechId.ROBOTICS,
                help = 0.15
            ),
            ModuleDefinition(
                type = ModuleType.TITANIUM_MINER,
                baseCost = mapOf(ResourceType.ALLOYS to 120.0, ResourceType.COMPONENTS to 50.0),
                powerDemand = 7.0,
                heatGenerated = 3.0,
                outputsPerSec = mapOf(ResourceType.TITANIUM to 0.25),
                worlds = setOf(BodyId.BELT)
            ),
            ModuleDefinition(
                type = ModuleType.RECLAIMER,
                baseCost = mapOf(ResourceType.COMPONENTS to 100.0, ResourceType.TITANIUM to 60.0),
                powerDemand = 7.0,
                heatGenerated = 4.0,
                requires = TechId.RECYCLING,
                saves = 0.25
            ),
            ModuleDefinition(
                type = ModuleType.ICE_DRILL,
                baseCost = mapOf(ResourceType.ALLOYS to 140.0, ResourceType.COMPONENTS to 60.0),
                powerDemand = 7.0,
                heatGenerated = 2.0,
                outputsPerSec = mapOf(ResourceType.CRYO_ICE to 0.25),
                worlds = setOf(BodyId.EUROPA)
            ),
            ModuleDefinition(
                type = ModuleType.SUPERCONDUCTOR,
                baseCost = mapOf(ResourceType.COMPONENTS to 120.0, ResourceType.CRYO_ICE to 60.0),
                powerDemand = 3.0,
                heatGenerated = 2.0,
                requires = TechId.SUPERCONDUCTORS,
                savesPower = 0.35
            )
        ).associateBy { it.type }

    fun bodyDef(bodyId: BodyId): BodyDefinition = bodyDefinitions.getValue(bodyId)

    fun moduleDef(type: ModuleType): ModuleDefinition = moduleDefinitions.getValue(type)

    fun isAvailable(
        type: ModuleType,
        bodyId: BodyId,
        state: GameState
    ): Boolean {
        val def = moduleDef(type)
        val isKnown = def.requires == null || def.requires in state.knowledge
        return isKnown && bodyId in def.worlds
    }

    fun availableModules(
        bodyId: BodyId,
        state: GameState
    ): List<ModuleType> = ModuleType.entries.filter { isAvailable(it, bodyId, state) }

    fun producerOf(resource: ResourceType): ModuleType? =
        ModuleType.entries.firstOrNull { resource in moduleDef(it).outputsPerSec }

    /** The worlds where this can be made at all. */
    fun worldsOf(resource: ResourceType): Set<BodyId> =
        producerOf(resource)?.let { moduleDef(it).worlds } ?: BodyId.entries.toSet()

    /** Goods from further down the chain that an upgrade to this level takes, whatever the building. */
    fun laterGoodsFor(level: Int): List<ResourceType> = laterGoods.filter { level >= it.fromLevel }.map { it.resource }

    fun moduleCostForLevel(
        type: ModuleType,
        targetLevel: Int
    ): Map<ResourceType, Double> {
        val scale = COST_GROWTH_FACTOR.pow(targetLevel.coerceAtLeast(1) - 1)
        val first = moduleDef(type).baseCost
        val later =
            laterGoods.filter { targetLevel >= it.fromLevel }.associate { it.resource to first.values.sum() * it.share }
        return ActionProcessor.addMaps(first, later).mapValues { (_, base) -> ceil(base * scale) }
    }

    /**
     * Everything a building makes, uses and gives off grows by the same factor. If power and heat grew more slowly, a
     * few solar panels and radiators would soon be enough for everything, and no longer worth a thought.
     */
    fun levelScale(level: Int): Double {
        val linear = 1.0 + (level - 1).coerceAtLeast(0) * LEVEL_STEP
        return steps.entries.fold(linear) { scale, (at, factor) -> if (level >= at) scale * factor else scale }
    }

    /** What a building makes and works through, compared to a new one on Earth. */
    fun outputScale(
        level: Int,
        bodyId: BodyId
    ): Double = levelScale(level) * bodyDef(bodyId).machineScale

    /** Its power, heat and launch fuel, compared to a new one on Earth. */
    fun useScale(
        level: Int,
        bodyId: BodyId
    ): Double = levelScale(level) * bodyDef(bodyId).machineUse

    fun nextMilestone(level: Int): Int? = milestoneLevels.firstOrNull { it > level }
}
