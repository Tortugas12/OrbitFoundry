package com.orbitfoundry.app

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.orbitfoundry.app.ui.OrbitTestTags
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class InputAndLayoutInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun startReady() = composeRule.waitForGame()

    private fun pressKey(keyCode: Int) {
        // A resumed activity can still be waiting for window focus, and Android drops keys sent before it arrives.
        composeRule.waitUntil(WAIT_MS) { composeRule.activity.hasWindowFocus() }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(keyCode)
        composeRule.waitForIdle()
    }

    private fun assertZoomedIn(expected: Boolean) {
        val shown = composeRule.onAllNodesWithTag(OrbitTestTags.OVERVIEW_BTN)
        composeRule.waitUntil(WAIT_MS) { shown.fetchSemanticsNodes().isNotEmpty() == expected }
    }

    @Test
    fun escapeClosesTheFrontMostThingFirst() {
        composeRule.onNodeWithTag(OrbitTestTags.pad(FREE_PAD)).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.PAD_PANEL).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertIsDisplayed()
        pressKey(KeyEvent.KEYCODE_ESCAPE)
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.PAD_PANEL).assertIsDisplayed()
        pressKey(KeyEvent.KEYCODE_ESCAPE)
        composeRule.onNodeWithTag(OrbitTestTags.PAD_PANEL).assertDoesNotExist()
    }

    @Test
    fun spaceStartsOverdriveEvenAfterTabMovedFocus() {
        val idleLabel = composeRule.activity.getString(R.string.action_overdrive)
        pressKey(KeyEvent.KEYCODE_TAB)
        pressKey(KeyEvent.KEYCODE_SPACE)
        composeRule.waitUntil(WAIT_MS) {
            composeRule.onAllNodesWithText(idleLabel).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun enterOpensTheFocusedPad() {
        val pad = composeRule.onNodeWithTag(OrbitTestTags.pad(FREE_PAD))
        // Leaves touch mode, in which nothing takes focus.
        pressKey(KeyEvent.KEYCODE_TAB)
        pad.performSemanticsAction(SemanticsActions.RequestFocus)
        pad.assertIsFocused()
        pressKey(KeyEvent.KEYCODE_ENTER)
        composeRule.onNodeWithTag(OrbitTestTags.PAD_PANEL).assertIsDisplayed()
    }

    @Test
    fun backStillClosesTheSettingsAfterTypingInThem() {
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.CODE_FIELD).performScrollTo().performClick()
        composeRule.onNodeWithTag(OrbitTestTags.CODE_FIELD).assertIsFocused()
        // The keyboard on the screen takes a press for itself, and more while it is still moving.
        repeat(MOST_PRESSES) {
            val menu = composeRule.onAllNodesWithTag(OrbitTestTags.OVERLAY_BACKDROP)
            if (menu.fetchSemanticsNodes().isNotEmpty()) {
                pressKey(KeyEvent.KEYCODE_BACK)
                SystemClock.sleep(PRESS_PAUSE_MS)
            }
        }
        composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_BACKDROP).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.SCENE).assertIsDisplayed()
    }

    @Test
    fun backClosesPanelInsteadOfLeavingTheGame() {
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_BACKDROP).assertIsDisplayed()
        pressKey(KeyEvent.KEYCODE_BACK)
        composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_BACKDROP).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.SCENE).assertIsDisplayed()
    }

    @Test
    fun pinchAndWheelZoomAndTheButtonReturnsToTheOverview() {
        val scene = composeRule.onNodeWithTag(OrbitTestTags.SCENE)
        assertZoomedIn(false)
        scene.performTouchInput {
            pinch(
                start0 = center - Offset(width * NARROW, 0f),
                end0 = center - Offset(width * WIDE, 0f),
                start1 = center + Offset(width * NARROW, 0f),
                end1 = center + Offset(width * WIDE, 0f)
            )
        }
        assertZoomedIn(true)
        composeRule.onNodeWithTag(OrbitTestTags.OVERVIEW_BTN).performClick()
        assertZoomedIn(false)
        scene.performMouseInput {
            moveTo(center)
            scroll(-WHEEL_NOTCHES)
        }
        assertZoomedIn(true)
        scene.performMouseInput {
            moveTo(center)
            scroll(WHEEL_NOTCHES)
        }
        assertZoomedIn(false)
    }

    @Test
    fun draggingIsNotATap() {
        composeRule.onNodeWithTag(OrbitTestTags.SCENE).performTouchInput { swipeRight() }
        composeRule.onNodeWithTag(OrbitTestTags.PAD_PANEL).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.DISTRICT_PANEL).assertDoesNotExist()
    }

    companion object {
        private const val WAIT_MS = 10_000L
        private const val MOST_PRESSES = 4
        private const val PRESS_PAUSE_MS = 1_000L
        private const val FREE_PAD = 1
        private const val WIDE = 0.4f
        private const val NARROW = 0.1f
        private const val WHEEL_NOTCHES = 3f
    }
}
