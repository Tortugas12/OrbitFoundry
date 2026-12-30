package com.orbitfoundry.app

import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.orbitfoundry.app.ui.OrbitTestTags
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.ui.canvas.SolarSystemGeometry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class InputAndLayoutInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun pressKey(keyCode: Int) {
        // A resumed activity can still be waiting for window focus, and Android drops keys sent before it arrives.
        composeRule.waitUntil(FOCUS_TIMEOUT_MS) { composeRule.activity.hasWindowFocus() }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(keyCode)
        composeRule.waitForIdle()
    }

    private fun assertRing() = composeRule.onNodeWithTag(OrbitTestTags.PLANET_RING_VIEW).assertIsDisplayed()

    private fun assertSystem() = composeRule.onNodeWithTag(OrbitTestTags.SOLAR_SYSTEM_VIEW).assertIsDisplayed()

    @Test
    fun escapeClosesPanelThenZoomsOutAndNumberKeyFocusesBody() {
        composeRule.onNodeWithTag(OrbitTestTags.NAV_SETTINGS_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertIsDisplayed()
        pressKey(KeyEvent.KEYCODE_ESCAPE)
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertDoesNotExist()
        assertRing()
        pressKey(KeyEvent.KEYCODE_ESCAPE)
        assertSystem()
        pressKey(KeyEvent.KEYCODE_2)
        composeRule.onNodeWithTag(OrbitTestTags.ZOOM_TOGGLE_BTN).performClick()
        assertRing()
        val moon = composeRule.activity.getString(R.string.body_moon)
        assertTrue(composeRule.onAllNodesWithText(moon).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun spaceStartsOverdriveEvenAfterTabMovedFocus() {
        val idleLabel = composeRule.activity.getString(R.string.action_overdrive)
        pressKey(KeyEvent.KEYCODE_TAB)
        // Input is ignored until the save has loaded, so keep trying for a moment.
        composeRule.waitUntil(LOAD_TIMEOUT_MS) {
            pressKey(KeyEvent.KEYCODE_SPACE)
            composeRule.onAllNodesWithText(idleLabel).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun backClosesPanelInsteadOfLeavingTheGame() {
        composeRule.onNodeWithTag(OrbitTestTags.NAV_ROUTES_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_BACKDROP).assertIsDisplayed()
        pressKey(KeyEvent.KEYCODE_BACK)
        composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_BACKDROP).assertDoesNotExist()
        assertRing()
    }

    @Test
    fun pinchAndWheelZoomBetweenTheTwoLevels() {
        composeRule.onNodeWithTag(OrbitTestTags.PLANET_RING_CANVAS).performTouchInput {
            pinch(
                start0 = center - Offset(width * WIDE, 0f),
                end0 = center - Offset(width * NARROW, 0f),
                start1 = center + Offset(width * WIDE, 0f),
                end1 = center + Offset(width * NARROW, 0f)
            )
        }
        assertSystem()
        composeRule.onNodeWithTag(OrbitTestTags.SOLAR_SYSTEM_CANVAS).performMouseInput {
            moveTo(center)
            scroll(-1f)
        }
        assertRing()
        composeRule.onNodeWithTag(OrbitTestTags.PLANET_RING_CANVAS).performMouseInput {
            moveTo(center)
            scroll(1f)
        }
        assertSystem()
    }

    @Test
    fun dragPansWithoutLeavingTheRing() {
        composeRule.onNodeWithTag(OrbitTestTags.PLANET_RING_CANVAS).performTouchInput { swipeRight() }
        assertRing()
        composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_BACKDROP).assertDoesNotExist()
    }

    @Test
    fun rightClickOnLockedBodyOpensItsInspector() {
        composeRule.onNodeWithTag(OrbitTestTags.ZOOM_TOGGLE_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.SOLAR_SYSTEM_CANVAS).performMouseInput {
            val layout =
                SolarSystemGeometry.computeLayout(
                    Size(width.toFloat(), height.toFloat())
                )
            rightClick(layout.nodes.first { it.bodyId == BodyId.MOON }.center)
        }
        composeRule.onNodeWithTag(OrbitTestTags.INSPECTOR_PANEL).assertIsDisplayed()
        // On wide windows the hover tooltip shows the same description, so there can be two.
        val moonDescription = composeRule.activity.getString(R.string.body_moon_desc)
        assertTrue(composeRule.onAllNodesWithText(moonDescription).fetchSemanticsNodes().isNotEmpty())
    }

    companion object {
        private const val FOCUS_TIMEOUT_MS = 10_000L
        private const val LOAD_TIMEOUT_MS = 10_000L
        private const val WIDE = 0.4f
        private const val NARROW = 0.1f
    }
}
