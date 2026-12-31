package com.orbitfoundry.app.viewmodel

import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.OfflineSummary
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
    CLOUD_CONFLICT
}

sealed interface StatusMessage {
    data object SavedExported : StatusMessage

    data object SavedImported : StatusMessage

    data object ImportFailed : StatusMessage

    data object ExportFailed : StatusMessage

    data object RecoveredFromBackup : StatusMessage

    data object CloudSynced : StatusMessage

    data object CloudLocalOnly : StatusMessage

    data object CloudSyncFailed : StatusMessage

    data object SaveFailed : StatusMessage

    data object SaveUnreadable : StatusMessage

    data object InsufficientResources : StatusMessage

    data object ActionRejected : StatusMessage

    data class FtlArrived(val systemName: String) : StatusMessage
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
    val signInState: GamesSignInState = GamesSignInState.LocalOnly,
    val statusMessage: StatusMessage? = null,
    val initialized: Boolean = false
)
