package com.orbitfoundry.app.viewmodel

import com.orbitfoundry.platform.gpgs.CloudConflictState
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.CrewLine
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.OfflineSummary
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SimulationEngine

enum class ActiveOverlay {
    NONE,
    SETTINGS,
    OFFLINE_SUMMARY,
    CLOUD_CONFLICT,
    SAVE_NOTICE,
    CREW_LOG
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
    SUPPLY_CAPPED,
    LAUNCH_REACHED,
    LAUNCH_FELL_SHORT,
    CODE_WORKED,
    CODE_UNKNOWN
}

enum class GameTab {
    FACTORY,
    SOLAR_SYSTEM,
    RESEARCH;

    companion object {
        /** A tab appears once there is something in it. */
        fun available(state: GameState): List<GameTab> =
            entries.filter {
                when (it) {
                    FACTORY -> true
                    SOLAR_SYSTEM -> state.journey.isDone(ProjectId.SATELLITE)
                    RESEARCH -> state.journey.projects.isNotEmpty()
                }
            }
    }
}

/** A launch the player has set off and is watching. How it ends is already decided. */
data class LaunchInProgress(
    val project: ProjectId,
    val reachedGoal: Boolean
)

/** A trip that the player is watching. */
data class Voyage(
    val from: BodyId,
    val to: BodyId,
    /** Nobody has been there before. */
    val isFirst: Boolean
)

/** What the player just got out of a supply shuttle. */
data class SupplyCatch(
    val number: Long,
    val rewards: Map<ResourceType, Double>
)

data class OrbitUiState(
    val gameState: GameState = SimulationEngine.createInitialState(),
    val selectedBody: BodyId = BodyId.EARTH,
    /** At most one of [selectedPad], [selectedDistrict] and [isSiloSelected] is set. */
    val selectedPad: Int? = null,
    val selectedDistrict: DistrictId? = null,
    val isSiloSelected: Boolean = false,
    val isLandingPadSelected: Boolean = false,
    /** Set while the player is choosing where a building should go. */
    val movingFromPad: Int? = null,
    val isZoomedIn: Boolean = false,
    /** Counts up each time the view should go back to the whole planet. */
    val overviewRequests: Int = 0,
    val activeOverlay: ActiveOverlay = ActiveOverlay.NONE,
    /** The menu that [activeOverlay] was opened from, if any. Going back leads there. */
    val overlayBehind: ActiveOverlay = ActiveOverlay.NONE,
    val saveNotice: SaveNotice? = null,
    val offlineSummary: OfflineSummary? = null,
    val conflictState: CloudConflictState? = null,
    val signInState: GamesSignInState = GamesSignInState.LocalOnly,
    val statusMessage: StatusMessage? = null,
    val lastCatch: SupplyCatch? = null,
    val selectedTab: GameTab = GameTab.FACTORY,
    /** The building whose menu led to [selectedTab], if any. Going back leads there. */
    val padBehind: Int? = null,
    val launch: LaunchInProgress? = null,
    val voyage: Voyage? = null,
    /** The part of the Dyson Sphere that is being flown to the Sun. */
    val assembly: ProjectId? = null,
    /** True when the player is docked at the Solar Construction Station orbiting the Sun. */
    val atDysonStation: Boolean = false,
    /** Said just now and not shown yet, oldest first. */
    val crewLines: List<CrewLine> = emptyList(),
    val initialized: Boolean = false
) {
    val tab: GameTab
        get() = if (selectedTab in GameTab.available(gameState)) selectedTab else GameTab.FACTORY

    /** A film covers everything else. */
    val isFilm: Boolean
        get() = voyage != null || assembly != null

    val hasSelection: Boolean
        get() = selectedPad != null || selectedDistrict != null || isSiloSelected || isLandingPadSelected

    /** The same game seen from another world, with nothing selected. */
    fun watching(world: BodyId): OrbitUiState =
        copy(
            selectedBody = world,
            atDysonStation = false,
            selectedPad = null,
            selectedDistrict = null,
            isSiloSelected = false,
            isLandingPadSelected = false
        )
}
