package com.orbitfoundry.app.screens

import androidx.lifecycle.SavedStateHandle
import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.app.viewmodel.ClockProvider
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.platform.gpgs.CloudFetchResult
import com.orbitfoundry.platform.gpgs.CloudSyncResult
import com.orbitfoundry.platform.gpgs.GamesServicesAdapter
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.platform.persistence.SaveLoadResult
import com.orbitfoundry.platform.persistence.SaveStore
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SaveCodec
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine

private const val NOW_SEC = 10_000L

/** A game as a cheat code leaves it, or a new game when there is no code. */
fun gameAfter(code: String?): GameState {
    val start = SimulationEngine.createInitialState(nowEpochSec = NOW_SEC)
    if (code == null) return start
    val events = listOf(SimInputEvent.EnterCode(code), SimInputEvent.EnterCode("FILL"))
    return SimulationEngine.step(start, 0.0, events).state.copy(lastSavedEpochSec = NOW_SEC)
}

/** A view model that loads [game] and touches nothing outside the test. */
fun viewModelOf(game: GameState): OrbitViewModel =
    OrbitViewModel(
        savedStateHandle = SavedStateHandle(),
        saveStore = MemorySaveStore(game),
        gamesAdapter = NoGames,
        soundPlayer = Silent,
        hapticsPlayer = Still,
        clockProvider = FrozenClock
    )

private class MemorySaveStore(
    private var saved: GameState
) : SaveStore {
    override suspend fun load(): SaveLoadResult = SaveLoadResult.Loaded(saved, recoveredFromBackup = false)

    override suspend fun save(state: GameState): SaveWriteResult {
        saved = state
        return SaveWriteResult.Success
    }

    override fun exportJson(state: GameState): String = SaveCodec.encode(state)

    override fun importJson(rawJson: String): Result<GameState> = runCatching { SaveCodec.decode(rawJson) }
}

private object NoGames : GamesServicesAdapter {
    override suspend fun signInSilently(): GamesSignInState = GamesSignInState.LocalOnly

    override suspend fun uploadSnapshot(state: GameState): CloudSyncResult = CloudSyncResult.Synced

    override suspend fun downloadSnapshot(): CloudFetchResult = CloudFetchResult.Empty

    override suspend fun unlockAchievement(achievementKey: String) = Unit
}

private object Silent : SoundPlayer {
    override fun play(
        cue: SoundCue,
        muted: Boolean
    ) = Unit
}

private object Still : HapticsPlayer {
    override fun perform(
        cue: HapticCue,
        muted: Boolean
    ) = Unit
}

private object FrozenClock : ClockProvider {
    override fun nowEpochSeconds(): Long = NOW_SEC
}
