package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

@Serializable
data class Pad(
    val index: Int,
    val moduleType: ModuleType? = null,
    val level: Int = 0,
    val investedCost: Map<ResourceType, Double> = emptyMap(),
    val version: EvolutionOption? = null,
    val specialty: EvolutionOption? = null,
    /** While above zero the building is being changed and stands still. */
    val refitSec: Double = 0.0
) {
    /** The building standing here, or null for an empty pad. */
    val activeType: ModuleType?
        get() = moduleType.takeIf { level > 0 }

    val isRefitting: Boolean
        get() = refitSec > 0.0

    fun choice(tier: EvolutionTier): EvolutionOption? = if (tier == EvolutionTier.VERSION) version else specialty

    fun withChoice(
        tier: EvolutionTier,
        option: EvolutionOption
    ): Pad = if (tier == EvolutionTier.VERSION) copy(version = option) else copy(specialty = option)
}

@Serializable
data class BodyState(
    val id: BodyId,
    val unlocked: Boolean,
    val openDistricts: Set<DistrictId>,
    /** Every pad of the planet, also those in districts that are still closed. */
    val pads: List<Pad>,
    val stockpiles: Map<ResourceType, Double>,
    val silo: SiloState = SiloState(),
    /** What the batteries hold, in power for one second. */
    val charge: Double = 0.0,
    /** When the crew first set foot here. The first morning begins with it. */
    val landedAtSec: Double = 0.0,
    /** The rocks of the Belt somebody has dug in, by pad. All others are new. */
    val rocks: Map<Int, Rock> = emptyMap()
) {
    fun stock(resource: ResourceType): Double = stockpiles[resource] ?: 0.0

    fun isPadOpen(index: Int): Boolean = Districts.districtOf(id, index)?.let { it in openDistricts } == true

    fun builtPads(): List<Pad> = pads.filter { it.activeType != null }

    fun freePads(): List<Pad> = pads.filter { it.activeType == null && isPadOpen(it.index) }
}

/** One Launch Pad's supply mission (multi-trip until all requested supplies are delivered). */
@Serializable
data class PadShipment(
    val bodyId: BodyId,
    val padIndex: Int,
    val target: BodyId,
    /** Total requested amounts for the entire mission (may span multiple round trips). */
    val manifest: Map<ResourceType, Double>,
    /** Total amounts already delivered to [target] during this mission. */
    val delivered: Map<ResourceType, Double> = emptyMap(),
    /** Target load for the current docked ship trip. */
    val tripTarget: Map<ResourceType, Double> = emptyMap(),
    /** Cargo already loaded aboard the docked ship. */
    val loaded: Map<ResourceType, Double> = emptyMap(),
    /** Launch fuel already loaded aboard the docked ship. */
    val fuelLoaded: Double = 0.0,
    val isPaused: Boolean = false,
    /** True when cancelled mid-flight; completes and clears once the ship returns home. */
    val isCancelling: Boolean = false,
    /** True when this mission ships materials to the Solar Construction Station instead of a planet. */
    val toDysonStation: Boolean = false
) {
    val targetTotal: Double
        get() = manifest.values.sum()

    val deliveredTotal: Double
        get() = delivered.values.sum()

    val tripTargetTotal: Double
        get() = (if (tripTarget.isNotEmpty()) tripTarget else manifest).values.sum()

    val loadedTotal: Double
        get() = loaded.values.sum()
}

@Serializable
data class ShippingState(
    val shipments: List<PadShipment> = emptyList()
)

@Serializable
data class ShuttleInFlight(
    val id: String,
    val source: BodyId,
    val target: BodyId,
    /** Cargo aboard the ship by resource (empty when [isReturning] is true). */
    val cargo: Map<ResourceType, Double> = emptyMap(),
    val totalSec: Double,
    /** 0 for a ship that waits for room or storm to clear. */
    val remainingSec: Double,
    /** Launch Pad index on [source] that owns this ship, if known. */
    val padIndex: Int? = null,
    /** True while flying back empty from [target] to its home Launch Pad on [source]. */
    val isReturning: Boolean = false,
    /** True while docked on [target]'s built-in Landing Pad unloading cargo via conveyor. */
    val isUnloading: Boolean = false,
    /** Cargo total when this ship launched, used for X/Y unloading progress. */
    val initialCargoTotal: Double = 0.0,
    /** Simulation timestamp when the current outbound or return leg departed. */
    val departedAtSec: Double = 0.0,
    /** Legacy single-resource fields kept optional for backwards-compatible v3 save decoding. */
    val resource: ResourceType? = null,
    val amount: Double = 0.0,
    /** True when bound for or unloading at the Solar Construction Station. */
    val toDysonStation: Boolean = false
) {
    val effectiveCargo: Map<ResourceType, Double>
        get() =
            if (isReturning) {
                emptyMap()
            } else if (cargo.isNotEmpty()) {
                cargo
            } else if (resource != null && amount > 0.0) {
                mapOf(resource to amount)
            } else {
                emptyMap()
            }

    val totalCargo: Double
        get() = effectiveCargo.values.sum()

    val unloadTotal: Double
        get() = if (initialCargoTotal > 0.0) initialCargoTotal else totalCargo

    val primaryResource: ResourceType
        get() = effectiveCargo.maxByOrNull { it.value }?.key ?: resource ?: ResourceType.ALLOYS
}

@Serializable
data class SettingsState(
    val themeId: ThemeId = ThemeId.DEEP_SPACE_INDIGO,
    val numberFormatMode: NumberFormatMode = NumberFormatMode.SHORT_SUFFIX,
    val sfxMuted: Boolean = false,
    val hapticsMuted: Boolean = false,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT,
    val displaySize: DisplaySize = DisplaySize.MEDIUM,
    /** Off keeps the crew quiet. What they say still goes into the log. */
    val crewSpeaks: Boolean = true,
    val lossWarning: LossWarning = LossWarning.TINY
)

@Serializable
data class AchievementFlags(
    val unlockedIds: Set<String> = emptySet()
)

/** A universe the player has left. It stands still until they come back. */
@Serializable
data class ParkedUniverse(
    val simTimeSec: Double,
    val bodies: Map<BodyId, BodyState>,
    val shipping: ShippingState = ShippingState(),
    val shuttles: List<ShuttleInFlight> = emptyList()
)

@Serializable
data class GameState(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val saveId: String = DEFAULT_SAVE_ID,
    val difficulty: Difficulty = Difficulty.RELAXED,
    val rngState: Long = DEFAULT_SEED,
    val lastSavedEpochSec: Long = 0L,
    val simTimeSec: Double = 0.0,
    val totalTicksSimulated: Long = 0L,
    val knowledge: Set<TechId> = emptySet(),
    val universe: UniverseId = UniverseId.HOME,
    val parkedUniverses: Map<UniverseId, ParkedUniverse> = emptyMap(),
    val bodies: Map<BodyId, BodyState>,
    val shipping: ShippingState = ShippingState(),
    val shuttles: List<ShuttleInFlight> = emptyList(),
    val nextShuttleSeq: Long = 1L,
    val settings: SettingsState = SettingsState(),
    val overdrive: OverdriveState = OverdriveState(),
    val supply: SupplyState = SupplyState(),
    val journey: JourneyState = JourneyState(),
    val dysonStation: DysonStationState = DysonStationState(),
    val crew: CrewLog = CrewLog(),
    val achievements: AchievementFlags = AchievementFlags()
) {
    fun body(id: BodyId): BodyState = bodies.getValue(id)

    fun withBody(body: BodyState): GameState = copy(bodies = bodies + (body.id to body))

    companion object {
        const val CURRENT_SCHEMA_VERSION = 3
        const val DEFAULT_SAVE_ID = "main"
        const val DEFAULT_SEED = 20261230L
    }
}
