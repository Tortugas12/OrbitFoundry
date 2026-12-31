package com.orbitfoundry.app

import androidx.compose.ui.graphics.Color
import com.orbitfoundry.ui.scene.DayLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DayLightTest {
    private val aDay = (0 until 24 * 60).map { DayLight(it / 60f) }

    @Test
    fun `noon is bright and leaves every color as it is, midnight is dark`() {
        assertEquals(1f, DayLight(12f).brightness, 0f)
        assertEquals(Color.White, DayLight(12f).tint)
        assertEquals(0f, DayLight(0f).brightness, 0f)
        assertTrue(DayLight(0f).tint.red < 0.6f)
    }

    @Test
    fun `the light never jumps, not even at midnight`() {
        for ((one, next) in aDay.zip(aDay.drop(1) + aDay.first())) {
            assertTrue("at ${one.hour}", abs(one.brightness - next.brightness) < 0.03f)
            assertTrue("at ${one.hour}", abs(one.tint.red - next.tint.red) < 0.05f)
        }
    }

    @Test
    fun `it is bright for longer than it is dark`() {
        assertTrue(aDay.count { it.brightness > 0.5f } > aDay.count { it.brightness < 0.5f })
    }

    @Test
    fun `the sun shines by day and the Moon all night`() {
        assertNotNull(DayLight(12f).sun)
        assertNull(DayLight(0f).sun)
        assertTrue(aDay.filter { it.brightness > 0f }.all { it.sun != null })
        assertTrue(aDay.filter { it.brightness < 1f }.all { it.neighbor != null })
        for (light in aDay) {
            for (spot in listOfNotNull(light.sun, light.neighbor)) {
                assertTrue("at ${light.hour}", spot.x in 0f..1f && spot.y in 0f..1f)
            }
        }
    }

    @Test
    fun `the Moon can be seen when a new game begins`() {
        assertNotNull(DayLight(8f).neighbor)
    }
}
