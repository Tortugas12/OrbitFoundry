package com.orbitfoundry.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.ConflictResolution
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveStore
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.OfflineCatchUpEngine
import com.orbitfoundry.sim.RejectionReason
import com.orbitfoundry.sim.SimEmittedEvent
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class OrbitViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val saveStore: SaveStore,
    private val gamesAdapter: GamesServicesAdapter,
    private val soundPlayer: SoundPlayer,
    private val hapticsPlayer: HapticsPlayer,
    private val clockProvider: ClockProvider,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) : ViewModel() {
    private val _uiState = MutableStateFlow(restoreNavigationDefaults(savedStateHandle))
    val uiState: StateFlow<OrbitUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var pausedAtEpochSec: Long? = null

    init {
        viewModelScope.launch(mainDispatcher) {
            bootstrapFromDiskAndCloud()
        }
    }

    fun onLifecycleResumed() {
        val current = _uiState.value
        if (current.initialized) {
            val pausedEpoch = pausedAtEpochSec
            pausedAtEpochSec = null
            if (pausedEpoch != null) {
                applyOfflineCatchUp(pausedEpoch)
            }
        }
        startTicker()
    }

    fun onLifecyclePaused() {
        tickerJob?.cancel()
        tickerJob = null
        val now = clockProvider.nowEpochSeconds()
        pausedAtEpochSec = now
        val snapshot = _uiState.value.gameState.copy(lastSavedEpochSec = now)
        _uiState.update { it.copy(gameState = snapshot) }
        viewModelScope.launch(mainDispatcher) {
            saveStore.save(snapshot)
        }
    }

    fun dispatch(event: SimInputEvent) {
        val current = _uiState.value.gameState
        val result = SimulationEngine.step(current, 0.0, listOf(event))
        val feedback = handleEmittedEvents(result.emittedEvents, result.state)
        _uiState.update {
            it.copy(
                gameState = result.state,
                statusMessage = feedback ?: it.statusMessage
            )
        }
        viewModelScope.launch(mainDispatcher) {
            saveStore.save(result.state.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds()))
        }
    }

    fun setZoomLevel(level: ZoomLevel) {
        savedStateHandle[KEY_ZOOM] = level.name
        soundPlayer.play(SoundCue.ZOOM, _uiState.value.gameState.settings.sfxMuted)
        hapticsPlayer.perform(HapticCue.TAP, _uiState.value.gameState.settings.hapticsMuted)
        _uiState.update { it.copy(zoomLevel = level) }
        if (level == ZoomLevel.SOLAR_SYSTEM) {
            dispatch(SimInputEvent.MarkZoomedOutForFtue)
        }
    }

    fun focusBody(
        bodyId: BodyId,
        zoomInIfUnlocked: Boolean = false
    ) {
        savedStateHandle[KEY_BODY] = bodyId.name
        savedStateHandle[KEY_SLOT] = null
        val unlocked = _uiState.value.gameState.bodies.getValue(bodyId).unlocked
        val nextZoom = if (zoomInIfUnlocked && unlocked) ZoomLevel.PLANET_RING else _uiState.value.zoomLevel
        savedStateHandle[KEY_ZOOM] = nextZoom.name
        _uiState.update {
            it.copy(
                selectedBody = bodyId,
                selectedSlotIndex = null,
                zoomLevel = nextZoom
            )
        }
        soundPlayer.play(SoundCue.ZOOM, _uiState.value.gameState.settings.sfxMuted)
    }

    fun selectSlot(slotIndex: Int?) {
        savedStateHandle[KEY_SLOT] = slotIndex
        _uiState.update { it.copy(selectedSlotIndex = slotIndex) }
        if (slotIndex != null) {
            hapticsPlayer.perform(HapticCue.TAP, _uiState.value.gameState.settings.hapticsMuted)
        }
    }

    fun openOverlay(overlay: ActiveOverlay) {
        savedStateHandle[KEY_OVERLAY] = overlay.name
        _uiState.update { it.copy(activeOverlay = overlay) }
    }

    fun dismissOverlay() {
        savedStateHandle[KEY_OVERLAY] = ActiveOverlay.NONE.name
        _uiState.update { it.copy(activeOverlay = ActiveOverlay.NONE, offlineSummary = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun exportSaveJson(): String =
        saveStore.exportJson(
            _uiState.value.gameState.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds())
        )

    fun importSaveJson(rawJson: String) {
        val result = saveStore.importJson(rawJson)
        if (result.isSuccess) {
            val imported = result.getOrThrow().copy(lastSavedEpochSec = clockProvider.nowEpochSeconds())
            _uiState.update {
                it.copy(
                    gameState = imported,
                    statusMessage = StatusMessage.SavedImported,
                    selectedSlotIndex = null
                )
            }
            viewModelScope.launch(mainDispatcher) { saveStore.save(imported) }
        } else {
            _uiState.update { it.copy(statusMessage = StatusMessage.ImportFailed) }
        }
    }

    fun notifyBackupExported(success: Boolean) {
        val msg = if (success) StatusMessage.SavedExported else StatusMessage.ExportFailed
        _uiState.update { it.copy(statusMessage = msg) }
    }

    fun syncCloudSave() {
        viewModelScope.launch(mainDispatcher) {
            val signIn = gamesAdapter.signInSilently()
            _uiState.update { it.copy(signInState = signIn) }
            if (signIn == GamesSignInState.LocalOnly) {
                _uiState.update { it.copy(statusMessage = StatusMessage.CloudLocalOnly) }
                return@launch
            }
            val fetch = gamesAdapter.downloadSnapshot()
            if (fetch is CloudFetchResult.Found) {
                applyCloudResolution(gamesAdapter.resolveConflict(_uiState.value.gameState, fetch.state))
            } else {
                val upload = gamesAdapter.uploadSnapshot(_uiState.value.gameState)
                val msg =
                    if (upload is CloudSyncResult.Synced) {
                        StatusMessage.CloudSynced
                    } else {
                        StatusMessage.CloudLocalOnly
                    }
                _uiState.update { it.copy(statusMessage = msg) }
            }
        }
    }

    fun resolveCloudConflict(useCloud: Boolean) {
        val cloudState = _uiState.value.conflictCloudState
        val chosen = if (useCloud && cloudState != null) cloudState else _uiState.value.gameState
        savedStateHandle[KEY_OVERLAY] = ActiveOverlay.NONE.name
        _uiState.update {
            it.copy(
                gameState = chosen,
                conflictCloudState = null,
                activeOverlay = ActiveOverlay.NONE,
                statusMessage = StatusMessage.CloudSynced
            )
        }
        viewModelScope.launch(mainDispatcher) {
            saveStore.save(chosen)
            gamesAdapter.uploadSnapshot(chosen)
        }
    }

    private suspend fun bootstrapFromDiskAndCloud() {
        val now = clockProvider.nowEpochSeconds()
        val loaded = saveStore.load()
        val signIn = gamesAdapter.signInSilently()
        val baseState =
            when (loaded) {
                is SaveLoadResult.Loaded -> loaded.state
                SaveLoadResult.NotFound, is SaveLoadResult.Corrupted ->
                    SimulationEngine.createInitialState(nowEpochSec = now)
            }
        val recoveredMsg =
            if (loaded is SaveLoadResult.Loaded && loaded.recoveredFromBackup) {
                StatusMessage.RecoveredFromBackup
            } else {
                null
            }
        _uiState.update {
            it.copy(
                gameState = baseState,
                signInState = signIn,
                statusMessage = recoveredMsg,
                initialized = true
            )
        }
        if (loaded is SaveLoadResult.Loaded && baseState.lastSavedEpochSec > 0L) {
            applyOfflineCatchUp(baseState.lastSavedEpochSec)
        }
        if (signIn is GamesSignInState.SignedIn) {
            val fetch = gamesAdapter.downloadSnapshot()
            if (fetch is CloudFetchResult.Found) {
                applyCloudResolution(gamesAdapter.resolveConflict(_uiState.value.gameState, fetch.state))
            }
        }
    }

    private fun applyOfflineCatchUp(savedEpochSec: Long) {
        val elapsed = clockProvider.nowEpochSeconds() - savedEpochSec
        val offline = OfflineCatchUpEngine.simulateOffline(_uiState.value.gameState, elapsed)
        val hasProgress =
            offline.summary.simulatedSeconds >= MIN_OFFLINE_CARD_SEC &&
                (offline.summary.resourceDeltas.isNotEmpty() || offline.summary.dysonSegmentsGained > 0)
        val updatedState = offline.state.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds())
        if (hasProgress) {
            savedStateHandle[KEY_OVERLAY] = ActiveOverlay.OFFLINE_SUMMARY.name
        }
        _uiState.update {
            it.copy(
                gameState = updatedState,
                offlineSummary = if (hasProgress) offline.summary else it.offlineSummary,
                activeOverlay = if (hasProgress) ActiveOverlay.OFFLINE_SUMMARY else it.activeOverlay
            )
        }
    }

    private suspend fun applyCloudResolution(resolution: ConflictResolution) {
        when (resolution) {
            is ConflictResolution.AutoMerged -> {
                saveStore.save(resolution.winner)
                if (!resolution.cloudDominated) {
                    gamesAdapter.uploadSnapshot(resolution.winner)
                }
                _uiState.update {
                    it.copy(gameState = resolution.winner, statusMessage = StatusMessage.CloudSynced)
                }
            }
            is ConflictResolution.NeedsUserPick -> {
                savedStateHandle[KEY_OVERLAY] = ActiveOverlay.CLOUD_CONFLICT.name
                _uiState.update {
                    it.copy(
                        conflictCloudState = resolution.cloud,
                        activeOverlay = ActiveOverlay.CLOUD_CONFLICT
                    )
                }
            }
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob =
            viewModelScope.launch(mainDispatcher) {
                while (isActive) {
                    delay(TICK_INTERVAL_MS)
                    val step = SimulationEngine.step(_uiState.value.gameState, 1.0)
                    handleEmittedEvents(step.emittedEvents, step.state)
                    _uiState.update { it.copy(gameState = step.state) }
                }
            }
    }

    private fun handleEmittedEvents(
        events: List<SimEmittedEvent>,
        state: GameState
    ): StatusMessage? {
        val settings = state.settings
        var message: StatusMessage? = null
        for (event in events) {
            when (event) {
                is SimEmittedEvent.ModuleBuilt, is SimEmittedEvent.ModuleSwapped, is SimEmittedEvent.SlotExpanded -> {
                    soundPlayer.play(SoundCue.BUILD, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.CONFIRM, settings.hapticsMuted)
                }
                is SimEmittedEvent.ModuleUpgraded, is SimEmittedEvent.BodyUnlocked -> {
                    soundPlayer.play(SoundCue.UPGRADE, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.MILESTONE, settings.hapticsMuted)
                }
                is SimEmittedEvent.ModuleDismantled -> {
                    soundPlayer.play(SoundCue.DISMANTLE, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.TAP, settings.hapticsMuted)
                }
                SimEmittedEvent.OverdriveActivated, SimEmittedEvent.BoostShuttleClaimed -> {
                    soundPlayer.play(SoundCue.OVERDRIVE, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.MILESTONE, settings.hapticsMuted)
                }
                is SimEmittedEvent.FtlJumpCompleted -> {
                    soundPlayer.play(SoundCue.FTL_JUMP, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.MILESTONE, settings.hapticsMuted)
                    message = StatusMessage.FtlArrived(event.newSystemName)
                }
                is SimEmittedEvent.AchievementUnlocked -> {
                    viewModelScope.launch(mainDispatcher) {
                        gamesAdapter.unlockAchievement(event.achievementId)
                    }
                }
                is SimEmittedEvent.ActionRejected -> {
                    soundPlayer.play(SoundCue.REJECT, settings.sfxMuted)
                    message =
                        if (event.reason == RejectionReason.INSUFFICIENT_RESOURCES) {
                            StatusMessage.InsufficientResources
                        } else {
                            StatusMessage.ActionRejected
                        }
                }
                else -> Unit
            }
        }
        return message
    }

    companion object {
        const val KEY_ZOOM = "orbit_zoom"
        const val KEY_BODY = "orbit_body"
        const val KEY_SLOT = "orbit_slot"
        const val KEY_OVERLAY = "orbit_overlay"
        private const val TICK_INTERVAL_MS = 1_000L
        private const val MIN_OFFLINE_CARD_SEC = 60L

        fun factory(
            savedStateHandle: SavedStateHandle,
            saveStore: SaveStore,
            gamesAdapter: GamesServicesAdapter,
            soundPlayer: SoundPlayer,
            hapticsPlayer: HapticsPlayer,
            clockProvider: ClockProvider
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val instance =
                        OrbitViewModel(
                            savedStateHandle = savedStateHandle,
                            saveStore = saveStore,
                            gamesAdapter = gamesAdapter,
                            soundPlayer = soundPlayer,
                            hapticsPlayer = hapticsPlayer,
                            clockProvider = clockProvider
                        )
                    return modelClass.cast(instance)
                        ?: throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}

private fun restoreNavigationDefaults(handle: SavedStateHandle): OrbitUiState {
    val zoom =
        handle.get<String>(OrbitViewModel.KEY_ZOOM)?.let { enumByName(ZoomLevel.entries, it) }
            ?: ZoomLevel.PLANET_RING
    val body =
        handle.get<String>(OrbitViewModel.KEY_BODY)?.let { enumByName(BodyId.entries, it) }
            ?: BodyId.EARTH
    val slot = handle.get<Int>(OrbitViewModel.KEY_SLOT)
    val overlay =
        handle.get<String>(OrbitViewModel.KEY_OVERLAY)?.let { enumByName(ActiveOverlay.entries, it) }
            ?: ActiveOverlay.NONE
    val safeOverlay =
        if (overlay == ActiveOverlay.OFFLINE_SUMMARY || overlay == ActiveOverlay.CLOUD_CONFLICT) {
            ActiveOverlay.NONE
        } else {
            overlay
        }
    return OrbitUiState(
        zoomLevel = zoom,
        selectedBody = body,
        selectedSlotIndex = slot,
        activeOverlay = safeOverlay
    )
}

private fun <T : Enum<T>> enumByName(
    entries: List<T>,
    name: String
): T? = entries.firstOrNull { it.name == name }
