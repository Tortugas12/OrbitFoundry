package com.orbitfoundry.app

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.orbitfoundry.app.ui.OrbitTestTags
import com.orbitfoundry.app.ui.SphereScreen
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.ui.theme.OrbitFoundryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The film alone, with a state of its own, so that the save the other tests share stays as it is. */
@RunWith(AndroidJUnit4::class)
class SphereInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun theFinaleCanBeSkippedToItsCardAndEndsWithAButton() {
        val events = listOf(SimInputEvent.EnterCode("SPHERE"), SimInputEvent.LaunchProject(ProjectId.DYSON_CORE))
        val state = SimulationEngine.step(SimulationEngine.createInitialState(), 0.0, events).state
        var timesDone = 0
        // As behind an open menu. Otherwise the test clock plays the whole film before anybody can skip it.
        var isWaiting by mutableStateOf(true)
        composeRule.waitForGame()
        composeRule.runOnUiThread {
            composeRule.activity.setContent {
                OrbitFoundryTheme {
                    SphereScreen(state, ProjectId.DYSON_CORE, displayScale = 1f, isWaiting) { timesDone += 1 }
                }
            }
        }
        composeRule.onNodeWithTag(OrbitTestTags.TO_BE_CONTINUED).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.VOYAGE_SKIP_BTN).assertIsDisplayed().performClick()
        composeRule.runOnUiThread { isWaiting = false }
        composeRule.onNodeWithTag(OrbitTestTags.TO_BE_CONTINUED).assertIsDisplayed()
        assertEquals("the card stays until the player goes on", 0, timesDone)
        composeRule.onNodeWithTag(OrbitTestTags.FINALE_BTN).performScrollTo()
            .assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, timesDone)
    }
}
