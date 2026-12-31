package com.orbitfoundry.app.viewmodel

import com.orbitfoundry.platform.gpgs.CloudConflictState
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.OfflineSummary
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SimulationEngine

enum class ActiveOverlay {
    NONE,
    SETTINGS,
    OFFLINE_SUMMARY,
    CLOUD_CONFLICT,
    SAVE_NOTICE
}

/** Something about the player's save that a message fading after a moment would not do justice. */
enum class SaveNotice {
    /** The save is from before the rebuild and can't be continued. */
    OUTDATED,

    /** A newer app wrote the save on this device. Nothing is saved until the app is updated. */
    NEWER_ON_DEVICE,

    /** A newer app wrote the cloud save. The game is saved on this device only. */
    NEWER_IN_CLOUD
}

/** A fixed text that shows for a moment. */
enum class StatusMessage {
    SAVE_EXPORTED,
    SAVE_IMPORTED,
    IMPORT_FAILED,
    EXPORT_FAILED,
    RECOVERED_FROM_BACKUP,
    CLOUD_SYNCED,
    CLOUD_LOCAL_ONLY,
    CLOUD_SYNC_FAILED,
    SAVE_FAILED,
    SAVE_UNREADABLE,
    NOT_ENOUGH,
    ACTION_REJECTED,
    SUPPLY_CAPPED
}

/** What the player just got out of a supply shuttle. */
data class SupplyCatch(
    val number: Long,
    val rewards: Map<ResourceType, Double>
)

data class OrbitUiState(
    val gameState: GameState = SimulationEngine.createInitialState(),
    val selectedBody: BodyId = BodyId.EARTH,
    /** At most one of [selectedPad] and [selectedDistrict] is set. */
    val selectedPad: Int? = null,
    val selectedDistrict: DistrictId? = null,
    /** Set while the player is choosing where a building should go. */
    val movingFromPad: Int? = null,
    val isZoomedIn: Boolean = false,
    /** Counts up each time the view should go back to the whole planet. */
    val overviewRequests: Int = 0,
    val activeOverlay: ActiveOverlay = ActiveOverlay.NONE,
    val saveNotice: SaveNotice? = null,
    val offlineSummary: OfflineSummary? = null,
    val conflictState: CloudConflictState? = null,
    val signInState: GamesSignInState = GamesSignInState.LocalOnly,
    val statusMessage: StatusMessage? = null,
    val lastCatch: SupplyCatch? = null,
    val initialized: Boolean = false
) {
    val hasSelection: Boolean
        get() = selectedPad != null || selectedDistrict != null
}
