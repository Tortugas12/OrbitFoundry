package com.orbitfoundry.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.DysonStation
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.theme.LocalOrbitColors

private const val STOCK_EPS = 1e-6

private val dysonResources =
    listOf(
        ResourceType.ALLOYS,
        ResourceType.COMPONENTS,
        ResourceType.HULLS,
        ResourceType.HELIUM3,
        ResourceType.SILICA,
        ResourceType.TITANIUM,
        ResourceType.CRYO_ICE
    )

@Composable
internal fun StationDockingAndVaultCard(
    state: GameState,
    onRequestResources: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val docked = remember(state.shuttles) { DysonStation.dockedShuttles(state) }
    val inbound = remember(state.shuttles) { DysonStation.inboundShuttles(state) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surface,
        border = BorderStroke(1.dp, tokens.ringLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DockingHeaderRow(docked.size, inbound.size, onRequestResources)
            DockedShipsList(state, docked)
            VaultChipsSection(state)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DockingHeaderRow(
    dockedCount: Int,
    inboundCount: Int,
    onRequestResources: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
            Text(
                text = stringResource(R.string.dyson_station_docking, dockedCount, DysonStation.MAX_DOCKING_BERTHS),
                style = MaterialTheme.typography.titleSmall,
                color = tokens.onSurface
            )
            if (inboundCount > 0) {
                Text(
                    text = stringResource(R.string.dyson_station_inbound, inboundCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primaryAccent
                )
            }
        }
        Button(onClick = onRequestResources) {
            Text(stringResource(R.string.planet_send_resources), maxLines = 1)
        }
    }
}

@Composable
private fun DockedShipsList(
    state: GameState,
    docked: List<ShuttleInFlight>
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    if (docked.isEmpty()) {
        Text(
            text = stringResource(R.string.dyson_station_docking_idle),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.onSurfaceMuted
        )
        return
    }
    for (ship in docked) {
        val left = NumberFormatter.format(ship.totalCargo, mode)
        val total = NumberFormatter.format(ship.unloadTotal, mode)
        Text(
            text = "${stringResource(worldNameRes(ship.source))} — $left / $total",
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultChipsSection(state: GameState) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    Text(
        text = stringResource(R.string.dyson_station_vault),
        style = MaterialTheme.typography.labelMedium,
        color = tokens.onSurfaceMuted
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (res in dysonResources) {
            val amt = NumberFormatter.format(state.dysonStation.stock(res), mode)
            Surface(shape = RoundedCornerShape(8.dp), color = tokens.background) {
                Text(
                    text = "${stringResource(resourceNameRes(res))}: $amt",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private enum class PartCardStage { INSTALLED, READY, BUILDING, OPEN, LOCKED }

private fun stageOf(
    state: GameState,
    part: ProjectId
): PartCardStage =
    when {
        state.journey.isDone(part) -> PartCardStage.INSTALLED
        state.dysonStation.readyToDeploy == part -> PartCardStage.READY
        state.dysonStation.activeBuild == part -> PartCardStage.BUILDING
        DysonStation.isPartUnlocked(state, part) -> PartCardStage.OPEN
        else -> PartCardStage.LOCKED
    }

@Composable
internal fun DysonPartBuildCard(
    state: GameState,
    part: ProjectId,
    onBeginBuild: () -> Unit,
    onDeploy: () -> Unit,
    onRequest: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val stage = stageOf(state, part)
    val highlighted = stage == PartCardStage.INSTALLED || stage == PartCardStage.READY
    val duration = remember(part) { NumberFormatter.formatDuration(DysonSphere.buildDurationSec(part).toLong()) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surface,
        border = BorderStroke(1.dp, if (highlighted) tokens.primaryAccent.copy(alpha = 0.55f) else tokens.ringLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PartHeaderRow(part, stage, duration, highlighted)
            Text(
                text = stringResource(projectRewardRes(part)),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.primaryAccent
            )
            when (stage) {
                PartCardStage.OPEN -> PartMaterialsAndActions(state, part, duration, onBeginBuild, onRequest)
                PartCardStage.READY -> PartDeployButton(part, onDeploy)
                else -> Unit
            }
        }
    }
}

@Composable
private fun PartHeaderRow(
    part: ProjectId,
    stage: PartCardStage,
    duration: String,
    highlighted: Boolean
) {
    val tokens = LocalOrbitColors.current
    val label =
        when (stage) {
            PartCardStage.INSTALLED -> stringResource(R.string.dyson_station_status_installed)
            PartCardStage.READY -> stringResource(R.string.dyson_station_status_ready)
            PartCardStage.BUILDING -> stringResource(R.string.dyson_station_status_building)
            PartCardStage.OPEN -> duration
            PartCardStage.LOCKED -> stringResource(R.string.dyson_station_status_locked)
        }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            stringResource(projectNameRes(part)),
            style = MaterialTheme.typography.titleSmall,
            color = tokens.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) tokens.primaryAccent else tokens.onSurfaceMuted
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartMaterialsAndActions(
    state: GameState,
    part: ProjectId,
    duration: String,
    onBeginBuild: () -> Unit,
    onRequest: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val cost = remember(part) { DysonSphere.partCost(part) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((res, need) in cost) {
            val have = state.dysonStation.stock(res)
            val ok = have + STOCK_EPS >= need
            val text =
                "${stringResource(resourceNameRes(res))} " +
                    "${NumberFormatter.format(have, mode)}/${NumberFormatter.format(need, mode)}"
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) tokens.primaryAccent else tokens.onSurfaceMuted
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onBeginBuild,
            enabled = DysonStation.canStartBuild(state, part),
            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent),
            modifier = Modifier.weight(1f)
        ) {
            Text(stringResource(R.string.dyson_station_begin_build, duration))
        }
        OutlinedButton(onClick = onRequest) {
            Text(stringResource(R.string.dyson_station_request_short))
        }
    }
}

@Composable
private fun PartDeployButton(
    part: ProjectId,
    onDeploy: () -> Unit
) {
    val btnRes =
        if (part == ProjectId.DYSON_CORE) {
            R.string.dyson_station_install_core_btn
        } else {
            R.string.dyson_station_deploy_btn
        }
    Button(onClick = onDeploy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(btnRes))
    }
}
