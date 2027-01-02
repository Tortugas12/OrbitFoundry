package com.orbitfoundry.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.DysonStation
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Popup opened when tapping the Solar Construction Station (or Sun once deployed) on the Solar System map. */
@Composable
internal fun SolarStationPopup(
    state: GameState,
    atStation: Boolean,
    onTravelToStation: () -> Unit,
    onRequestResources: () -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(tokens.background.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose
                ).padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = tokens.surface,
            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.6f)),
            modifier =
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
        ) {
            StationPopupContent(state, atStation, onTravelToStation, onRequestResources, onClose)
        }
    }
}

@Composable
private fun StationPopupContent(
    state: GameState,
    atStation: Boolean,
    onTravelToStation: () -> Unit,
    onRequestResources: () -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val builtCount = remember(state.journey) { DysonSphere.built(state).size }
    val station = state.dysonStation
    val docked = remember(state.shuttles) { DysonStation.dockedShuttles(state).size }
    val inbound = remember(state.shuttles) { DysonStation.inboundShuttles(state).size }
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    stringResource(R.string.dyson_station_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onSurface
                )
                Text(
                    stringResource(R.string.dyson_station_parts_progress, builtCount, DysonSphere.parts.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primaryAccent
                )
            }
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
        }
        station.activeBuild?.let { part ->
            val building = stringResource(R.string.dyson_station_building, stringResource(projectNameRes(part)))
            val rem =
                stringResource(
                    R.string.dyson_station_remaining,
                    NumberFormatter.formatDuration(station.buildRemainingSec.toLong())
                )
            Text("$building — $rem", style = MaterialTheme.typography.bodyMedium, color = tokens.primaryAccent)
        }
        val dockLine =
            stringResource(R.string.dyson_station_docking, docked, DysonStation.MAX_DOCKING_BERTHS) +
                if (inbound > 0) " • ${stringResource(R.string.dyson_station_inbound, inbound)}" else ""
        Text(dockLine, style = MaterialTheme.typography.bodySmall, color = tokens.onSurfaceMuted)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                onClose()
                onTravelToStation()
            }, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (atStation) R.string.dyson_station_view else R.string.dyson_station_travel))
            }
            OutlinedButton(onClick = {
                onClose()
                onRequestResources()
            }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.planet_send_resources))
            }
        }
    }
}
