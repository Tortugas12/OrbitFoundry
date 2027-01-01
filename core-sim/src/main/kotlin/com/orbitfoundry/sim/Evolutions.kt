package com.orbitfoundry.sim

import kotlinx.serialization.Serializable
import kotlin.math.ceil

/** The two moments at which a building offers a choice. */
enum class EvolutionTier(val level: Int) {
    VERSION(level = 5),
    SPECIALTY(level = 10)
}

/** For factories the first version runs hot on little power, and the second runs cool on a lot of it. */
@Serializable
enum class EvolutionOption {
    FIRST,
    SECOND
}

/** Something a building does for the whole game instead of for its own numbers. Of the first and last, two don't add up. */
enum class EvolutionPerk {
    CHEAPER_PROJECTS,

    /** The first lets a push reach every district, and each further one makes it last longer. */
    OVERDRIVE_EVERYWHERE,
    BIGGER_SUPPLIES
}

/** What a choice does to a building. Every number multiplies, 1 leaves things as they are. */
data class Evolution(
    val output: Double = 1.0,
    val input: Double = 1.0,
    val power: Double = 1.0,
    val heat: Double = 1.0,
    /** Made on the side, on top of the usual product. */
    val extraOutputs: Map<ResourceType, Double> = emptyMap(),
    val extraPower: Double = 0.0,
    /** On top of [output], for something that cools on the side. */
    val cooling: Double = 1.0,
    val helpsEverywhere: Boolean = false,
    /** This share of its cooling also reaches every other open district. */
    val sharedCooling: Double = 0.0,
    val launchFuel: Double = 1.0,
    val launchTime: Double = 1.0,
    val perk: EvolutionPerk? = null
)

object Evolutions {
    /** A building that changes its mind stands still this long. */
    const val REFIT_SEC = 600.0
    private const val FEE_SHARE = 0.25

    private val lowPower = Evolution(output = 1.2, power = 0.5, heat = 1.6)
    private val lowHeat = Evolution(output = 1.2, power = 1.6, heat = 0.3)
    private val more = Evolution(output = 1.5, input = 1.8, power = 1.3)
    private val thrifty = Evolution(input = 0.5)
    private val deeper = Evolution(output = 1.5, power = 1.3, heat = 2.0)

    private val powerVersions = Evolution(output = 1.5, heat = 6.0) to Evolution(output = 1.1, heat = 0.0)
    private val powerSpecialties =
        Evolution(output = 1.2) to Evolution(perk = EvolutionPerk.OVERDRIVE_EVERYWHERE)

    private val versions: Map<ModuleType, Pair<Evolution, Evolution>> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to (lowPower to lowHeat),
            ModuleType.ALLOY_SMELTER to (lowPower to lowHeat),
            ModuleType.COMPONENT_FAB to (lowPower to lowHeat),
            ModuleType.HULL_SHIPYARD to (lowPower to lowHeat),
            ModuleType.FUEL_REFINERY to (lowPower to lowHeat),
            ModuleType.SOLAR_ARRAY to powerVersions,
            ModuleType.FUSION_REACTOR to powerVersions,
            ModuleType.HELIUM3_HARVESTER to (lowPower to lowHeat),
            ModuleType.BATTERY_BANK to (Evolution(output = 1.7, heat = 4.0) to Evolution(output = 1.3, heat = 0.0)),
            ModuleType.LAUNCH_PAD to
                (Evolution(output = 1.3, launchFuel = 1.2) to Evolution(output = 1.1, power = 4.0, launchFuel = 0.0)),
            ModuleType.RADIATOR_FIN to (Evolution(output = 1.2, power = 0.0) to Evolution(output = 1.7, power = 7.0)),
            ModuleType.SILICA_SIFTER to (lowPower to lowHeat),
            ModuleType.WIND_TURBINE to
                (Evolution(output = 1.4, heat = 2.0, cooling = 0.4) to Evolution(output = 1.1, cooling = 2.0)),
            ModuleType.ROBOT_HUB to (lowPower to lowHeat),
            ModuleType.TITANIUM_MINER to (lowPower to lowHeat),
            ModuleType.RECLAIMER to (lowPower to lowHeat),
            ModuleType.ICE_DRILL to (lowPower to lowHeat),
            ModuleType.SUPERCONDUCTOR to (lowPower to lowHeat)
        )

    private val helperSpecialties =
        Evolution(output = 1.5, power = 1.3) to Evolution(output = 0.6, helpsEverywhere = true)

    private val specialties: Map<ModuleType, Pair<Evolution, Evolution>> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to
                (deeper to Evolution(output = 0.75, extraOutputs = mapOf(ResourceType.ALLOYS to 0.5))),
            ModuleType.ALLOY_SMELTER to (more to thrifty),
            ModuleType.COMPONENT_FAB to (more to thrifty),
            ModuleType.HULL_SHIPYARD to (more to Evolution(output = 0.7, perk = EvolutionPerk.CHEAPER_PROJECTS)),
            ModuleType.FUEL_REFINERY to
                (Evolution(output = 1.6, power = 1.3) to Evolution(output = 0.4, extraPower = 14.0)),
            ModuleType.SOLAR_ARRAY to powerSpecialties,
            ModuleType.FUSION_REACTOR to powerSpecialties,
            ModuleType.HELIUM3_HARVESTER to
                (deeper to Evolution(output = 0.75, extraOutputs = mapOf(ResourceType.ORE to 2.0))),
            ModuleType.BATTERY_BANK to (Evolution(output = 1.6) to Evolution(extraPower = 4.0)),
            ModuleType.LAUNCH_PAD to
                (Evolution(output = 2.0, launchTime = 1.5) to Evolution(output = 0.8, launchTime = 0.5)),
            ModuleType.RADIATOR_FIN to (Evolution(output = 1.4) to Evolution(output = 0.75, sharedCooling = 0.4)),
            ModuleType.SILICA_SIFTER to
                (deeper to Evolution(output = 0.75, extraOutputs = mapOf(ResourceType.ORE to 2.0))),
            ModuleType.WIND_TURBINE to
                (Evolution(output = 1.25) to Evolution(output = 0.8, cooling = 2.5, sharedCooling = 0.3)),
            ModuleType.ROBOT_HUB to helperSpecialties,
            ModuleType.TITANIUM_MINER to
                (deeper to Evolution(output = 0.75, extraOutputs = mapOf(ResourceType.ORE to 2.0))),
            ModuleType.RECLAIMER to helperSpecialties,
            ModuleType.ICE_DRILL to
                (deeper to Evolution(output = 0.75, extraOutputs = mapOf(ResourceType.FUEL to 0.5))),
            ModuleType.SUPERCONDUCTOR to helperSpecialties
        )

    private data class Key(
        val type: ModuleType,
        val version: EvolutionOption?,
        val specialty: EvolutionOption?
    )

    /** Worked out once, because the simulation asks for these many times each tick. */
    private val evolved: Map<Key, ModuleDefinition> =
        buildMap {
            val options = EvolutionOption.entries + null
            for (type in ModuleType.entries) {
                for (version in options) {
                    for (specialty in options) {
                        val plain = Catalog.moduleDef(type)
                        val once = of(type, EvolutionTier.VERSION, version)?.let { apply(plain, it) } ?: plain
                        val twice = of(type, EvolutionTier.SPECIALTY, specialty)?.let { apply(once, it) } ?: once
                        put(Key(type, version, specialty), twice)
                    }
                }
            }
        }

    fun of(
        type: ModuleType,
        tier: EvolutionTier,
        option: EvolutionOption?
    ): Evolution? {
        val pair = (if (tier == EvolutionTier.VERSION) versions else specialties)[type]
        return when (option) {
            EvolutionOption.FIRST -> pair?.first
            EvolutionOption.SECOND -> pair?.second
            null -> null
        }
    }

    /** The numbers of the building on this pad, or null while nothing works there. */
    fun workingDef(pad: Pad): ModuleDefinition? {
        val type = pad.activeType
        return if (type == null || pad.isRefitting) null else evolved.getValue(Key(type, pad.version, pad.specialty))
    }

    /** Whether this building can choose now. A choice that waits never holds anything up. */
    fun isOpen(
        state: GameState,
        pad: Pad,
        tier: EvolutionTier
    ): Boolean {
        val type = pad.activeType
        val exists = type != null && of(type, tier, EvolutionOption.FIRST) != null
        val isKnown =
            type != ModuleType.ORE_EXTRACTOR ||
                tier != EvolutionTier.VERSION ||
                state.journey.isDone(ProjectId.BETTER_DRILLING)
        return exists && isKnown && pad.level >= tier.level
    }

    /** The first choice this building still has open. */
    fun openChoice(
        state: GameState,
        pad: Pad
    ): EvolutionTier? = EvolutionTier.entries.firstOrNull { isOpen(state, pad, it) && pad.choice(it) == null }

    /**
     * The same at every level. If it grew with the building, tearing it down and choosing early would be a way around
     * it. It is never given back.
     */
    fun fee(
        type: ModuleType,
        tier: EvolutionTier
    ): Map<ResourceType, Double> = feeFrom(tier) { Catalog.moduleCostForLevel(type, it) }

    internal fun feeFrom(
        tier: EvolutionTier,
        costForLevel: (Int) -> Map<ResourceType, Double>
    ): Map<ResourceType, Double> {
        val spent =
            (1..tier.level).fold(emptyMap<ResourceType, Double>()) { sum, level ->
                ActionProcessor.addMaps(sum, costForLevel(level))
            }
        return spent.mapValues { (_, amount) -> ceil(amount * FEE_SHARE) }
    }

    fun hasPerk(
        body: BodyState,
        perk: EvolutionPerk
    ): Boolean = CommonSilo.hasPerk(body.silo, perk) || countPerk(body, perk) > 0

    /** How many buildings have it. */
    fun countPerk(
        body: BodyState,
        perk: EvolutionPerk
    ): Int =
        body.pads.count { pad ->
            val type = pad.activeType
            type != null && !pad.isRefitting && EvolutionTier.entries.any { of(type, it, pad.choice(it))?.perk == perk }
        }

    fun choose(
        state: GameState,
        event: SimInputEvent.ChooseEvolution,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val body = state.body(event.bodyId)
        val pad = body.pads.getOrNull(event.padIndex)
        val type = pad?.activeType
        val rejection =
            when {
                pad == null -> RejectionReason.INVALID_PAD
                type == null -> RejectionReason.PAD_EMPTY
                !isOpen(state, pad, event.tier) || pad.choice(event.tier) == event.option ->
                    RejectionReason.CHOICE_NOT_OPEN
                !ActionProcessor.canAfford(body.stockpiles, fee(type, event.tier)) ->
                    RejectionReason.INSUFFICIENT_RESOURCES
                else -> null
            }
        if (rejection != null || pad == null || type == null) {
            events.add(SimEmittedEvent.ActionRejected(rejection ?: RejectionReason.INVALID_PAD))
            return state
        }
        val chosen = pad.withChoice(event.tier, event.option)
        val placed = if (pad.choice(event.tier) == null) chosen else chosen.copy(refitSec = REFIT_SEC)
        events.add(SimEmittedEvent.EvolutionChosen(body.id, pad.index, type, event.tier, event.option))
        return state.withBody(
            body.copy(
                pads = body.pads.map { if (it.index == pad.index) placed else it },
                stockpiles = ActionProcessor.subtractCost(body.stockpiles, fee(type, event.tier))
            )
        )
    }

    /** Runs after production, so ten one-minute ticks and six hundred one-second ticks close a building equally long. */
    fun advanceRefits(
        body: BodyState,
        deltaSec: Double
    ): BodyState {
        if (!body.silo.isRefitting && body.pads.none { it.isRefitting }) return body
        return body.copy(
            silo = body.silo.copy(refitSec = (body.silo.refitSec - deltaSec).coerceAtLeast(0.0)),
            pads = body.pads.map { it.copy(refitSec = (it.refitSec - deltaSec).coerceAtLeast(0.0)) }
        )
    }

    private fun apply(
        def: ModuleDefinition,
        evolution: Evolution
    ): ModuleDefinition {
        val made = def.outputsPerSec.mapValues { (_, rate) -> rate * evolution.output }
        return def.copy(
            powerProduced = def.powerProduced * evolution.output + evolution.extraPower,
            powerDemand = def.powerDemand * evolution.power,
            heatGenerated = def.heatGenerated * evolution.heat,
            coolingProvided = def.coolingProvided * evolution.output * evolution.cooling,
            sharedCooling = def.sharedCooling + evolution.sharedCooling,
            inputsPerSec = def.inputsPerSec.mapValues { (_, rate) -> rate * evolution.input },
            outputsPerSec = ActionProcessor.addMaps(made, evolution.extraOutputs),
            storage = def.storage * evolution.output,
            cargo = def.cargo * evolution.output,
            launchFuel = def.launchFuel * evolution.launchFuel,
            launchSec = def.launchSec * evolution.launchTime,
            help = def.help * evolution.output,
            saves = def.saves * evolution.output,
            savesPower = def.savesPower * evolution.output,
            helpsEverywhere = def.helpsEverywhere || evolution.helpsEverywhere
        )
    }
}
