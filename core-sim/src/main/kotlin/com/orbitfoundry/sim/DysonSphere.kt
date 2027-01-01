package com.orbitfoundry.sim

/**
 * The last great work in the home solar system. Every world builds the part that is made of its own material and sends
 * it to the Sun. From there each part gives more power to every world.
 */
object DysonSphere {
    /** What one part adds to all the power that any world makes. */
    const val POWER_PER_PART = 0.1

    private val around =
        listOf(ProjectId.DYSON_COLLECTOR, ProjectId.DYSON_SAIL, ProjectId.DYSON_COOLING)

    /** In the order of the enum. With the last one the sphere is switched on. */
    val parts: List<ProjectId> =
        listOf(ProjectId.DYSON_RING) + around + ProjectId.DYSON_STATION + ProjectId.DYSON_CORE

    internal val projects: List<ProjectDefinition> =
        listOf(
            ProjectDefinition(
                id = ProjectId.DYSON_RING,
                district = DistrictId.BELT_WORKS,
                deliveries =
                    listOf(
                        mapOf(ResourceType.TITANIUM to 6_000.0),
                        mapOf(ResourceType.ALLOYS to 30_000.0, ResourceType.COMPONENTS to 8_000.0),
                        mapOf(ResourceType.HULLS to 1_200.0)
                    ),
                after = listOf(ProjectId.SUPERCONDUCTION)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_COLLECTOR,
                district = DistrictId.MOON_WORKS,
                deliveries =
                    listOf(
                        mapOf(ResourceType.HELIUM3 to 6_000.0),
                        mapOf(ResourceType.ALLOYS to 30_000.0, ResourceType.COMPONENTS to 8_000.0),
                        mapOf(ResourceType.HULLS to 2_000.0)
                    ),
                after = listOf(ProjectId.DYSON_RING)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_SAIL,
                district = DistrictId.MARS_CANYON,
                deliveries =
                    listOf(
                        mapOf(ResourceType.SILICA to 6_000.0),
                        mapOf(ResourceType.ALLOYS to 30_000.0, ResourceType.COMPONENTS to 8_000.0),
                        mapOf(ResourceType.HULLS to 2_000.0)
                    ),
                after = listOf(ProjectId.DYSON_RING)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_COOLING,
                district = DistrictId.EUROPA_RIDGE,
                deliveries =
                    listOf(
                        mapOf(ResourceType.CRYO_ICE to 6_000.0),
                        mapOf(ResourceType.ALLOYS to 30_000.0, ResourceType.COMPONENTS to 8_000.0),
                        mapOf(ResourceType.HULLS to 2_000.0)
                    ),
                after = listOf(ProjectId.DYSON_RING)
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_STATION,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries =
                    listOf(
                        mapOf(ResourceType.COMPONENTS to 50_000.0),
                        mapOf(ResourceType.HULLS to 22_000.0),
                        mapOf(ResourceType.FUEL to 65_000.0)
                    ),
                after = around
            ),
            ProjectDefinition(
                id = ProjectId.DYSON_CORE,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries =
                    listOf(
                        mapOf(ResourceType.HELIUM3 to 6_000.0, ResourceType.SILICA to 6_000.0),
                        mapOf(ResourceType.TITANIUM to 6_000.0, ResourceType.CRYO_ICE to 6_000.0),
                        mapOf(ResourceType.ALLOYS to 100_000.0, ResourceType.COMPONENTS to 50_000.0),
                        mapOf(ResourceType.HULLS to 30_000.0)
                    ),
                after = listOf(ProjectId.DYSON_STATION)
            )
        )

    /** The parts that are already at the Sun. */
    fun built(state: GameState): Set<ProjectId> = parts.filter { state.journey.isDone(it) }.toSet()

    fun isOn(state: GameState): Boolean = state.journey.isDone(ProjectId.DYSON_CORE)

    /** Goes for every building that makes power, on every world. */
    fun powerFactor(state: GameState): Double = 1.0 + POWER_PER_PART * parts.count { state.journey.isDone(it) }
}
