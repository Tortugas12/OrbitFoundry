package com.orbitfoundry.app.ui

import android.view.KeyEvent
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.TabEntry
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.Overdrive
import com.orbitfoundry.sim.SimInputEvent

/** Space, C, the number of a tab, and Esc. While a panel covers the game only Esc acts, so keys never change the game behind it. */
internal fun handleGameShortcut(
    event: KeyEvent,
    viewModel: OrbitViewModel
): Boolean {
    val state = viewModel.uiState.value
    val isNew = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
    // A trip has keys of its own.
    if (!isNew || state.voyage != null) return false
    val overlayOpen = state.activeOverlay != ActiveOverlay.NONE
    val canCatch = state.gameState.supply.flight != null && state.selectedBody == BodyId.EARTH && !overlayOpen
    return when {
        event.keyCode == KeyEvent.KEYCODE_ESCAPE -> stepBack(viewModel)
        event.keyCode == KeyEvent.KEYCODE_SPACE && !overlayOpen -> {
            pushSelectedDistrict(viewModel)
            true
        }
        event.keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 && !overlayOpen ->
            openTab(event.keyCode - KeyEvent.KEYCODE_1, viewModel)
        event.keyCode == KeyEvent.KEYCODE_C && canCatch -> {
            viewModel.dispatch(SimInputEvent.CatchSupplyShuttle)
            true
        }
        else -> false
    }
}

private fun openTab(
    place: Int,
    viewModel: OrbitViewModel
): Boolean {
    val entry = TabEntry.available(viewModel.uiState.value.gameState).getOrNull(place) ?: return false
    viewModel.navigation.selectEntry(entry)
    return true
}

/** Overdrive for the district the player is looking at, or for the one that gets the most out of it. */
internal fun pushSelectedDistrict(viewModel: OrbitViewModel) {
    val state = viewModel.uiState.value
    val body = state.gameState.body(state.selectedBody)
    val chosen = state.selectedDistrict ?: state.selectedPad?.let { Districts.districtOf(body.id, it) }
    val district = chosen?.takeIf { it in body.openDistricts } ?: Overdrive.suggested(state.gameState, body.id)
    viewModel.dispatch(SimInputEvent.TriggerOverdrive(district))
}

/**
 * One step back: to the menu that the front-most one was opened from, or else it closes. After the menus come the tab
 * and the close-up view. Returns false when nothing is left.
 */
internal fun stepBack(viewModel: OrbitViewModel): Boolean {
    val state = viewModel.uiState.value
    when {
        state.overlayBehind != ActiveOverlay.NONE -> viewModel.openOverlay(state.overlayBehind)
        state.activeOverlay != ActiveOverlay.NONE -> viewModel.dismissOverlay()
        state.movingFromPad != null -> viewModel.navigation.cancelMove()
        state.hasSelection -> viewModel.navigation.clearSelection()
        state.tab != GameTab.FACTORY -> {
            viewModel.navigation.selectTab(GameTab.FACTORY)
            state.padBehind?.let { viewModel.navigation.selectPad(it) }
        }
        state.isZoomedIn -> viewModel.navigation.showOverview()
        else -> return false
    }
    return true
}
