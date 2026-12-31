package com.orbitfoundry.app.viewmodel

import com.orbitfoundry.platform.gpgs.CloudConflictState
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DysonMilestone
import com.orbitfoundry.sim.FtlBlueprintPerkId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.OfflineSummary
import com.orbitfoundry.sim.RetroUpgradeId
import com.orbitfoundry.sim.SimulationEngine

enum class ZoomLevel {
    PLANET_RING,
    SOLAR_SYSTEM
}

enum class ActiveOverlay {
    NONE,
    SETTINGS,
    TECH,
    DYSON_FTL,
    ROUTES,
    OFFLINE_SUMMARY,
    CLOUD_CONFLICT,
    FTL_PERK_PICKER
}

sealed interface StatusMessage {
    /** A fixed text without anything to fill in. */
    sealed interface Simple : StatusMessage

    data object SavedExported : Simple

    data object SavedImported : Simple

    data object ImportFailed : Simple

    data object ExportFailed : Simple

    data object RecoveredFromBackup : Simple

    data object CloudSynced : Simple

    data object CloudLocalOnly : Simple

    data object CloudSyncFailed : Simple

    data object SaveFailed : Simple

    data object SaveUnreadable : Simple

    data object InsufficientResources : Simple

    data object ActionRejected : Simple

    data object BoostCapped : Simple

    data class FtlArrived(val systemName: String) : StatusMessage

    data class MilestoneReached(val milestone: DysonMilestone) : StatusMessage

    data class RetroUnlocked(val upgradeId: RetroUpgradeId) : StatusMessage

    data class FtlPerkChosen(val perkId: FtlBlueprintPerkId) : StatusMessage
}

data class OrbitUiState(
    val gameState: GameState = SimulationEngine.createInitialState(),
    val zoomLevel: ZoomLevel = ZoomLevel.PLANET_RING,
    val selectedBody: BodyId = BodyId.EARTH,
    val selectedSlotIndex: Int? = null,
    /** Set while the player is choosing where a module should go. */
    val movingFromSlot: Int? = null,
    val activeOverlay: ActiveOverlay = ActiveOverlay.NONE,
    val offlineSummary: OfflineSummary? = null,
    val conflictCloudState: GameState? = null,
    val conflictState: CloudConflictState? = null,
    val signInState: GamesSignInState = GamesSignInState.LocalOnly,
    val statusMessage: StatusMessage? = null,
    val initialized: Boolean = false
)
