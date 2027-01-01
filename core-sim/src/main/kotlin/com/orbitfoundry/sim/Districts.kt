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
    MARS_PORT(BodyId.MARS),
    BELT_NEAR_ROCKS(BodyId.BELT),
    BELT_WORKS(BodyId.BELT),
    BELT_FAR_ROCKS(BodyId.BELT),
    BELT_DOCK(BodyId.BELT),
    EUROPA_ICE_FIELD(BodyId.EUROPA),
    EUROPA_RIDGE(BodyId.EUROPA),
    EUROPA_RIFT(BodyId.EUROPA),
    EUROPA_HARBOR(BodyId.EUROPA)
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
    val windShare: Double = 0.0,
    /** Every pad sits on a rock of its own, see [Deposits]. */
    val hasRocks: Boolean = false,
    /** The ice below takes heat away, see [Ice]. */
    val standsOnIce: Boolean = false
)

object Districts {
    const val FIT_BONUS = 0.25

    private val industry =
        setOf(
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD,
            ModuleType.ROBOT_HUB,
            ModuleType.RECLAIMER,
            ModuleType.SUPERCONDUCTOR
        )
    private val power = setOf(ModuleType.SOLAR_ARRAY, ModuleType.FUSION_REACTOR, ModuleType.WIND_TURBINE)
    private val mines = setOf(ModuleType.ORE_EXTRACTOR, ModuleType.TITANIUM_MINER)
    private val drills = setOf(ModuleType.ORE_EXTRACTOR, ModuleType.ICE_DRILL)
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
            ),
            DistrictDefinition(
                id = DistrictId.BELT_NEAR_ROCKS,
                padCount = 5,
                fits = mines,
                hasRocks = true
            ),
            DistrictDefinition(
                id = DistrictId.BELT_WORKS,
                padCount = 4,
                fits = industry,
                openCost = mapOf(ResourceType.ALLOYS to 1_500.0, ResourceType.COMPONENTS to 400.0),
                after = DistrictId.BELT_NEAR_ROCKS
            ),
            DistrictDefinition(
                id = DistrictId.BELT_DOCK,
                padCount = 4,
                fits = spaceport + power + ModuleType.RADIATOR_FIN,
                openCost = mapOf(ResourceType.ALLOYS to 7_000.0, ResourceType.TITANIUM to 400.0),
                after = DistrictId.BELT_WORKS
            ),
            DistrictDefinition(
                id = DistrictId.BELT_FAR_ROCKS,
                padCount = 4,
                fits = mines,
                openCost = mapOf(ResourceType.COMPONENTS to 9_000.0, ResourceType.TITANIUM to 1_500.0),
                after = DistrictId.BELT_DOCK,
                hasRocks = true
            ),
            DistrictDefinition(
                id = DistrictId.EUROPA_ICE_FIELD,
                padCount = 5,
                fits = drills,
                standsOnIce = true
            ),
            DistrictDefinition(
                id = DistrictId.EUROPA_RIDGE,
                padCount = 4,
                fits = industry,
                openCost = mapOf(ResourceType.ALLOYS to 2_500.0, ResourceType.COMPONENTS to 700.0),
                after = DistrictId.EUROPA_ICE_FIELD,
                standsOnIce = true
            ),
            DistrictDefinition(
                id = DistrictId.EUROPA_RIFT,
                padCount = 4,
                fits = power + ModuleType.RADIATOR_FIN + ModuleType.ICE_DRILL,
                openCost = mapOf(ResourceType.ALLOYS to 12_000.0, ResourceType.CRYO_ICE to 600.0),
                after = DistrictId.EUROPA_RIDGE
            ),
            DistrictDefinition(
                id = DistrictId.EUROPA_HARBOR,
                padCount = 3,
                fits = spaceport,
                openCost = mapOf(ResourceType.COMPONENTS to 14_000.0, ResourceType.CRYO_ICE to 2_500.0),
                after = DistrictId.EUROPA_RIFT,
                standsOnIce = true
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
    ): Double = strongest(body, padIndex, ModuleType.ROBOT_HUB) { helpOf(body, it) }

    fun helpOf(
        body: BodyState,
        hub: Pad
    ): Double = grown(body, hub, Evolutions.workingDef(hub)?.help ?: 0.0)

    /** How much of its goods a factory still needs next to the best Reclaimer. */
    fun inputMultiplier(
        body: BodyState,
        padIndex: Int
    ): Double = 1.0 - strongest(body, padIndex, ModuleType.RECLAIMER) { savingOf(body, it) }

    /** The share of its goods a factory saves next to this Reclaimer. It grows with the level but never reaches 1. */
    fun savingOf(
        body: BodyState,
        reclaimer: Pad
    ): Double {
        val strength = grown(body, reclaimer, Evolutions.workingDef(reclaimer)?.saves ?: 0.0)
        return strength / (1.0 + strength)
    }

    /** How much of its power a building still needs next to the best Superconductor. */
    fun powerMultiplier(
        body: BodyState,
        padIndex: Int
    ): Double = 1.0 - strongest(body, padIndex, ModuleType.SUPERCONDUCTOR) { powerSavingOf(body, it) }

    /** The share of their power others save next to this Superconductor. Never all of it, as with a Reclaimer. */
    fun powerSavingOf(
        body: BodyState,
        conductor: Pad
    ): Double {
        val strength = grown(body, conductor, Evolutions.workingDef(conductor)?.savesPower ?: 0.0)
        return strength / (1.0 + strength)
    }

    private fun grown(
        body: BodyState,
        pad: Pad,
        first: Double
    ): Double = first * (1.0 + (pad.level - 1) * HELP_STEP) * (1.0 + fitBonus(body, pad.index))

    /** Only factories can be helped along or spared goods, but everything needs power. */
    private fun canUse(
        helper: ModuleType,
        def: ModuleDefinition?
    ): Boolean =
        when {
            def == null || def.type == helper -> false
            helper == ModuleType.SUPERCONDUCTOR -> def.powerDemand > 0.0
            else -> def.outputsPerSec.isNotEmpty()
        }

    /** What the best helper of one kind in reach does for a building. */
    private fun strongest(
        body: BodyState,
        padIndex: Int,
        helper: ModuleType,
        strengthOf: (Pad) -> Double
    ): Double {
        val helpers = body.pads.filter { it.activeType == helper }
        if (helpers.isEmpty()) return 0.0
        if (!canUse(helper, body.pads.getOrNull(padIndex)?.let { Evolutions.workingDef(it) })) return 0.0
        val district = Districts.districtOf(body.id, padIndex)
        return helpers.maxOf { pad ->
            val isNear = Districts.districtOf(body.id, pad.index) == district
            if (isNear || Evolutions.workingDef(pad)?.helpsEverywhere == true) strengthOf(pad) else 0.0
        }
    }

    fun outputMultiplier(
        body: BodyState,
        padIndex: Int
    ): Double = 1.0 + supplyBonus(body, padIndex) + fitBonus(body, padIndex) + helpBonus(body, padIndex)
}
