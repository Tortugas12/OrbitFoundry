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
    val silo: SiloState = SiloState()
) {
    fun stock(resource: ResourceType): Double = stockpiles[resource] ?: 0.0

    fun isPadOpen(index: Int): Boolean = Districts.districtOf(id, index)?.let { it in openDistricts } == true

    fun builtPads(): List<Pad> = pads.filter { it.activeType != null }

    fun freePads(): List<Pad> = pads.filter { it.activeType == null && isPadOpen(it.index) }
}

@Serializable
sealed interface RouteDestination {
    @Serializable
    data class BodyTarget(val bodyId: BodyId) : RouteDestination
}

@Serializable
data class CargoRoute(
    val id: String,
    val sourceBody: BodyId,
    val destination: RouteDestination,
    val resource: ResourceType,
    val batchSize: Double,
    val enabled: Boolean = true,
    val cooldownRemainingSec: Double = 0.0,
    val holding: Boolean = false
)

@Serializable
data class ShuttleInFlight(
    val id: String,
    val routeId: String,
    val sourceBody: BodyId,
    val destination: RouteDestination,
    val resource: ResourceType,
    val amount: Double,
    val totalDurationSec: Double,
    val remainingSec: Double
)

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
    val routes: List<CargoRoute> = emptyList(),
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
    val routes: List<CargoRoute> = emptyList(),
    val shuttles: List<ShuttleInFlight> = emptyList(),
    val nextRouteSeq: Long = 1L,
    val nextShuttleSeq: Long = 1L,
    val settings: SettingsState = SettingsState(),
    val overdrive: OverdriveState = OverdriveState(),
    val supply: SupplyState = SupplyState(),
    val journey: JourneyState = JourneyState(),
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
