package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun BottomHudDock(
    onOpenOverlay: (ActiveOverlay) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.BOTTOM_DOCK)
                .background(tokens.surface.copy(alpha = 0.96f))
                .border(width = 1.dp, color = tokens.border)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockActions(onOpenOverlay)
    }
}

/** Medium-width counterpart of [BottomHudDock]: the same actions, docked on the side. */
@Composable
fun SideNavRail(
    onOpenOverlay: (ActiveOverlay) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .testTag(OrbitTestTags.NAV_RAIL)
                .background(tokens.surface.copy(alpha = 0.96f))
                .border(width = 1.dp, color = tokens.border)
                .padding(horizontal = 4.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DockActions(onOpenOverlay)
    }
}

@Composable
private fun DockActions(onOpenOverlay: (ActiveOverlay) -> Unit) {
    DockActionButton(
        label = stringResource(R.string.nav_routes),
        tag = OrbitTestTags.NAV_ROUTES_BTN,
        onClick = { onOpenOverlay(ActiveOverlay.ROUTES) }
    )
    DockActionButton(
        label = stringResource(R.string.nav_tech),
        tag = OrbitTestTags.NAV_TECH_BTN,
        onClick = { onOpenOverlay(ActiveOverlay.TECH) }
    )
    DockActionButton(
        label = stringResource(R.string.nav_dyson),
        tag = OrbitTestTags.NAV_DYSON_BTN,
        onClick = { onOpenOverlay(ActiveOverlay.DYSON_FTL) }
    )
    DockActionButton(
        label = stringResource(R.string.nav_settings),
        tag = OrbitTestTags.NAV_SETTINGS_BTN,
        onClick = { onOpenOverlay(ActiveOverlay.SETTINGS) }
    )
}

@Composable
private fun DockActionButton(
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    TextButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.primaryAccent
        )
    }
}
