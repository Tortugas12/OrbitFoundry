package com.orbitfoundry.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.SimEmittedEvent
import com.orbitfoundry.sim.SimInputEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** What is selected in the scene, what is being moved, and whether the view is close up. */
class SceneNavigation internal constructor(
    private val savedStateHandle: SavedStateHandle,
    private val uiState: MutableStateFlow<OrbitUiState>,
    private val soundPlayer: SoundPlayer,
    private val hapticsPlayer: HapticsPlayer,
    private val dispatch: (SimInputEvent) -> Unit
) {
    /** Selects a pad, or drops the building being moved there. */
    fun selectPad(padIndex: Int) {
        val state = uiState.value
        val body = state.gameState.body(state.selectedBody)
        if (!body.isPadOpen(padIndex)) {
            Districts.districtOf(body.id, padIndex)?.let { selectDistrict(it) }
            return
        }
        val movingFrom = state.movingFromPad
        if (movingFrom != null && movingFrom != padIndex) {
            dispatch(SimInputEvent.MoveModule(body.id, movingFrom, padIndex))
        }
        select(pad = padIndex, district = null)
    }

    fun selectDistrict(districtId: DistrictId) {
        // While a building is being moved, only a pad is an answer.
        if (uiState.value.movingFromPad == null) select(pad = null, district = districtId)
    }

    fun selectSilo() {
        if (uiState.value.movingFromPad == null) select(pad = null, district = null, silo = true)
    }

    fun selectLandingPad() {
        if (uiState.value.movingFromPad == null) select(pad = null, district = null, landingPad = true)
    }

    /** Closes the side panel but leaves the view where it is. */
    fun clearSelection() = select(pad = null, district = null)

    private fun select(
        pad: Int?,
        district: DistrictId?,
        silo: Boolean = false,
        landingPad: Boolean = false
    ) {
        savedStateHandle[KEY_PAD] = pad
        savedStateHandle[KEY_DISTRICT] = district?.name
        savedStateHandle[KEY_SILO] = silo
        uiState.update {
            it.copy(
                selectedPad = pad,
                selectedDistrict = district,
                isSiloSelected = silo,
                isLandingPadSelected = landingPad,
                movingFromPad = null
            )
        }
        if (uiState.value.hasSelection) {
            hapticsPlayer.perform(HapticCue.TAP, uiState.value.gameState.settings.hapticsMuted)
        }
    }

    /** The next pad the player picks receives the building from [fromPad]. */
    fun startMove(fromPad: Int) {
        clearSelection()
        uiState.update { it.copy(movingFromPad = fromPad) }
        showOverview()
    }

    fun cancelMove() {
        uiState.update { it.copy(movingFromPad = null) }
    }

    fun setZoomedIn(zoomedIn: Boolean) {
        uiState.update { it.copy(isZoomedIn = zoomedIn) }
    }

    /** [fromPad] is the building whose menu led there. */
    fun selectTab(
        tab: GameTab,
        fromPad: Int? = null
    ) {
        savedStateHandle[KEY_TAB] = tab.name
        clearSelection()
        uiState.update { it.copy(selectedTab = tab, padBehind = fromPad) }
    }

    /** Every way to another world is flown. */
    fun travelTo(world: BodyId) {
        val state = uiState.value
        selectTab(GameTab.FACTORY)
        if (state.atDysonStation && state.gameState.body(world).unlocked) {
            savedStateHandle[KEY_BODY] = world.name
            uiState.update { it.watching(world).copy(isZoomedIn = false) }
            return
        }
        if (!state.isFilm && world != state.selectedBody && state.gameState.body(world).unlocked) {
            val voyage = Voyage(state.selectedBody, world, isFirst = false)
            uiState.update { it.copy(voyage = voyage, atDysonStation = false, launch = null, movingFromPad = null) }
            soundPlayer.play(SoundCue.OVERDRIVE, state.gameState.settings.sfxMuted)
        }
    }

    /** Docks the player at the Solar Construction Station orbiting near the Sun. */
    fun travelToStation() {
        val state = uiState.value
        if (!state.gameState.dysonStation.deployed) return
        selectTab(GameTab.FACTORY)
        uiState.update { it.copy(atDysonStation = true, movingFromPad = null) }
        soundPlayer.play(SoundCue.ZOOM, state.gameState.settings.sfxMuted)
    }

    /** The launch that leads to a new world goes on until the crew stands on it. */
    internal fun flyToNewWorld(events: List<SimEmittedEvent>) {
        val reached = events.filterIsInstance<SimEmittedEvent.WorldReached>().lastOrNull() ?: return
        selectTab(GameTab.FACTORY)
        val voyage = Voyage(uiState.value.selectedBody, reached.bodyId, isFirst = true)
        uiState.update { it.copy(voyage = voyage, atDysonStation = false, launch = null, movingFromPad = null) }
        soundPlayer.play(SoundCue.OVERDRIVE, uiState.value.gameState.settings.sfxMuted)
    }

    fun touchedDown() {
        val isFirst = uiState.value.voyage?.isFirst == true
        soundPlayer.play(if (isFirst) SoundCue.UPGRADE else SoundCue.BUILD, uiState.value.gameState.settings.sfxMuted)
        hapticsPlayer.perform(HapticCue.MILESTONE, uiState.value.gameState.settings.hapticsMuted)
    }

    fun finishVoyage() {
        val voyage = uiState.value.voyage ?: return
        savedStateHandle[KEY_BODY] = voyage.to.name
        uiState.update { it.copy(voyage = null, selectedBody = voyage.to, atDysonStation = false, isZoomedIn = false) }
    }

    /** Opens the assembly / ignition cinematic for a Dyson Sphere part (including Replay Finale). */
    fun startDysonCinematic(part: ProjectId) {
        if (part !in DysonSphere.parts) return
        selectTab(GameTab.FACTORY)
        uiState.update { it.copy(assembly = part, launch = null, movingFromPad = null) }
    }

    fun finishAssembly() {
        val part = uiState.value.assembly
        uiState.update { it.copy(assembly = null) }
        if (part != null && part in DysonSphere.parts && !uiState.value.gameState.journey.isDone(part)) {
            dispatch(SimInputEvent.DeployDysonPart(part))
        }
    }

    internal fun watchLaunch(project: ProjectId) {
        selectTab(GameTab.FACTORY)
        when (project) {
            in DysonSphere.parts -> uiState.update { it.copy(assembly = project, launch = null, movingFromPad = null) }
            ProjectId.DYSON_STATION_DEPLOY -> travelToStation()
            else -> showOverview()
        }
    }

    fun showOverview() {
        val state = uiState.value
        if (state.isZoomedIn) soundPlayer.play(SoundCue.ZOOM, state.gameState.settings.sfxMuted)
        uiState.update { it.copy(overviewRequests = it.overviewRequests + 1) }
    }

    internal companion object {
        private const val KEY_TAB = "orbit_tab"
        private const val KEY_BODY = "orbit_body"
        private const val KEY_PAD = "orbit_pad"
        private const val KEY_DISTRICT = "orbit_district"
        private const val KEY_SILO = "orbit_silo"

        fun restore(
            handle: SavedStateHandle,
            state: OrbitUiState
        ): OrbitUiState =
            state.copy(
                selectedBody =
                    BodyId.entries.firstOrNull { it.name == handle.get<String>(KEY_BODY) } ?: BodyId.EARTH,
                selectedTab =
                    GameTab.entries.firstOrNull { it.name == handle.get<String>(KEY_TAB) } ?: GameTab.FACTORY,
                selectedPad = handle.get<Int>(KEY_PAD),
                isSiloSelected = handle.get<Boolean>(KEY_SILO) == true,
                selectedDistrict =
                    handle.get<String>(KEY_DISTRICT)?.let { name -> DistrictId.entries.firstOrNull { it.name == name } }
            )
    }
}

private val dysonStationCodes = setOf("STATION", "RING", "COLLECTOR", "SAIL", "COOLING", "CONTROL", "CORE")

internal fun SceneNavigation.afterCodeWorked(code: String) {
    val clean = code.filterNot { it.isWhitespace() }.uppercase()
    if (clean in dysonStationCodes) travelToStation()
}

internal fun SceneNavigation.playPendingDysonIfReady(state: OrbitUiState) {
    val ready = state.gameState.dysonStation.readyToDeploy ?: return
    if (state.assembly == null && !state.isFilm) startDysonCinematic(ready)
}
