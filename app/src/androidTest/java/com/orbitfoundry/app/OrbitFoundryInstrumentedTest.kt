package com.orbitfoundry.app

import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.orbitfoundry.app.ui.OrbitTestTags
import com.orbitfoundry.sim.DisplaySize
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.LossWarning
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.TemperatureUnit
import com.orbitfoundry.sim.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val LOAD_MS = 10_000L

/** Waits for the save to load and closes the "while you were away" card an earlier test may have caused. */
internal fun AndroidComposeTestRule<*, MainActivity>.waitForGame() {
    waitUntil(LOAD_MS) { onAllNodesWithTag(OrbitTestTags.GOAL_PILL).fetchSemanticsNodes().isNotEmpty() }
    if (onAllNodesWithTag(OrbitTestTags.OVERLAY_BACKDROP).fetchSemanticsNodes().isNotEmpty()) {
        onNodeWithTag(OrbitTestTags.OVERLAY_CLOSE_BTN).performClick()
    }
}

@RunWith(AndroidJUnit4::class)
class OrbitFoundryInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun startReady() = composeRule.waitForGame()

    private fun tap(tag: String) = composeRule.onNodeWithTag(tag).performClick()

    private fun tapInPanel(tag: String) = composeRule.onNodeWithTag(tag).performScrollTo().performClick()

    /** Tests share one save, so a pad may still hold what an earlier test built there. */
    private fun clearPad(index: Int) {
        tap(OrbitTestTags.pad(index))
        if (composeRule.onAllNodesWithTag(OrbitTestTags.DISMANTLE_BTN).fetchSemanticsNodes().isNotEmpty()) {
            tapInPanel(OrbitTestTags.DISMANTLE_BTN)
            tapInPanel(OrbitTestTags.DISMANTLE_CONFIRM_BTN)
        }
    }

    @Test
    fun launchesWithTheSceneTheBarAndAGoal() {
        composeRule.onNodeWithTag(OrbitTestTags.TOP_HUD).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.SCENE).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.DATE_SIGN).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.GOAL_PILL).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.PAD_PANEL).assertDoesNotExist()
    }

    @Test
    fun theGoalLeadsToTheRightPlace() {
        clearPad(FIRST_PAD)
        clearPad(LAST_PAD)
        tap(OrbitTestTags.PANEL_CLOSE_BTN)
        tap(OrbitTestTags.GOAL_PILL)
        composeRule.onNodeWithTag(OrbitTestTags.PAD_PANEL).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.buildButton(ModuleType.ORE_EXTRACTOR.name)).assertIsDisplayed()
    }

    @Test
    fun aBuildingCanBeBuiltMovedAndDismantled() {
        val extractor = composeRule.activity.getString(R.string.mod_ore_extractor)
        clearPad(LAST_PAD)
        clearPad(FIRST_PAD)
        tapInPanel(OrbitTestTags.buildButton(ModuleType.ORE_EXTRACTOR.name))
        composeRule.onNodeWithTag(OrbitTestTags.pad(FIRST_PAD)).assertContentDescriptionContains(extractor, true)
        composeRule.onNodeWithTag(OrbitTestTags.BUILDING_NOW).assertExists()

        tapInPanel(OrbitTestTags.MOVE_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.MOVE_BANNER).assertIsDisplayed()
        tap(OrbitTestTags.pad(LAST_PAD))
        composeRule.onNodeWithTag(OrbitTestTags.MOVE_BANNER).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.pad(LAST_PAD)).assertContentDescriptionContains(extractor, true)

        tapInPanel(OrbitTestTags.DISMANTLE_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.DISMANTLE_REFUND).assertExists()
        tapInPanel(OrbitTestTags.KEEP_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.DISMANTLE_REPORT).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.pad(LAST_PAD)).assertContentDescriptionContains(extractor, true)
        tapInPanel(OrbitTestTags.DISMANTLE_BTN)
        tapInPanel(OrbitTestTags.DISMANTLE_CONFIRM_BTN)
        val empty = composeRule.activity.getString(R.string.pad_empty)
        composeRule.onNodeWithTag(OrbitTestTags.pad(LAST_PAD)).assertContentDescriptionContains(empty, true)
    }

    @Test
    fun theTemperatureStaysInViewWhileBuilding() {
        clearPad(FIRST_PAD)
        val types = ModuleType.entries.map { OrbitTestTags.buildButton(it.name) }
        val last = types.last { composeRule.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag(last).performScrollTo()
        composeRule.onNodeWithTag(OrbitTestTags.THERMOMETER).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.PLANET_POWER).assertIsDisplayed()
    }

    @Test
    fun aClosedDistrictShowsItsPrice() {
        tap(OrbitTestTags.district(DistrictId.EARTH_FOUNDRY_ROW))
        composeRule.onNodeWithTag(OrbitTestTags.DISTRICT_PANEL).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.THERMOMETER).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.OPEN_DISTRICT_BTN).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun theSiloOpensFromTheSceneAndTheBarAndItsSpaceCanBeSplit() {
        tap(OrbitTestTags.SILO)
        composeRule.onNodeWithTag(OrbitTestTags.SILO_PANEL).assertIsDisplayed()
        composeRule
            .onNodeWithTag(OrbitTestTags.spaceSlider(ResourceType.ORE.name))
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.25f) }
        tap(OrbitTestTags.SILO_CANCEL_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.SILO_CONFIRM_BTN).assertDoesNotExist()
        tapInPanel(OrbitTestTags.spaceLock(ResourceType.ORE.name))
        composeRule.onNodeWithTag(OrbitTestTags.spaceSlider(ResourceType.ORE.name)).assertIsNotEnabled()
        tapInPanel(OrbitTestTags.spaceLock(ResourceType.ORE.name))
        composeRule
            .onNodeWithTag(OrbitTestTags.spaceSlider(ResourceType.ORE.name))
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.25f) }
        tap(OrbitTestTags.SILO_CONFIRM_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.SILO_LOSS_CONFIRM_BTN).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.SILO_CONFIRM_BTN).assertDoesNotExist()
        tapInPanel(OrbitTestTags.SILO_EVEN_BTN)
        tap(OrbitTestTags.SILO_CONFIRM_BTN)
        tap(OrbitTestTags.PANEL_CLOSE_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.SILO_PANEL).assertDoesNotExist()
        tap(OrbitTestTags.stockChip(ResourceType.ORE.name))
        composeRule.onNodeWithTag(OrbitTestTags.SILO_PANEL).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.POWER_METER).assertIsDisplayed()
    }

    @Test
    fun settingsChangeThemeSizeAndUnits() {
        tap(OrbitTestTags.SETTINGS_BTN)
        for (theme in ThemeId.entries) tapInPanel(OrbitTestTags.settingButton(theme))
        for (size in DisplaySize.entries) tapInPanel(OrbitTestTags.settingButton(size))
        tapInPanel(OrbitTestTags.settingButton(DisplaySize.MEDIUM))
        for (unit in TemperatureUnit.entries) tapInPanel(OrbitTestTags.settingButton(unit))
        composeRule.onNodeWithTag(OrbitTestTags.settingButton(TemperatureUnit.CELSIUS)).assertIsSelected()
        tapInPanel(OrbitTestTags.settingButton(NumberFormatMode.SCIENTIFIC))
        for (warning in LossWarning.entries) tapInPanel(OrbitTestTags.settingButton(warning))
        composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_CLOSE_BTN).performScrollTo().performClick()
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertDoesNotExist()
    }

    @Test
    fun crewMessagesCanBeReadAgainAndTurnedOff() {
        tap(OrbitTestTags.SETTINGS_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.CREW_SWITCH).performScrollTo().assertIsOn().performClick()
        composeRule.onNodeWithTag(OrbitTestTags.CREW_SWITCH).assertIsOff().performClick()
        tapInPanel(OrbitTestTags.CREW_LOG_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.CREW_LOG).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.BACK_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.CREW_LOG).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.BACK_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertDoesNotExist()
    }

    @Test
    fun aCodeClosesTheSettingsOnlyWhenItWorks() {
        tap(OrbitTestTags.SETTINGS_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.CODE_FIELD).performScrollTo().performTextInput("NOPE")
        tapInPanel(OrbitTestTags.CODE_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertExists()
        composeRule.onNodeWithTag(OrbitTestTags.CODE_FIELD).performScrollTo().performTextReplacement("hour")
        tapInPanel(OrbitTestTags.CODE_BTN)
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertDoesNotExist()
    }

    @Test
    fun anOpenDistrictCanBePushed() {
        tap(OrbitTestTags.district(DistrictId.EARTH_QUARRY))
        composeRule.onNodeWithTag(OrbitTestTags.DISTRICT_OVERDRIVE_BTN).performScrollTo().performClick()
        composeRule.onNodeWithTag(OrbitTestTags.DISTRICT_OVERDRIVE_BTN).assertIsNotEnabled()
    }

    @Test
    fun manifestMeetsPlayDesktopRequirements() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packageManager = context.packageManager
        val appInfo = packageManager.getApplicationInfo(context.packageName, 0)
        assertEquals(ApplicationInfo.CATEGORY_GAME, appInfo.category)

        val packageInfo =
            packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_ACTIVITIES or PackageManager.GET_CONFIGURATIONS
            )
        val mainActivity = packageInfo.activities?.first { it.name.endsWith("MainActivity") }
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, mainActivity?.screenOrientation)

        val requiredFeatures =
            packageInfo.reqFeatures
                ?.filter { (it.flags and FeatureInfo.FLAG_REQUIRED) != 0 }
                ?.mapNotNull { it.name }
                .orEmpty()
        assertFalse(PackageManager.FEATURE_TOUCHSCREEN in requiredFeatures)
        assertFalse(PC_FEATURE in requiredFeatures)
    }

    companion object {
        private const val FIRST_PAD = 1
        private const val LAST_PAD = 3
        private const val PC_FEATURE = "android.hardware.type.pc"
    }
}
