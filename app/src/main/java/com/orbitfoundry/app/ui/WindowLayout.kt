package com.orbitfoundry.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.DisplaySize

private val SIDE_PANEL_BREAKPOINT = 600.dp
private val SIDE_PANEL_WIDTH = 340.dp
private const val MAX_WIDTH_SHARE = 0.5f

/** Where the panel for the selected pad or district goes: under the scene, or beside it where there is room. */
internal enum class WindowLayout {
    BOTTOM_SHEET,
    SIDE_PANEL;

    companion object {
        /** A sheet never covers more of the scene than this. */
        const val SHEET_SHARE = 0.56f

        fun forWidth(width: Dp): WindowLayout = if (width >= SIDE_PANEL_BREAKPOINT) SIDE_PANEL else BOTTOM_SHEET

        fun sidePanelWidth(width: Dp): Dp = minOf(SIDE_PANEL_WIDTH, width * MAX_WIDTH_SHARE)
    }
}

/** How much larger than on a phone the bar, the panels and all text are. The scene itself always fills the window. */
internal object DisplayScale {
    private const val TABLET_SCALE = 1.3f
    private const val SMALL_SCALE = 0.85f
    private const val LARGE_SCALE = 1.2f
    private val phoneSide = 480.dp
    private val tabletSide = 600.dp

    /** Grows without a jump, so that dragging the edge of a desktop window doesn't make everything leap. */
    fun forWindow(
        width: Dp,
        height: Dp,
        size: DisplaySize
    ): Float {
        val share = ((minOf(width, height) - phoneSide) / (tabletSide - phoneSide)).coerceIn(0f, 1f)
        val chosen =
            when (size) {
                DisplaySize.SMALL -> SMALL_SCALE
                DisplaySize.MEDIUM -> 1f
                DisplaySize.LARGE -> LARGE_SCALE
            }
        return (1f + (TABLET_SCALE - 1f) * share) * chosen
    }
}

@Composable
internal fun ScaledDisplay(
    scale: Float,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * scale, density.fontScale),
        content = content
    )
}
