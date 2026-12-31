package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

@Serializable
data class Pad(
    val index: Int,
    val moduleType: ModuleType? = null,
    val level: Int = 0,
    val investedCost: Map<ResourceType, Double> = emptyMap()
) {
    /** The building standing here, or null for an empty pad. */
    val activeType: ModuleType?
        get() = moduleType.takeIf { level > 0 }
}

@Serializable
data class BodyState(
    val id: BodyId,
    val unlocked: Boolean,
    val openDistricts: Set<DistrictId>,
    /** Every pad of the planet, also those in districts that are still closed. */
    val pads: List<Pad>,
    val stockpiles: Map<ResourceType, Double>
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
    val hapticsMuted: Boolean = false
)

@Serializable
data class OverdriveState(
    val activeRemainingSec: Double = 0.0,
    val cooldownRemainingSec: Double = 0.0,
    val boostShuttleReady: Boolean = false,
    val nextBoostSpawnSec: Double = DEFAULT_BOOST_SPAWN_SEC
) {
    val isActive: Boolean
        get() = activeRemainingSec > 0.0

    companion object {
        /** The wait for the first supply drop. */
        const val DEFAULT_BOOST_SPAWN_SEC = 300.0

        /** The wait after each claim. */
        const val BOOST_RESPAWN_SEC = 1200.0
    }
}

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
