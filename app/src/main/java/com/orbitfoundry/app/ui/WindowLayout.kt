package com.orbitfoundry.app.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val MEDIUM_BREAKPOINT = 600.dp
private val EXPANDED_BREAKPOINT = 840.dp

/** Compact: bottom dock and sheets. Medium: side rail and sheets. Expanded: bottom dock and a docked inspector. */
internal enum class WindowLayout {
    COMPACT,
    MEDIUM,
    EXPANDED;

    companion object {
        fun forWidth(width: Dp): WindowLayout =
            when {
                width >= EXPANDED_BREAKPOINT -> EXPANDED
                width >= MEDIUM_BREAKPOINT -> MEDIUM
                else -> COMPACT
            }
    }
}
