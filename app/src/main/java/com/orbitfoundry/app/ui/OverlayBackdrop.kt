package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Scrim behind a panel. It takes keyboard focus on opening and keeps Tab inside until the panel closes. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun OverlayBackdrop(
    onDismiss: () -> Unit,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val latestDismiss by rememberUpdatedState(onDismiss)
    val focusRequester = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    // With touch the focus would go to a text field and call up the keyboard.
    LaunchedEffect(Unit) { if (inputMode.inputMode == InputMode.Keyboard) focusRequester.requestFocus() }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag(OrbitTestTags.OVERLAY_BACKDROP)
                .background(tokens.background.copy(alpha = 0.72f))
                .pointerInput(Unit) { detectTapGestures { latestDismiss() } }
                .padding(16.dp),
        contentAlignment = contentAlignment
    ) {
        Box(
            modifier =
                Modifier
                    // Swallows taps on the panel itself so they do not reach the scrim.
                    .pointerInput(Unit) { detectTapGestures {} }
                    .focusRequester(focusRequester)
                    // Tab stays inside. Back has to get through, or it could not close the menu.
                    .focusProperties {
                        exit = { if (it == FocusDirection.Exit) FocusRequester.Default else FocusRequester.Cancel }
                    }
                    .focusGroup()
        ) {
            content()
        }
    }
}
