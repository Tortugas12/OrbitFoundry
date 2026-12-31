package com.orbitfoundry.app

import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.SupplyKind
import com.orbitfoundry.ui.scene.ShuttleFlight
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuttleFlightTest {
    private val areas = listOf(Size(360f, 260f), Size(411f, 700f), Size(800f, 312f), Size(1280f, 700f))
    private val steps = 600

    @Test
    fun everyShuttleStaysAtAHeightWhereItCanBeCaught() {
        for (area in areas) {
            for (kind in SupplyKind.entries) {
                for (step in 0..steps) {
                    val y = ShuttleFlight.poseAt(kind, step.toFloat() / steps, area).center.y
                    assertTrue("$kind in $area at $step: $y", y in 0f..area.height)
                }
            }
        }
    }

    @Test
    fun everyShuttleIsInViewForMostOfItsFlight() {
        for (area in areas) {
            for (kind in SupplyKind.entries) {
                val seen = (0..steps).count { across(kind, it, area) in 0f..area.width }
                assertTrue("$kind in $area: $seen of $steps", seen > steps * 0.6)
            }
        }
    }

    @Test
    fun itComesByAtLeastOncePerPass() {
        val area = areas.last()
        for (kind in SupplyKind.entries) {
            val sides = (0..steps).map { across(kind, it, area) > area.width / 2f }
            val crossings = sides.zipWithNext().count { (before, after) -> before != after }
            assertTrue("$kind: $crossings", crossings >= kind.passes)
        }
    }

    private fun across(
        kind: SupplyKind,
        step: Int,
        area: Size
    ): Float = ShuttleFlight.poseAt(kind, step.toFloat() / steps, area).center.x

    @Test
    fun withoutMotionItWaitsInView() {
        for (area in areas) {
            val spot = ShuttleFlight.resting(area).center
            assertTrue("$area: $spot", spot.x in 0f..area.width && spot.y in 0f..area.height)
        }
    }
}
