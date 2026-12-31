package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

@Serializable
data class RingSlot(
    val index: Int,
    val moduleType: ModuleType? = null,
    val level: Int = 0,
    val investedCost: Map<ResourceType, Double> = emptyMap()
)

@Serializable
data class BodyState(
    val id: BodyId,
    val unlocked: Boolean,
    val slotCount: Int,
    val slots: List<RingSlot>,
    val stockpiles: Map<ResourceType, Double>,
    /** Asteroid Belt only: how much of the rich vein under each slot has been mined. */
    val veinUsedSec: Map<Int, Double> = emptyMap()
)

@Serializable
sealed interface RouteDestination {
    @Serializable
    data class BodyTarget(val bodyId: BodyId) : RouteDestination

    @Serializable
    data object DysonEscrow : RouteDestination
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
data class DysonState(
    val segmentsCompleted: Int = 0,
    val totalSegments: Int = DEFAULT_TOTAL_SEGMENTS,
    val escrow: Map<ResourceType, Double> = emptyMap()
) {
    val progressFraction: Double
        get() = if (totalSegments <= 0) 0.0 else (segmentsCompleted.toDouble() / totalSegments).coerceIn(0.0, 1.0)

    val isComplete: Boolean
        get() = segmentsCompleted >= totalSegments

    companion object {
        const val DEFAULT_TOTAL_SEGMENTS = 100
    }
}

@Serializable
data class StarSystemInfo(
    val index: Int,
    val name: String,
    val spectralClass: String,
    val solarBonus: Double,
    val resourceRichnessBonus: Double,
    val seed: Long
)

@Serializable
data class ArchivedSystem(
    val info: StarSystemInfo,
    val completedAtSimSec: Double,
    val relicsEarned: Int,
    val blueprintsEarned: Int
)

@Serializable
data class PrestigeState(
    val starChartRelics: Int = 0,
    val ftlBlueprints: Int = 0,
    val jumpsCompleted: Int = 0,
    val archivedSystems: List<ArchivedSystem> = emptyList()
) {
    val productionMultiplier: Double
        get() = 1.0 + starChartRelics * RELIC_BONUS + ftlBlueprints * BLUEPRINT_BONUS

    companion object {
        const val RELIC_BONUS = 0.08
        const val BLUEPRINT_BONUS = 0.12
    }
}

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
        /** The wait for the first Boost Shuttle in a star system. */
        const val DEFAULT_BOOST_SPAWN_SEC = 90.0

        /** The wait after each claim. At 90 seconds, claiming them all halved the time to the first jump. */
        const val BOOST_RESPAWN_SEC = 1200.0
    }
}

@Serializable
data class AchievementFlags(
    val unlockedIds: Set<String> = emptySet()
)

@Serializable
data class GameState(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val rngState: Long = DEFAULT_SEED,
    val lastSavedEpochSec: Long = 0L,
    val simTimeSec: Double = 0.0,
    val totalTicksSimulated: Long = 0L,
    val currentSystem: StarSystemInfo,
    val bodies: Map<BodyId, BodyState>,
    val routes: List<CargoRoute> = emptyList(),
    val shuttles: List<ShuttleInFlight> = emptyList(),
    val nextRouteSeq: Long = 1L,
    val nextShuttleSeq: Long = 1L,
    val selectedTechs: Set<TechChoiceId> = emptySet(),
    val dyson: DysonState = DysonState(),
    val prestige: PrestigeState = PrestigeState(),
    val settings: SettingsState = SettingsState(),
    val overdrive: OverdriveState = OverdriveState(),
    val ftueStep: FtueStep = FtueStep.BUILD_ORE_EXTRACTOR,
    val achievements: AchievementFlags = AchievementFlags(),
    val retroUpgradesUnlocked: Set<RetroUpgradeId> = emptySet(),
    val retroEscrow: Map<RetroUpgradeId, Double> = emptyMap(),
    val ftlBlueprintPerksUnlocked: Map<FtlBlueprintPerkId, Int> = emptyMap(),
    val pendingFtlPerkChoice: Boolean = false,
    val scaledBaseStorageTier: Int = 1
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        const val DEFAULT_SEED = 20261230L
    }
}
