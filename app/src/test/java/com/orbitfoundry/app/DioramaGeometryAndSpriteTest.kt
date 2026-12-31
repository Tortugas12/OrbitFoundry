package com.orbitfoundry.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.orbitfoundry.app.ui.raisedSlot
import com.orbitfoundry.app.ui.reconcileSlotCountDisplay
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThemeId
import com.orbitfoundry.ui.diorama.BuildingSpriteResolver
import com.orbitfoundry.ui.diorama.BuildingTier
import com.orbitfoundry.ui.diorama.DioramaGeometry
import com.orbitfoundry.ui.diorama.shouldShowDioramaStatusBadge
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DioramaGeometryAndSpriteTest {
    @Test
    fun buildingTierMapsLevelsOneThroughTenAcrossThreeTiers() {
        assertEquals(BuildingTier.TIER_1, BuildingTier.forLevel(1))
        assertEquals(BuildingTier.TIER_1, BuildingTier.forLevel(3))
        assertEquals(BuildingTier.TIER_2, BuildingTier.forLevel(4))
        assertEquals(BuildingTier.TIER_2, BuildingTier.forLevel(7))
        assertEquals(BuildingTier.TIER_3, BuildingTier.forLevel(8))
        assertEquals(BuildingTier.TIER_3, BuildingTier.forLevel(10))
    }

    @Test
    fun spriteResolverEmitsCanonicalBldKeysForAllModulesAndTiers() {
        assertEquals(
            "bld_extractor_t1",
            BuildingSpriteResolver.drawableKey(ModuleType.ORE_EXTRACTOR, BuildingTier.TIER_1)
        )
        assertEquals(
            "bld_smelter_t2",
            BuildingSpriteResolver.drawableKey(ModuleType.ALLOY_SMELTER, BuildingTier.TIER_2)
        )
        assertEquals(
            "bld_launch_pad_t3",
            BuildingSpriteResolver.drawableKey(ModuleType.LAUNCH_PAD, BuildingTier.TIER_3)
        )
        for (mod in ModuleType.entries) {
            for (tier in BuildingTier.entries) {
                val key = BuildingSpriteResolver.drawableKey(mod, tier)
                assertTrue("Invalid sprite key $key", key.startsWith("bld_") && key.endsWith("_t${tier.tierNumber}"))
            }
        }
    }

    @Test
    fun artPackBackdropsAndPlanetSpritesResolveForEveryBodyAndModule() {
        assertEquals("bg_earth_horizon", BuildingSpriteResolver.backdropKey(BodyId.EARTH))
        assertEquals("bg_moon_horizon", BuildingSpriteResolver.backdropKey(BodyId.MOON))
        assertEquals("bg_mars_horizon", BuildingSpriteResolver.backdropKey(BodyId.MARS))
        assertEquals("bg_belt_horizon", BuildingSpriteResolver.backdropKey(BodyId.ASTEROID_BELT))
        assertEquals("bg_europa_horizon", BuildingSpriteResolver.backdropKey(BodyId.EUROPA))

        for (bodyId in BodyId.entries) {
            assertNotEquals("Missing backdrop res for $bodyId", 0, BuildingSpriteResolver.backdropResId(bodyId))
            for (moduleType in ModuleType.entries) {
                val key = BuildingSpriteResolver.drawableKey(bodyId, moduleType)
                val expectedPrefix = "bld_${BuildingSpriteResolver.planetKey(bodyId)}_"
                assertTrue("Unexpected key $key", key.startsWith(expectedPrefix))
                assertNotEquals(
                    "Missing sprite res for $bodyId / $moduleType",
                    0,
                    BuildingSpriteResolver.resolveDrawableResId(bodyId, moduleType)
                )
                assertTrue(
                    BuildingSpriteResolver.fallbackDrawableKey(moduleType).startsWith("bld_earth_")
                )
            }
        }
    }

    @Test
    fun dioramaHitTestingIsAccurateAcrossViewportSizesAndSlotCounts() {
        val viewports = listOf(Size(411f, 800f), Size(720f, 960f), Size(1280f, 800f))
        for (size in viewports) {
            for (slots in listOf(6, 8, 12, 18)) {
                val layout = DioramaGeometry.computeLayout(size, slots)
                assertEquals(slots, layout.slotCenters.size)
                assertTrue(layout.roadSegments.isNotEmpty())
                for ((idx, center) in layout.slotCenters.withIndex()) {
                    val hit = DioramaGeometry.hitTestSlot(layout, center)
                    assertNotNull("Expected hit at slot $idx for $size", hit)
                    assertEquals(idx, hit)
                }
                // Sky top-left corner should not hit any ground building
                assertNull(DioramaGeometry.hitTestSlot(layout, Offset(4f, 4f)))
            }
        }
    }

    @Test
    fun ringNeighborsStandCloserTogetherThanSlotsDoOnAverage() {
        val layout = DioramaGeometry.computeLayout(Size(411f, 735f), 18)
        val centers = layout.slotCenters
        val steps = centers.indices.map { (centers[it] - centers[(it + 1) % centers.size]).getDistance() }
        val all = centers.flatMap { a -> centers.map { b -> (a - b).getDistance() } }.filter { it > 0f }
        assertTrue("Links would cross the campus: $steps", steps.max() < all.average() * 1.2)
        assertTrue("Buildings overlap", all.min() > layout.slotRadius * 1.9f)
    }

    @Test
    fun compactViewportEnforcesNonOverlappingSlotSpacingAtMaxCapacity() {
        val layout = DioramaGeometry.computeLayout(Size(360f, 560f), 18)
        val centers = layout.slotCenters
        val all = centers.flatMap { a -> centers.map { b -> (a - b).getDistance() } }.filter { it > 0f }
        assertTrue("Buildings overlap on compact viewport", all.min() >= layout.slotRadius * 2.0f)
    }

    @Test
    fun slotCountDisplayClampsOverflowingCountsToActiveMaxCapacity() {
        assertEquals(12 to 12, reconcileSlotCountDisplay(slotCount = 18, maxSlots = 12))
        assertEquals(8 to 12, reconcileSlotCountDisplay(slotCount = 8, maxSlots = 12))
        assertEquals(0 to 0, reconcileSlotCountDisplay(slotCount = -2, maxSlots = -1))
    }

    @Test
    fun statusBadgeOnlyShowsForActionableStates() {
        assertFalse(shouldShowDioramaStatusBadge(StatusHealth.BALANCED, upgradeReady = false))
        assertTrue(shouldShowDioramaStatusBadge(StatusHealth.BALANCED, upgradeReady = true))
        assertTrue(shouldShowDioramaStatusBadge(StatusHealth.POWER_SOFT_THROTTLED, upgradeReady = false))
        assertTrue(shouldShowDioramaStatusBadge(StatusHealth.HEAT_SOFT_THROTTLED, upgradeReady = false))
        assertTrue(shouldShowDioramaStatusBadge(StatusHealth.BOTH_THROTTLED, upgradeReady = false))
        assertTrue(shouldShowDioramaStatusBadge(StatusHealth.HOLDING_CARGO, upgradeReady = false))
    }

    @Test
    fun deepSpaceIndigoIsDefaultThemeWithExpectedPalette() {
        assertEquals(ThemeId.DEEP_SPACE_INDIGO, SettingsState().themeId)
        assertEquals(Color(0xFF0E1326), DeepSpaceIndigoTokens.background)
        assertEquals(Color(0xFF1C2541), DeepSpaceIndigoTokens.surface)
        assertEquals(Color(0xFFF2A541), DeepSpaceIndigoTokens.warningAmber)
        assertEquals(Color(0xFF4EE1E8), DeepSpaceIndigoTokens.primaryAccent)
        assertEquals(Color(0xFF52D18A), DeepSpaceIndigoTokens.balanced)
    }

    @Test
    fun onlyABuildOrUpgradeCountsAsARaisedSlot() {
        assertEquals(1, raisedSlot(listOf(1, 2, 0), listOf(1, 3, 0)))
        assertEquals(2, raisedSlot(listOf(1, 2, 0), listOf(1, 2, 1)))
        // The same levels, a module moved to an empty slot, a dismantle, and a loaded save.
        assertNull(raisedSlot(listOf(1, 2, 0), listOf(1, 2, 0)))
        assertNull(raisedSlot(listOf(1, 0, 0), listOf(0, 1, 0)))
        assertNull(raisedSlot(listOf(1, 2, 0), listOf(1, 0, 0)))
        assertNull(raisedSlot(listOf(1, 0, 0), listOf(5, 4, 2)))
    }
}
