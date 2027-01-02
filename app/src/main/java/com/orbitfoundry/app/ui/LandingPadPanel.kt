package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.LandingPads
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Side panel opened when tapping the built-in Landing Pad beside the Common Silo. */
@Composable
internal fun LandingPadPanel(
    state: GameState,
    body: BodyState,
    onOpenSilo: () -> Unit,
    exits: MenuExits
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val docked = LandingPads.dockedShuttle(state, body.id)
    val waiting = LandingPads.waitingShuttles(state, body.id)

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PanelHeader(
            title = stringResource(R.string.landing_pad_title),
            subtitle = stringResource(R.string.landing_pad_subtitle),
            closeTag = OrbitTestTags.PANEL_CLOSE_BTN,
            exits = exits
        )
        if (docked == null) {
            Text(
                text = stringResource(R.string.landing_pad_clear),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
        } else {
            DockedVisitorCard(body, docked, mode, onOpenSilo)
        }
        if (waiting.isNotEmpty()) {
            Text(
                text = stringResource(R.string.landing_pad_waiting_title),
                style = MaterialTheme.typography.titleSmall,
                color = tokens.onSurface
            )
            for (ship in waiting) {
                Text(
                    text = stringResource(R.string.landing_pad_ship_from, stringResource(worldNameRes(ship.source))),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onSurfaceMuted
                )
            }
        }
    }
}

@Composable
private fun DockedVisitorCard(
    body: BodyState,
    shuttle: ShuttleInFlight,
    mode: NumberFormatMode,
    onOpenSilo: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val total = shuttle.unloadTotal.coerceAtLeast(1.0)
    val unloaded = (total - shuttle.totalCargo).coerceIn(0.0, total)
    val fraction = (unloaded / total).toFloat().coerceIn(0f, 1f)
    val blocked = LandingPads.blockedResources(body, shuttle)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(12.dp))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.landing_pad_ship_from, stringResource(worldNameRes(shuttle.source))),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        Text(
            text =
                stringResource(
                    R.string.landing_pad_unloading_progress,
                    NumberFormatter.format(unloaded, mode),
                    NumberFormatter.format(total, mode)
                ),
            style = MaterialTheme.typography.labelLarge,
            color = if (blocked.isNotEmpty()) tokens.warningAmber else tokens.primaryAccent
        )
        LinearProgressIndicator(
            progress = { fraction },
            color = if (blocked.isNotEmpty()) tokens.warningAmber else tokens.primaryAccent,
            modifier = Modifier.fillMaxWidth()
        )
        for ((res, remaining) in shuttle.effectiveCargo) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ResourceIcon(res, size = 18.dp)
                Text(
                    text = "${stringResource(resourceNameRes(res))}: ${NumberFormatter.format(remaining, mode)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (res in blocked) tokens.warningAmber else tokens.onSurface
                )
            }
        }
        if (blocked.isNotEmpty()) {
            val names = blocked.map { stringResource(resourceNameRes(it)) }.joinToString(", ")
            Text(
                text = stringResource(R.string.landing_pad_silo_full_warn, names),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.warningAmber
            )
            Button(onClick = onOpenSilo, modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)) {
                Text(stringResource(R.string.landing_pad_open_silo), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
