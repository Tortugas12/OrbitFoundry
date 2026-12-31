package com.orbitfoundry.app

import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.ui.DisplayScale
import com.orbitfoundry.app.ui.WindowLayout
import com.orbitfoundry.sim.DisplaySize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayScaleTest {
    private val delta = 0.001f

    @Test
    fun tabletsGetLargerTextAndButtonsThanPhones() {
        assertEquals(1f, DisplayScale.forWindow(411.dp, 891.dp, DisplaySize.MEDIUM), delta)
        assertEquals("a phone on its side is still a phone", 1f, scaleOf(891f, 411f), delta)
        assertEquals(1.3f, scaleOf(1280f, 800f), delta)
        assertEquals(1.3f, scaleOf(800f, 1280f), delta)
    }

    @Test
    fun resizingAWindowNeverMakesTheSizeJump() {
        val sizes = (300..900).map { scaleOf(it.toFloat(), 1_000f) }
        assertTrue(sizes.zipWithNext().all { (small, large) -> large >= small && large - small < 0.01f })
    }

    @Test
    fun theSettingWorksInEveryWindow() {
        for (width in listOf(360, 411, 600, 1280)) {
            val steps = DisplaySize.entries.map { DisplayScale.forWindow(width.dp, 800.dp, it) }
            assertTrue("$width: $steps", steps[0] < steps[1] && steps[1] < steps[2])
        }
    }

    @Test
    fun thePanelNeverTakesMoreThanHalfTheWindow() {
        for (width in listOf(600, 700, 984, 1280)) {
            assertTrue(WindowLayout.sidePanelWidth(width.dp) <= width.dp / 2)
        }
    }

    private fun scaleOf(
        width: Float,
        height: Float
    ) = DisplayScale.forWindow(width.dp, height.dp, DisplaySize.MEDIUM)
}
