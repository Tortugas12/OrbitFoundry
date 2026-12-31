package com.orbitfoundry.app.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
