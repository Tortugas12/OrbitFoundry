package com.orbitfoundry.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveStore
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.CrewLine
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.OfflineCatchUpEngine
import com.orbitfoundry.sim.SimEmittedEvent
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.sim.StepResult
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

    val navigation = SceneNavigation(savedStateHandle, _uiState, soundPlayer, hapticsPlayer, ::dispatch)

    private val feedback =
        GameFeedback(soundPlayer, hapticsPlayer) { achievementId ->
            viewModelScope.launch(mainDispatcher) { gamesAdapter.unlockAchievement(achievementId) }
        }
    private val cloudSession =
        CloudSession(
            gamesAdapter = gamesAdapter,
            uiState = _uiState,
            openOverlay = ::openOverlay,
            showNotice = ::showNotice,
            replaceGameState = ::replaceGameState,
            persist = { persist(it.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds())) }
        )
    private var tickerJob: Job? = null
    private var pausedAtEpochSec: Long? = null

    /** True while the file on this device belongs to a newer app, so nothing may be written over it. */
    private var savesBlocked = false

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
                        it.copy(
                            gameState = step.state,
                            statusMessage = message ?: it.statusMessage,
                            crewLines = it.crewLines + newLines(step)
                        )
                    }
                    navigation.flyToNewWorld(step.emittedEvents)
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
        val launched = result.emittedEvents.filterIsInstance<SimEmittedEvent.ProjectLaunched>().lastOrNull()
        val caught = result.emittedEvents.filterIsInstance<SimEmittedEvent.SupplyCaught>().lastOrNull()
        _uiState.update {
            it.copy(
                gameState = result.state,
                statusMessage = message ?: it.statusMessage,
                lastCatch = caught?.let { SupplyCatch(result.state.supply.flightsSeen, it.rewards) } ?: it.lastCatch,
                launch = launched?.let { LaunchInProgress(it.projectId, it.reachedGoal) } ?: it.launch,
                crewLines = it.crewLines + newLines(result)
            )
        }
        if (launched != null) navigation.watchLaunch(launched.projectId)
        // The settings make way for what a code has done. After a mistyped one they stay open.
        if (SimEmittedEvent.CodeWorked in result.emittedEvents) dismissOverlay()
        navigation.flyToNewWorld(result.emittedEvents)
        if (_uiState.value.activeOverlay != ActiveOverlay.CLOUD_CONFLICT) {
            persist(result.state.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds()))
        }
    }

    /** A factory from an older version has a lot to be told about at once. All but the latest go straight to the log. */
    private fun newLines(step: StepResult): List<CrewLine> {
        val spoken = step.emittedEvents.filterIsInstance<SimEmittedEvent.CrewSpoke>().map { it.line }
        return if (step.state.settings.crewSpeaks) spoken.takeLast(MOST_LINES_AT_ONCE) else emptyList()
    }

    /** The first waiting message has been read, or had its time. */
    fun crewLineShown() {
        _uiState.update { it.copy(crewLines = it.crewLines.drop(1)) }
    }

    /** With the crew switched off, a short message says how the launch went. */
    fun launchShown() {
        val state = _uiState.value
        val launch = state.launch ?: return
        val result = if (launch.reachedGoal) StatusMessage.LAUNCH_REACHED else StatusMessage.LAUNCH_FELL_SHORT
        val message = if (state.gameState.settings.crewSpeaks) state.statusMessage else result
        _uiState.update { it.copy(launch = null, statusMessage = message) }
    }

    /** Finishes the write even if the activity is closing and the ViewModel scope is about to be cancelled. */
    private fun persist(state: GameState) {
        if (savesBlocked) return
        viewModelScope.launch(mainDispatcher) {
            val result = withContext(NonCancellable) { saveStore.save(state) }
            if (result is SaveWriteResult.Failure) {
                _uiState.update { it.copy(statusMessage = StatusMessage.SAVE_FAILED) }
            }
        }
    }

    fun openOverlay(overlay: ActiveOverlay) {
        savedStateHandle[KEY_OVERLAY] = overlay.name
        _uiState.update {
            val isInside = overlay == ActiveOverlay.CREW_LOG && it.activeOverlay == ActiveOverlay.SETTINGS
            it.copy(activeOverlay = overlay, overlayBehind = if (isInside) it.activeOverlay else ActiveOverlay.NONE)
        }
    }

    fun dismissOverlay() {
        savedStateHandle[KEY_OVERLAY] = ActiveOverlay.NONE.name
        val state = _uiState.value
        if (state.activeOverlay == ActiveOverlay.SAVE_NOTICE && state.offlineSummary != null) {
            _uiState.update { it.copy(activeOverlay = ActiveOverlay.OFFLINE_SUMMARY, saveNotice = null) }
            return
        }
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.NONE,
                overlayBehind = ActiveOverlay.NONE,
                offlineSummary = null,
                conflictState = null,
                saveNotice = null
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

    private fun showNotice(notice: SaveNotice) {
        _uiState.update { it.copy(saveNotice = notice) }
        openOverlay(ActiveOverlay.SAVE_NOTICE)
    }

    fun importSaveJson(rawJson: String) {
        if (savesBlocked) {
            showNotice(SaveNotice.NEWER_ON_DEVICE)
            return
        }
        val result = saveStore.importJson(rawJson)
        if (result.isSuccess) {
            val imported = result.getOrThrow().copy(lastSavedEpochSec = clockProvider.nowEpochSeconds())
            replaceGameState(imported)
            _uiState.update { it.copy(statusMessage = StatusMessage.SAVE_IMPORTED) }
            persist(imported)
        } else {
            _uiState.update { it.copy(statusMessage = StatusMessage.IMPORT_FAILED) }
        }
    }

    fun notifyBackupExported(success: Boolean) {
        val msg = if (success) StatusMessage.SAVE_EXPORTED else StatusMessage.EXPORT_FAILED
        _uiState.update { it.copy(statusMessage = msg) }
    }

    fun syncCloudSave() {
        if (!_uiState.value.initialized) return
        if (savesBlocked) {
            showNotice(SaveNotice.NEWER_ON_DEVICE)
            return
        }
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
                SaveLoadResult.NotFound, is SaveLoadResult.Corrupted,
                SaveLoadResult.Outdated, SaveLoadResult.FromNewerApp ->
                    SimulationEngine.createInitialState(nowEpochSec = clockProvider.nowEpochSeconds())
            }
        val loadMessage =
            when {
                loaded is SaveLoadResult.Loaded && loaded.recoveredFromBackup -> StatusMessage.RECOVERED_FROM_BACKUP
                loaded is SaveLoadResult.Corrupted -> StatusMessage.SAVE_UNREADABLE
                else -> null
            }
        _uiState.update {
            it.copy(
                gameState = baseState,
                selectedBody = it.selectedBody.orHome(baseState),
                statusMessage = loadMessage,
                initialized = true
            )
        }
        savesBlocked = loaded == SaveLoadResult.FromNewerApp
        when (loaded) {
            SaveLoadResult.Outdated -> {
                showNotice(SaveNotice.OUTDATED)
                // Written at once, so the notice appears only this one time.
                persist(baseState)
            }
            SaveLoadResult.FromNewerApp -> showNotice(SaveNotice.NEWER_ON_DEVICE)
            else -> Unit
        }
        if (loaded is SaveLoadResult.Loaded && baseState.lastSavedEpochSec > 0L) {
            applyOfflineCatchUp(baseState.lastSavedEpochSec)
        }
        if (pausedAtEpochSec != null) {
            // Paused while loading: the catch-up above already covers the time up to now.
            pausedAtEpochSec = clockProvider.nowEpochSeconds()
        }
        // Sign-in can wait on the network, so it must not hold up loading the local save.
        if (!savesBlocked) cloudSession.syncOnLaunch()
    }

    private fun replaceGameState(state: GameState) {
        navigation.clearSelection()
        _uiState.update {
            it.copy(
                gameState = state,
                launch = null,
                voyage = null,
                assembly = null,
                selectedBody = it.selectedBody.orHome(state),
                crewLines = emptyList()
            )
        }
    }

    private fun applyOfflineCatchUp(savedEpochSec: Long) {
        val elapsed = clockProvider.nowEpochSeconds() - savedEpochSec
        val before = _uiState.value.gameState
        val offline = OfflineCatchUpEngine.simulateOffline(before, elapsed)
        val hasProgress =
            offline.summary.simulatedSeconds >= MIN_OFFLINE_CARD_SEC && offline.summary.resourceDeltas.isNotEmpty()
        val updatedState = offline.state.copy(lastSavedEpochSec = clockProvider.nowEpochSeconds())
        // A question or notice about the save stays in front; the summary follows after it.
        val showCard = hasProgress && _uiState.value.activeOverlay !in saveOverlays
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
        val reached = updatedState.bodies.values.firstOrNull { it.unlocked && !before.body(it.id).unlocked }
        if (reached != null) navigation.flyToNewWorld(listOf(SimEmittedEvent.WorldReached(reached.id)))
    }

    companion object {
        const val KEY_OVERLAY = "orbit_overlay"
        private val saveOverlays = setOf(ActiveOverlay.CLOUD_CONFLICT, ActiveOverlay.SAVE_NOTICE)
        private const val MOST_LINES_AT_ONCE = 2
        private const val TICK_INTERVAL_MS = 1_000L
        private const val MIN_OFFLINE_CARD_SEC = 60L
    }
}

/** A save from before the landing has only one world to show. */
private fun BodyId.orHome(state: GameState): BodyId = if (state.body(this).unlocked) this else BodyId.EARTH

private fun restoreNavigationDefaults(handle: SavedStateHandle): OrbitUiState {
    val overlay = handle.get<String>(OrbitViewModel.KEY_OVERLAY)
    // The other overlays need something to show, which is worked out again after a restart.
    val open = if (overlay == ActiveOverlay.SETTINGS.name) ActiveOverlay.SETTINGS else ActiveOverlay.NONE
    return SceneNavigation.restore(handle, OrbitUiState(activeOverlay = open))
}
