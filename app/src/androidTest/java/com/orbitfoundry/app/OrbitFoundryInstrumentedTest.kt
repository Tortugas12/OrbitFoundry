package com.orbitfoundry.app

import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.orbitfoundry.app.ui.OrbitTestTags
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrbitFoundryInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchesWithHudAndDiegeticFtueAndTogglesZoom() {
        composeRule.onNodeWithTag(OrbitTestTags.TOP_HUD).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.PLANET_RING_VIEW).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.FTUE_BANNER).assertIsDisplayed()

        composeRule.onNodeWithTag(OrbitTestTags.ZOOM_TOGGLE_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.SOLAR_SYSTEM_VIEW).assertIsDisplayed()

        composeRule.onNodeWithTag(OrbitTestTags.ZOOM_TOGGLE_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.PLANET_RING_VIEW).assertIsDisplayed()
    }

    @Test
    fun buildAndDismantleFlowAndSuppressesBottomDockWhenOverlayOpen() {
        composeRule.onNodeWithTag(OrbitTestTags.slotChip(1)).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.INSPECTOR_PANEL).assertIsDisplayed()
        composeRule
            .onNodeWithTag(OrbitTestTags.buildButton(ModuleType.ORE_EXTRACTOR.name))
            .performScrollTo()
            .performClick()
        composeRule
            .onNodeWithTag(OrbitTestTags.DISMANTLE_BTN)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.DISMANTLE_BTN).performClick()

        // Close inspector on compact or leave open on expanded, then check Settings hides bottom dock.
        val closeNodes = composeRule.onAllNodes(hasTestTag(OrbitTestTags.OVERLAY_CLOSE_BTN))
        if (closeNodes.fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_CLOSE_BTN).performClick()
        }
        composeRule.onNodeWithTag(OrbitTestTags.NAV_SETTINGS_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.SETTINGS_PANEL).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.BOTTOM_DOCK).assertDoesNotExist()
        composeRule
            .onNodeWithTag(OrbitTestTags.themeButton(ThemeId.OLED_NEON.name))
            .performScrollTo()
            .performClick()
        composeRule
            .onNodeWithTag(OrbitTestTags.formatButton(NumberFormatMode.SCIENTIFIC.name))
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_CLOSE_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.BOTTOM_DOCK).assertIsDisplayed()
    }

    @Test
    fun buildMenuPreviewsLinksAndAModuleCanBeMoved() {
        composeRule.onNodeWithTag(OrbitTestTags.slotChip(1)).performClick()
        val extractor = OrbitTestTags.buildButton(ModuleType.ORE_EXTRACTOR.name)
        composeRule.onNodeWithTag(extractor).performScrollTo().performClick()
        closeInspectorIfModal()

        // A smelter beside the extractor is fed by it; one two slots away is not.
        val smelterPreview = OrbitTestTags.linkPreview(ModuleType.ALLOY_SMELTER.name)
        composeRule.onNodeWithTag(OrbitTestTags.slotChip(2)).performClick()
        composeRule.onNodeWithTag(smelterPreview, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        closeInspectorIfModal()
        composeRule.onNodeWithTag(OrbitTestTags.slotChip(3)).performScrollTo().performClick()
        composeRule.onNodeWithTag(smelterPreview, useUnmergedTree = true).assertDoesNotExist()
        closeInspectorIfModal()

        composeRule.onNodeWithTag(OrbitTestTags.slotChip(1)).performScrollTo().performClick()
        composeRule.onNodeWithTag(OrbitTestTags.MOVE_BTN).performScrollTo().performClick()
        composeRule.onNodeWithTag(OrbitTestTags.MOVE_BANNER).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbitTestTags.slotChip(2)).performScrollTo().performClick()
        composeRule.onNodeWithTag(OrbitTestTags.MOVE_BANNER).assertDoesNotExist()
        val extractorName = composeRule.activity.getString(R.string.mod_ore_extractor)
        composeRule.onNodeWithTag(OrbitTestTags.slotChip(2)).assertTextContains(extractorName, substring = true)
    }

    @Test
    fun dysonPanelListsTheMilestones() {
        composeRule.onNodeWithTag(OrbitTestTags.NAV_DYSON_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.DYSON_MILESTONES).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun techPanelListsTheBreakthroughs() {
        composeRule.onNodeWithTag(OrbitTestTags.NAV_TECH_BTN).performClick()
        composeRule.onNodeWithTag(OrbitTestTags.BREAKTHROUGH_LIST).performScrollTo().assertIsDisplayed()
    }

    private fun closeInspectorIfModal() {
        val closeNodes = composeRule.onAllNodes(hasTestTag(OrbitTestTags.OVERLAY_CLOSE_BTN))
        if (closeNodes.fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag(OrbitTestTags.OVERLAY_CLOSE_BTN).performClick()
        }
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
        private const val PC_FEATURE = "android.hardware.type.pc"
    }
}
