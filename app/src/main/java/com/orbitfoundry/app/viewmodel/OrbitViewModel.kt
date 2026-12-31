package com.orbitfoundry.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveStore
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.OfflineCatchUpEngine
import com.orbitfoundry.sim.SimEmittedEvent
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    private val feedback =
        GameFeedback(soundPlayer, hapticsPlayer) { achievementId ->
            viewModelScope.launch(mainDispatcher) { gamesAdapter.unlockAchievement(achievementId) }
        }
    private val cloudSession =
        CloudSession(
            gamesAdapter = gamesAdapter,
            uiState = _uiState,
            openOverlay = ::openOverlay,
            replaceGameState = ::replaceGameState,
            persist = { persist(it.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds())) }
        )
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
        if (tickerJob?.isActive == true) return
        tickerJob =
            viewModelScope.launch(mainDispatcher) {
                while (isActive) {
                    delay(TICK_INTERVAL_MS)
                    if (!_uiState.value.initialized) continue
                    val step = SimulationEngine.step(_uiState.value.gameState, 1.0)
                    val message = feedback.handle(step.emittedEvents, step.state)
                    _uiState.update {
                        it.copy(gameState = step.state, statusMessage = message ?: it.statusMessage)
                    }
                }
            }
    }

    fun onLifecyclePaused() {
        tickerJob?.cancel()
        tickerJob = null
        val now = clockProvider.nowEpochSeconds()
        pausedAtEpochSec = now
        // Until the save is loaded or a cloud conflict is answered, do not overwrite local storage.
        if (!_uiState.value.initialized || _uiState.value.activeOverlay == ActiveOverlay.CLOUD_CONFLICT) return
        val snapshot = _uiState.value.gameState.copy(lastSavedEpochSec = now)
        _uiState.update { it.copy(gameState = snapshot) }
        persist(snapshot)
    }

    fun dispatch(event: SimInputEvent) {
        if (!_uiState.value.initialized) return
        val current = _uiState.value.gameState
        val result = SimulationEngine.step(current, 0.0, listOf(event))
        val message = feedback.handle(result.emittedEvents, result.state)
        _uiState.update {
            it.copy(
                gameState = result.state,
                statusMessage = message ?: it.statusMessage
            )
        }
        if (result.emittedEvents.any { it is SimEmittedEvent.FtlJumpCompleted }) {
            // A new star system starts with only Earth unlocked, so leave whichever ring and panel were open.
            focusBody(BodyId.EARTH)
            dismissOverlay()
        }
        if (_uiState.value.activeOverlay != ActiveOverlay.CLOUD_CONFLICT) {
            persist(result.state.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds()))
        }
    }

    /** Finishes the write even if the activity is closing and the ViewModel scope is about to be cancelled. */
    private fun persist(state: GameState) {
        viewModelScope.launch(mainDispatcher) {
            val result = withContext(NonCancellable) { saveStore.save(state) }
            if (result is SaveWriteResult.Failure) {
                _uiState.update { it.copy(statusMessage = StatusMessage.SaveFailed) }
            }
        }
    }

    fun setZoomLevel(level: ZoomLevel) {
        savedStateHandle[KEY_ZOOM] = level.name
        soundPlayer.play(SoundCue.ZOOM, _uiState.value.gameState.settings.sfxMuted)
        hapticsPlayer.perform(HapticCue.TAP, _uiState.value.gameState.settings.hapticsMuted)
        _uiState.update { it.copy(zoomLevel = level, movingFromSlot = null) }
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
                movingFromSlot = null,
                zoomLevel = nextZoom
            )
        }
        soundPlayer.play(SoundCue.ZOOM, _uiState.value.gameState.settings.sfxMuted)
    }

    /** Starts moving the module in this slot; the next slot the player picks receives it. Null cancels. */
    fun setMovingSlot(fromSlot: Int?) {
        savedStateHandle[KEY_SLOT] = null
        _uiState.update { it.copy(movingFromSlot = fromSlot, selectedSlotIndex = null) }
    }

    fun selectSlot(slotIndex: Int?) {
        val movingFrom = _uiState.value.movingFromSlot
        if (movingFrom != null) {
            setMovingSlot(null)
            if (slotIndex != null && slotIndex != movingFrom) {
                dispatch(SimInputEvent.MoveModule(_uiState.value.selectedBody, movingFrom, slotIndex))
            }
            return
        }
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
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.NONE,
                offlineSummary = null,
                conflictCloudState = null,
                conflictState = null
            )
        }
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
            replaceGameState(imported)
            _uiState.update { it.copy(statusMessage = StatusMessage.SavedImported) }
            persist(imported)
        } else {
            _uiState.update { it.copy(statusMessage = StatusMessage.ImportFailed) }
        }
    }

    fun notifyBackupExported(success: Boolean) {
        val msg = if (success) StatusMessage.SavedExported else StatusMessage.ExportFailed
        _uiState.update { it.copy(statusMessage = msg) }
    }

    fun syncCloudSave() {
        if (!_uiState.value.initialized) return
        viewModelScope.launch(mainDispatcher) { cloudSession.syncOnRequest() }
    }

    fun resolveCloudConflict(useCloud: Boolean) {
        viewModelScope.launch(mainDispatcher) { cloudSession.resolveConflict(useCloud) }
    }

    private suspend fun bootstrapFromDiskAndCloud() {
        val loaded = saveStore.load()
        val baseState =
            when (loaded) {
                is SaveLoadResult.Loaded -> loaded.state
                SaveLoadResult.NotFound, is SaveLoadResult.Corrupted ->
                    SimulationEngine.createInitialState(nowEpochSec = clockProvider.nowEpochSeconds())
            }
        val loadMessage =
            when {
                loaded is SaveLoadResult.Loaded && loaded.recoveredFromBackup -> StatusMessage.RecoveredFromBackup
                loaded is SaveLoadResult.Corrupted -> StatusMessage.SaveUnreadable
                else -> null
            }
        _uiState.update {
            it.copy(
                gameState = baseState,
                statusMessage = loadMessage,
                initialized = true
            )
        }
        if (loaded is SaveLoadResult.Loaded && baseState.lastSavedEpochSec > 0L) {
            applyOfflineCatchUp(baseState.lastSavedEpochSec)
        }
        if (pausedAtEpochSec != null) {
            // Paused while loading: the catch-up above already covers the time up to now.
            pausedAtEpochSec = clockProvider.nowEpochSeconds()
        }
        // Sign-in can wait on the network, so it must not hold up loading the local save.
        cloudSession.syncOnLaunch()
    }

    private fun replaceGameState(state: GameState) {
        savedStateHandle[KEY_SLOT] = null
        _uiState.update { it.copy(gameState = state, selectedSlotIndex = null, movingFromSlot = null) }
    }

    private fun applyOfflineCatchUp(savedEpochSec: Long) {
        val elapsed = clockProvider.nowEpochSeconds() - savedEpochSec
        val offline = OfflineCatchUpEngine.simulateOffline(_uiState.value.gameState, elapsed)
        val hasProgress =
            offline.summary.simulatedSeconds >= MIN_OFFLINE_CARD_SEC &&
                (offline.summary.resourceDeltas.isNotEmpty() || offline.summary.dysonSegmentsGained > 0)
        val updatedState = offline.state.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds())
        // An unanswered save conflict stays in front; the summary follows once it is resolved.
        val showCard = hasProgress && _uiState.value.activeOverlay != ActiveOverlay.CLOUD_CONFLICT
        if (showCard) {
            savedStateHandle[KEY_OVERLAY] = ActiveOverlay.OFFLINE_SUMMARY.name
        }
        _uiState.update {
            it.copy(
                gameState = updatedState,
                offlineSummary = if (hasProgress) offline.summary else it.offlineSummary,
                activeOverlay = if (showCard) ActiveOverlay.OFFLINE_SUMMARY else it.activeOverlay
            )
        }
    }

    companion object {
        const val KEY_ZOOM = "orbit_zoom"
        const val KEY_BODY = "orbit_body"
        const val KEY_SLOT = "orbit_slot"
        const val KEY_OVERLAY = "orbit_overlay"
        private const val TICK_INTERVAL_MS = 1_000L
        private const val MIN_OFFLINE_CARD_SEC = 60L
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
