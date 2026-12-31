package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

/** A part of a planet with its own pads and its own heat. */
@Serializable
enum class DistrictId(val bodyId: BodyId) {
    EARTH_QUARRY(BodyId.EARTH),
    EARTH_FOUNDRY_ROW(BodyId.EARTH),
    EARTH_POWER_RIDGE(BodyId.EARTH),
    EARTH_SPACEPORT(BodyId.EARTH),
    MOON_MARE(BodyId.MOON),
    MOON_WORKS(BodyId.MOON),
    MOON_BRIGHT_RIDGE(BodyId.MOON),
    MARS_DUNES(BodyId.MARS),
    MARS_CANYON(BodyId.MARS),
    MARS_WINDY_RIM(BodyId.MARS),
    MARS_PORT(BodyId.MARS)
}

data class DistrictDefinition(
    val id: DistrictId,
    val padCount: Int,
    /** Buildings that do better here than elsewhere. Anything may be built anywhere. */
    val fits: Set<ModuleType>,
    val openCost: Map<ResourceType, Double> = emptyMap(),
    /** The district that has to be open first. */
    val after: DistrictId? = null,
    /** So high up that the sun never sets. */
    val isAlwaysSunny: Boolean = false,
    /** The wind carries this share of the cooling made here to every other open district. */
    val windShare: Double = 0.0
)

object Districts {
    const val FIT_BONUS = 0.25

    private val industry =
        setOf(
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD,
            ModuleType.ROBOT_HUB
        )
    private val power = setOf(ModuleType.SOLAR_ARRAY, ModuleType.FUSION_REACTOR, ModuleType.WIND_TURBINE)
    private val spaceport = setOf(ModuleType.FUEL_REFINERY, ModuleType.LAUNCH_PAD)

    private val definitions: Map<DistrictId, DistrictDefinition> =
        listOf(
            DistrictDefinition(DistrictId.EARTH_QUARRY, padCount = 4, fits = setOf(ModuleType.ORE_EXTRACTOR)),
            DistrictDefinition(
                id = DistrictId.EARTH_FOUNDRY_ROW,
                padCount = 5,
                fits = industry,
                openCost = mapOf(ResourceType.ALLOYS to 150.0),
                after = DistrictId.EARTH_QUARRY
            ),
            DistrictDefinition(
                id = DistrictId.EARTH_POWER_RIDGE,
                padCount = 4,
                fits = power + ModuleType.RADIATOR_FIN,
                openCost = mapOf(ResourceType.ALLOYS to 1_000.0, ResourceType.COMPONENTS to 300.0),
                after = DistrictId.EARTH_FOUNDRY_ROW,
                windShare = 0.3
            ),
            DistrictDefinition(
                id = DistrictId.EARTH_SPACEPORT,
                padCount = 3,
                fits = spaceport,
                openCost = mapOf(ResourceType.COMPONENTS to 2_500.0, ResourceType.HULLS to 500.0),
                after = DistrictId.EARTH_POWER_RIDGE
            ),
            DistrictDefinition(
                id = DistrictId.MOON_MARE,
                padCount = 4,
                fits = setOf(ModuleType.ORE_EXTRACTOR, ModuleType.HELIUM3_HARVESTER)
            ),
            DistrictDefinition(
                id = DistrictId.MOON_WORKS,
                padCount = 4,
                fits = industry + spaceport + ModuleType.BATTERY_BANK,
                openCost = mapOf(ResourceType.ALLOYS to 300.0),
                after = DistrictId.MOON_MARE
            ),
            DistrictDefinition(
                id = DistrictId.MOON_BRIGHT_RIDGE,
                padCount = 2,
                fits = power,
                openCost = mapOf(ResourceType.ALLOYS to 1_500.0, ResourceType.COMPONENTS to 500.0),
                after = DistrictId.MOON_WORKS,
                isAlwaysSunny = true
            ),
            DistrictDefinition(
                id = DistrictId.MARS_DUNES,
                padCount = 4,
                fits = setOf(ModuleType.ORE_EXTRACTOR, ModuleType.SILICA_SIFTER)
            ),
            DistrictDefinition(
                id = DistrictId.MARS_CANYON,
                padCount = 5,
                fits = industry,
                openCost = mapOf(ResourceType.ALLOYS to 800.0, ResourceType.COMPONENTS to 200.0),
                after = DistrictId.MARS_DUNES
            ),
            DistrictDefinition(
                id = DistrictId.MARS_WINDY_RIM,
                padCount = 3,
                fits = power + ModuleType.RADIATOR_FIN + ModuleType.BATTERY_BANK,
                openCost = mapOf(ResourceType.ALLOYS to 4_000.0, ResourceType.SILICA to 300.0),
                after = DistrictId.MARS_CANYON,
                windShare = 0.3
            ),
            DistrictDefinition(
                id = DistrictId.MARS_PORT,
                padCount = 3,
                fits = spaceport,
                openCost = mapOf(ResourceType.COMPONENTS to 6_000.0, ResourceType.SILICA to 1_000.0),
                after = DistrictId.MARS_WINDY_RIM
            )
        ).associateBy { it.id }

    private val byBody: Map<BodyId, List<DistrictDefinition>> =
        BodyId.entries.associateWith { body -> DistrictId.entries.filter { it.bodyId == body }.map { def(it) } }

    /** Pads are numbered through the whole planet, district after district. */
    private val districtOfPad: Map<BodyId, List<DistrictId>> =
        byBody.mapValues { (_, districts) -> districts.flatMap { def -> List(def.padCount) { def.id } } }

    fun def(id: DistrictId): DistrictDefinition = definitions.getValue(id)

    fun forBody(bodyId: BodyId): List<DistrictDefinition> = byBody.getValue(bodyId)

    fun firstOf(bodyId: BodyId): DistrictId = byBody.getValue(bodyId).first().id

    fun padCount(bodyId: BodyId): Int = districtOfPad.getValue(bodyId).size

    fun districtOf(
        bodyId: BodyId,
        padIndex: Int
    ): DistrictId? = districtOfPad.getValue(bodyId).getOrNull(padIndex)

    fun padIndices(id: DistrictId): List<Int> =
        districtOfPad.getValue(id.bodyId).indices.filter { districtOf(id.bodyId, it) == id }

    fun isFit(
        id: DistrictId,
        type: ModuleType
    ): Boolean = type in def(id).fits

    /** The next district the player can open here, or null once all are open. */
    fun nextToOpen(body: BodyState): DistrictDefinition? =
        forBody(body.id).firstOrNull { it.id !in body.openDistricts && canOpen(body, it.id) }

    fun canOpen(
        body: BodyState,
        id: DistrictId
    ): Boolean {
        val after = def(id).after
        return id !in body.openDistricts && id.bodyId == body.id && (after == null || after in body.openDistricts)
    }

    fun openPads(
        body: BodyState,
        id: DistrictId
    ): List<Pad> = if (id in body.openDistricts) padIndices(id).map { body.pads[it] } else emptyList()
}

/** A neighbour in the same district that makes something [padIndex] uses. */
data class SupplyLink(
    val padIndex: Int,
    val supplierIndex: Int,
    val resource: ResourceType
)

/**
 * Buildings in one district feed each other. Links and fit only ever raise output. They never raise what a building
 * uses, because a better neighbour could then starve the rest of the chain.
 */
object DistrictLinks {
    const val SUPPLY_BONUS = 0.15
    private const val HELP_STEP = 0.07

    fun linksFor(
        body: BodyState,
        padIndex: Int
    ): List<SupplyLink> {
        val def = body.pads.getOrNull(padIndex)?.let { Evolutions.workingDef(it) }
        val district = Districts.districtOf(body.id, padIndex)
        if (def == null || district == null) return emptyList()
        val inputs = def.inputsPerSec.keys
        if (inputs.isEmpty()) return emptyList()
        return Districts.padIndices(district).filter { it != padIndex }.flatMap { neighbor ->
            val made = Evolutions.workingDef(body.pads[neighbor])?.outputsPerSec?.keys.orEmpty()
            inputs.filter { it in made }.map { SupplyLink(padIndex, neighbor, it) }
        }
    }

    /** Counts once per input, so a second extractor adds ore but no second bonus. */
    fun supplyBonus(
        body: BodyState,
        padIndex: Int
    ): Double {
        val inputsFed = linksFor(body, padIndex).distinctBy { it.resource }.size
        return inputsFed * SUPPLY_BONUS * Catalog.bodyDef(body.id).supplyLinkMultiplier
    }

    fun fitBonus(
        body: BodyState,
        padIndex: Int
    ): Double {
        val type = body.pads.getOrNull(padIndex)?.activeType
        val district = Districts.districtOf(body.id, padIndex)
        val fits = type != null && district != null && Districts.isFit(district, type)
        return if (fits) Districts.FIT_BONUS else 0.0
    }

    /** What the best Robot Hub adds to a factory. Hubs don't help each other, and two don't add up. */
    fun helpBonus(
        body: BodyState,
        padIndex: Int
    ): Double {
        val isFactory = body.pads.getOrNull(padIndex)?.let { Evolutions.workingDef(it) }?.outputsPerSec?.isNotEmpty()
        if (isFactory != true) return 0.0
        val district = Districts.districtOf(body.id, padIndex)
        return body.pads.maxOf { hub ->
            val def = if (hub.activeType == ModuleType.ROBOT_HUB) Evolutions.workingDef(hub) else null
            val reaches = def != null && (def.helpsEverywhere || Districts.districtOf(body.id, hub.index) == district)
            if (reaches) helpOf(body, hub) else 0.0
        }
    }

    fun helpOf(
        body: BodyState,
        hub: Pad
    ): Double {
        val help = Evolutions.workingDef(hub)?.help ?: 0.0
        return help * (1.0 + (hub.level - 1) * HELP_STEP) * (1.0 + fitBonus(body, hub.index))
    }

    fun outputMultiplier(
        body: BodyState,
        padIndex: Int
    ): Double = 1.0 + supplyBonus(body, padIndex) + fitBonus(body, padIndex) + helpBonus(body, padIndex)
}
