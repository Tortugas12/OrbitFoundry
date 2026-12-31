package com.orbitfoundry.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.orbitfoundry.app.ui.GameTabs
import com.orbitfoundry.app.ui.OrbitTestTags
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.TabEntry
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.SimulationEngine
import com.orbitfoundry.ui.theme.OrbitFoundryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The tabs alone, with a state of their own, so that the save the other tests share stays as it is. */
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
        onSelect: (TabEntry) -> Unit = {}
    ) {
        composeRule.waitForGame()
        composeRule.runOnUiThread {
            composeRule.activity.setContent {
                OrbitFoundryTheme { GameTabs(state, world, GameTab.FACTORY, onSelect) }
            }
        }
    }

    private fun world(id: BodyId) = composeRule.onNodeWithTag(OrbitTestTags.tab(TabEntry(GameTab.FACTORY, id)))

    @Test
    fun manyWorldsShareOneTab() {
        val picked = mutableListOf<TabEntry>()
        show(after("BELT"), BodyId.BELT) { picked += it }
        world(BodyId.MARS).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.WORLD_SWITCH).assertIsDisplayed().performClick()
        world(BodyId.BELT).assertIsSelected()
        world(BodyId.MARS).assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        world(BodyId.MARS).assertDoesNotExist()
        assertEquals(listOf(TabEntry(GameTab.FACTORY, BodyId.MARS)), picked)
    }

    @Test
    fun aFewWorldsHaveTheirOwnTabs() {
        show(after("MARS"), BodyId.MARS)
        composeRule.onNodeWithTag(OrbitTestTags.WORLD_SWITCH).assertDoesNotExist()
        world(BodyId.MARS).assertIsSelected()
        world(BodyId.EARTH).assertIsDisplayed()
    }
}
