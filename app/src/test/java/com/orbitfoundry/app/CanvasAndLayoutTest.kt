package com.orbitfoundry.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.ui.WindowLayout
import com.orbitfoundry.app.ui.clampPan
import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasAndLayoutTest {
    @Test
    fun windowWidthPicksCompactMediumOrExpandedLayout() {
        assertEquals(WindowLayout.COMPACT, WindowLayout.forWidth(411.dp))
        assertEquals(WindowLayout.COMPACT, WindowLayout.forWidth(599.dp))
        assertEquals(WindowLayout.MEDIUM, WindowLayout.forWidth(600.dp))
        assertEquals(WindowLayout.MEDIUM, WindowLayout.forWidth(839.dp))
        assertEquals(WindowLayout.EXPANDED, WindowLayout.forWidth(840.dp))
    }

    @Test
    fun panIsFreeWithinTheLimitAndClampedBeyondIt() {
        val size = IntSize(1_000, 2_000)
        assertEquals(Offset(120f, -40f), clampPan(Offset(120f, -40f), size))
        assertEquals(Offset(350f, -700f), clampPan(Offset(9_000f, -9_000f), size))
    }
}
