package com.orbitfoundry.app.ui

import android.view.KeyEvent
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.ZoomLevel
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.SimInputEvent

/**
 * Space, 1-5 and Esc. While a panel is open only Esc acts, so keys never change the game behind it. The perk choice
 * after a jump counts as a panel that has to be answered.
 */
internal fun handleGameShortcut(
    event: KeyEvent,
    viewModel: OrbitViewModel
): Boolean {
    if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
    val state = viewModel.uiState.value
    val panelOpen = state.activeOverlay != ActiveOverlay.NONE || state.gameState.pendingFtlPerkChoice
    val body = bodyForKey(event.keyCode)
    return when {
        event.keyCode == KeyEvent.KEYCODE_ESCAPE -> stepBack(viewModel)
        panelOpen -> false
        event.keyCode == KeyEvent.KEYCODE_SPACE -> {
            viewModel.dispatch(SimInputEvent.TriggerOverdrive)
            true
        }
        body != null -> {
            viewModel.focusBody(body)
            true
        }
        else -> false
    }
}

private fun bodyForKey(keyCode: Int): BodyId? =
    when (keyCode) {
        KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> BodyId.EARTH
        KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> BodyId.MOON
        KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> BodyId.MARS
        KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> BodyId.ASTEROID_BELT
        KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> BodyId.EUROPA
        else -> null
    }

/** Closes the front-most panel, then the slot selection, then zooms out. Returns false when nothing is left. */
internal fun stepBack(viewModel: OrbitViewModel): Boolean {
    val state = viewModel.uiState.value
    when {
        state.activeOverlay != ActiveOverlay.NONE -> viewModel.dismissOverlay()
        state.gameState.pendingFtlPerkChoice -> return true
        state.movingFromSlot != null -> viewModel.setMovingSlot(null)
        state.selectedSlotIndex != null -> viewModel.selectSlot(null)
        state.zoomLevel == ZoomLevel.PLANET_RING -> viewModel.setZoomLevel(ZoomLevel.SOLAR_SYSTEM)
        else -> return false
    }
    return true
}
