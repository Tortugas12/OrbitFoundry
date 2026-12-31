package com.orbitfoundry.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.app.ui.raisedSlot
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.ui.diorama.BuildingSpriteResolver
import com.orbitfoundry.ui.diorama.BuildingTier
import com.orbitfoundry.ui.diorama.DioramaGeometry
import org.junit.Assert.assertEquals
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
