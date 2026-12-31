package com.orbitfoundry.app.ui

import android.view.KeyEvent
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.sim.SimInputEvent

/** Space and Esc. While a panel covers the game only Esc acts, so keys never change the game behind it. */
internal fun handleGameShortcut(
    event: KeyEvent,
    viewModel: OrbitViewModel
): Boolean {
    if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
    val overlayOpen = viewModel.uiState.value.activeOverlay != ActiveOverlay.NONE
    return when {
        event.keyCode == KeyEvent.KEYCODE_ESCAPE -> stepBack(viewModel)
        event.keyCode == KeyEvent.KEYCODE_SPACE && !overlayOpen -> {
            viewModel.dispatch(SimInputEvent.TriggerOverdrive)
            true
        }
        else -> false
    }
}

/** Closes the front-most panel, then the selection, then zooms out. Returns false when nothing is left. */
internal fun stepBack(viewModel: OrbitViewModel): Boolean {
    val state = viewModel.uiState.value
    when {
        state.activeOverlay != ActiveOverlay.NONE -> viewModel.dismissOverlay()
        state.movingFromPad != null -> viewModel.navigation.cancelMove()
        state.hasSelection -> viewModel.navigation.clearSelection()
        state.isZoomedIn -> viewModel.navigation.showOverview()
        else -> return false
    }
    return true
}
