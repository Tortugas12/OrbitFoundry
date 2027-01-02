package com.orbitfoundry.sim

/**
 * The last great work in the home solar system. After deploying the Solar Construction Station from Earth, every world
 * ships its materials to solar orbit. Each completed part builds onto the sphere and unlocks a major empire-wide perk.
 */
object DysonSphere {
    const val MINING_RING_BONUS = 0.25
    const val POWER_COLLECTOR_BONUS = 0.35
    const val CRAFTING_SAIL_BONUS = 0.25
    const val DEMAND_COOLING_REDUCTION = 0.25
    const val SHIPPING_STATION_BONUS = 0.40
    const val CORE_POWER_BONUS = 1.00
    const val CORE_OUTPUT_BONUS = 0.25

    private const val MIN_SEC = 60.0

    private val around =
        listOf(ProjectId.DYSON_COLLECTOR, ProjectId.DYSON_SAIL, ProjectId.DYSON_COOLING)

    /** The six Dyson Sphere parts in enum order. With the last one the sphere is switched on. */
    val parts: List<ProjectId> =
        listOf(ProjectId.DYSON_RING) + around + ProjectId.DYSON_STATION + ProjectId.DYSON_CORE

    private val buildDurations: Map<ProjectId, Double> =
        mapOf(
            ProjectId.DYSON_RING to 30.0 * MIN_SEC,
            ProjectId.DYSON_COLLECTOR to 45.0 * MIN_SEC,
            ProjectId.DYSON_SAIL to 60.0 * MIN_SEC,
            ProjectId.DYSON_COOLING to 75.0 * MIN_SEC,
            ProjectId.DYSON_STATION to 120.0 * MIN_SEC,
            ProjectId.DYSON_CORE to 180.0 * MIN_SEC
        )

    private val partCosts: Map<ProjectId, Map<ResourceType, Double>> =
        mapOf(
            ProjectId.DYSON_RING to
                mapOf(
                    ResourceType.ALLOYS to 20_000.0,
                    ResourceType.COMPONENTS to 5_000.0,
                    ResourceType.HULLS to 1_200.0,
                    ResourceType.TITANIUM to 5_000.0,
                    ResourceType.HELIUM3 to 2_000.0,
                    ResourceType.SILICA to 2_000.0,
                    ResourceType.CRYO_ICE to 2_000.0
                ),
            ProjectId.DYSON_COLLECTOR to
                mapOf(
                    ResourceType.ALLOYS to 25_000.0,
                    ResourceType.COMPONENTS to 6_500.0,
                    ResourceType.HULLS to 1_600.0,
                    ResourceType.HELIUM3 to 6_000.0,
                    ResourceType.SILICA to 2_200.0,
                    ResourceType.TITANIUM to 2_500.0,
                    ResourceType.CRYO_ICE to 2_200.0
                ),
            ProjectId.DYSON_SAIL to
                mapOf(
                    ResourceType.ALLOYS to 28_000.0,
                    ResourceType.COMPONENTS to 7_000.0,
                    ResourceType.HULLS to 1_800.0,
                    ResourceType.SILICA to 6_000.0,
                    ResourceType.HELIUM3 to 2_200.0,
                    ResourceType.TITANIUM to 2_500.0,
                    ResourceType.CRYO_ICE to 2_200.0
                ),
            ProjectId.DYSON_COOLING to
                mapOf(
                    ResourceType.ALLOYS to 30_000.0,
                    ResourceType.COMPONENTS to 7_500.0,
                    ResourceType.HULLS to 2_000.0,
                    ResourceType.CRYO_ICE to 6_000.0,
                    ResourceType.HELIUM3 to 2_200.0,
                    ResourceType.SILICA to 2_200.0,
                    ResourceType.TITANIUM to 2_500.0
                ),
            ProjectId.DYSON_STATION to
                mapOf(
                    ResourceType.ALLOYS to 32_000.0,
                    ResourceType.COMPONENTS to 10_000.0,
                    ResourceType.HULLS to 3_200.0,
                    ResourceType.HELIUM3 to 3_000.0,
                    ResourceType.SILICA to 3_000.0,
                    ResourceType.TITANIUM to 3_500.0,
                    ResourceType.CRYO_ICE to 3_000.0
                ),
            ProjectId.DYSON_CORE to
                mapOf(
                    ResourceType.ALLOYS to 45_000.0,
                    ResourceType.COMPONENTS to 16_000.0,
                    ResourceType.HULLS to 5_000.0,
                    ResourceType.HELIUM3 to 4_500.0,
                    ResourceType.SILICA to 4_500.0,
                    ResourceType.TITANIUM to 4_500.0,
                    ResourceType.CRYO_ICE to 4_500.0
                )
        )

    private val extractors =
        setOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.SILICA_SIFTER,
            ModuleType.TITANIUM_MINER,
            ModuleType.ICE_DRILL
        )

    private val factories =
        setOf(
            ModuleType.FUEL_REFINERY,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD
        )

    internal val projects: List<ProjectDefinition> =
        listOf(
            ProjectDefinition(
                id = ProjectId.DYSON_STATION_DEPLOY,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries =
                    listOf(
                        mapOf(ResourceType.ALLOYS to 8_000.0, ResourceType.COMPONENTS to 3_000.0),
                        mapOf(ResourceType.HULLS to 1_200.0, ResourceType.FUEL to 10_000.0)
                    ),
                after = listOf(ProjectId.SUPERCONDUCTION)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_RING,
                district = DistrictId.BELT_WORKS,
                deliveries = listOf(partCosts.getValue(ProjectId.DYSON_RING)),
                after = listOf(ProjectId.DYSON_STATION_DEPLOY)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_COLLECTOR,
                district = DistrictId.MOON_WORKS,
                deliveries = listOf(partCosts.getValue(ProjectId.DYSON_COLLECTOR)),
                after = listOf(ProjectId.DYSON_RING)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_SAIL,
                district = DistrictId.MARS_CANYON,
                deliveries = listOf(partCosts.getValue(ProjectId.DYSON_SAIL)),
                after = listOf(ProjectId.DYSON_RING)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_COOLING,
                district = DistrictId.EUROPA_RIDGE,
                deliveries = listOf(partCosts.getValue(ProjectId.DYSON_COOLING)),
                after = listOf(ProjectId.DYSON_RING)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_STATION,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries = listOf(partCosts.getValue(ProjectId.DYSON_STATION)),
                after = around
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_CORE,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries = listOf(partCosts.getValue(ProjectId.DYSON_CORE)),
                after = listOf(ProjectId.DYSON_STATION)
            )
        )

    fun buildDurationSec(part: ProjectId): Double =
        buildDurations[part] ?: buildDurations.getValue(ProjectId.DYSON_RING)

    fun partCost(part: ProjectId): Map<ResourceType, Double> = partCosts[part] ?: emptyMap()

    /** The parts that are already deployed at the Sun. */
    fun built(state: GameState): Set<ProjectId> = parts.filter { state.journey.isDone(it) }.toSet()

    fun isOn(state: GameState): Boolean = state.journey.isDone(ProjectId.DYSON_CORE)

    /** Power generation multiplier across every world (Power Collector +35%, Sphere Core +100%). */
    fun powerFactor(state: GameState): Double =
        1.0 +
            (if (state.journey.isDone(ProjectId.DYSON_COLLECTOR)) POWER_COLLECTOR_BONUS else 0.0) +
            (if (state.journey.isDone(ProjectId.DYSON_CORE)) CORE_POWER_BONUS else 0.0)

    /** Power demand multiplier across every world (Cooling Ring -25%). */
    fun powerDemandFactor(state: GameState): Double =
        if (state.journey.isDone(ProjectId.DYSON_COOLING)) 1.0 - DEMAND_COOLING_REDUCTION else 1.0

    /** Mining & extraction output multiplier (Foundation Ring +25%, Sphere Core +25%). */
    fun miningFactor(state: GameState): Double {
        val ring = if (state.journey.isDone(ProjectId.DYSON_RING)) 1.0 + MINING_RING_BONUS else 1.0
        val core = if (state.journey.isDone(ProjectId.DYSON_CORE)) 1.0 + CORE_OUTPUT_BONUS else 1.0
        return ring * core
    }

    /** Smelting & crafting output multiplier (Mirror Sail +25%, Sphere Core +25%). */
    fun craftingFactor(state: GameState): Double {
        val sail = if (state.journey.isDone(ProjectId.DYSON_SAIL)) 1.0 + CRAFTING_SAIL_BONUS else 1.0
        val core = if (state.journey.isDone(ProjectId.DYSON_CORE)) 1.0 + CORE_OUTPUT_BONUS else 1.0
        return sail * core
    }

    /** Production multiplier for a specific building type on any world. */
    fun productionFactor(
        state: GameState,
        type: ModuleType?
    ): Double =
        when (type) {
            in extractors -> miningFactor(state)
            in factories -> craftingFactor(state)
            else -> 1.0
        }

    /** Cargo ship speed multiplier (Control Station +40%). */
    fun shippingSpeedFactor(state: GameState): Double =
        if (state.journey.isDone(ProjectId.DYSON_STATION)) 1.0 + SHIPPING_STATION_BONUS else 1.0

    /** Cargo ship capacity multiplier (Control Station +40%). */
    fun shippingCapacityFactor(state: GameState): Double =
        if (state.journey.isDone(ProjectId.DYSON_STATION)) 1.0 + SHIPPING_STATION_BONUS else 1.0
}
