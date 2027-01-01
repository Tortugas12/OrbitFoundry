package com.orbitfoundry.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.orbitfoundry.app.ui.GameTabs
import com.orbitfoundry.app.ui.OrbitTestTags
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.ui.theme.OrbitFoundryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies the decluttered top bar shows only the current planet plus Solar System and Research. */
@RunWith(AndroidJUnit4::class)
class WorldSwitchInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun after(code: String): GameState =
        SimulationEngine
            .step(SimulationEngine.createInitialState(), 0.0, listOf(SimInputEvent.EnterCode(code)))
            .state

    private fun show(
        state: GameState,
        world: BodyId,
        selected: GameTab = GameTab.FACTORY,
        onSelect: (GameTab) -> Unit = {}
    ) {
        composeRule.waitForGame()
        composeRule.runOnUiThread {
            composeRule.activity.setContent {
                OrbitFoundryTheme { GameTabs(state, world, selected, onSelect) }
            }
        }
    }

    @Test
    fun showsOnlyCurrentPlanetNameAndSolarSystem() {
        val picked = mutableListOf<GameTab>()
        show(after("BELT"), BodyId.BELT) { picked += it }
        composeRule.onNodeWithTag(OrbitTestTags.tab(GameTab.FACTORY)).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText("Mars").assertDoesNotExist()
        composeRule.onNodeWithText("Earth").assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.tab(GameTab.SOLAR_SYSTEM)).assertIsDisplayed().performClick()
        assertEquals(listOf(GameTab.SOLAR_SYSTEM), picked)
    }

    @Test
    fun showsCurrentPlanetNameFromTheStart() {
        show(SimulationEngine.createInitialState(), BodyId.EARTH)
        composeRule.onNodeWithTag(OrbitTestTags.tab(GameTab.FACTORY)).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag(OrbitTestTags.tab(GameTab.SOLAR_SYSTEM)).assertDoesNotExist()
    }
}
