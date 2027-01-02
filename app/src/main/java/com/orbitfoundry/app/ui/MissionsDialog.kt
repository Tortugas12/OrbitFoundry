package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.MissionPlanner
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.PadShipStatus
import com.orbitfoundry.sim.PadShipment
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.roundToInt

private const val PERCENT_SCALE = 100

/** Modal overview of all active supply missions, their completion %, overall ETA, ship status, and Cancel button. */
@Composable
internal fun MissionsDialog(
    state: GameState,
    onAction: (SimInputEvent) -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(16.dp)
    val missions = state.shipping.shipments
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(tokens.background.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose
                ).padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 540.dp)
                    .heightIn(max = 680.dp)
                    .fillMaxWidth()
                    .background(tokens.surface, shape)
                    .border(1.dp, tokens.ringLine, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ).padding(16.dp)
                    .testTag(OrbitTestTags.MISSIONS_DIALOG),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.missions_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                TextButton(onClick = onClose, modifier = Modifier.testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
                    Text(stringResource(R.string.action_close))
                }
            }
            if (missions.isEmpty()) {
                Text(
                    text = stringResource(R.string.missions_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onSurfaceMuted
                )
            } else {
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (mission in missions) {
                        MissionCard(state, mission, state.settings.numberFormatMode, onAction)
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionCard(
    state: GameState,
    mission: PadShipment,
    mode: NumberFormatMode,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val total = mission.targetTotal.coerceAtLeast(1.0)
    val fraction = (mission.deliveredTotal / total).toFloat().coerceIn(0f, 1f)
    val pct = (fraction * PERCENT_SCALE).roundToInt()
    val overallSec = MissionPlanner.estimateMissionRemainingSec(state, mission)
    val shipStatus = MissionPlanner.padShipStatus(state, mission.bodyId, mission.padIndex)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(12.dp))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val destLabel =
            if (mission.toDysonStation) {
                stringResource(R.string.dyson_station_title)
            } else {
                stringResource(worldNameRes(mission.target))
            }
        Text(
            text =
                stringResource(
                    R.string.missions_route,
                    stringResource(worldNameRes(mission.bodyId)),
                    destLabel,
                    mission.padIndex + 1
                ),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        Text(
            text =
                stringResource(
                    R.string.missions_percent_complete,
                    pct,
                    NumberFormatter.format(mission.deliveredTotal, mode),
                    NumberFormatter.format(mission.targetTotal, mode)
                ),
            style = MaterialTheme.typography.labelLarge,
            color = tokens.onSurface
        )
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        MissionManifestRows(mission, mode)
        Text(
            text =
                stringResource(
                    R.string.missions_overall_eta,
                    NumberFormatter.formatDuration(overallSec.toLong())
                ),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurface
        )
        val isBlocked = shipStatus is PadShipStatus.Unloading && shipStatus.blockedResources.isNotEmpty()
        Text(
            text = shipStatusText(shipStatus, mode),
            style = MaterialTheme.typography.labelMedium,
            color = if (mission.isCancelling || isBlocked) tokens.warningAmber else tokens.primaryAccent
        )
        if (mission.isCancelling) {
            Text(
                text = stringResource(R.string.missions_cancelling),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.warningAmber
            )
        } else {
            OutlinedButton(
                onClick = { onAction(SimInputEvent.ClearShipment(mission.bodyId, mission.padIndex)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).testTag(OrbitTestTags.MISSION_CANCEL_BTN)
            ) {
                Text(stringResource(R.string.missions_cancel), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun MissionManifestRows(
    mission: PadShipment,
    mode: NumberFormatMode
) {
    val tokens = LocalOrbitColors.current
    for ((res, target) in mission.manifest) {
        val done = mission.delivered[res] ?: 0.0
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceIcon(res, size = 16.dp)
            Text(
                text =
                    "${stringResource(resourceNameRes(res))}: " +
                        "${NumberFormatter.format(done, mode)} / ${NumberFormatter.format(target, mode)}",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
            )
        }
    }
}

@Composable
internal fun shipStatusText(
    status: PadShipStatus,
    mode: NumberFormatMode = NumberFormatMode.SHORT_SUFFIX
): String =
    when (status) {
        PadShipStatus.Idle -> stringResource(R.string.ship_status_idle)
        is PadShipStatus.Loading ->
            stringResource(R.string.ship_status_loading, NumberFormatter.formatDuration(status.remainingSec.toLong()))
        is PadShipStatus.Traveling ->
            stringResource(
                R.string.ship_status_traveling,
                stringResource(worldInTextRes(status.target)),
                NumberFormatter.formatDuration(status.remainingSec.toLong())
            )
        is PadShipStatus.WaitingToLand ->
            stringResource(R.string.ship_status_waiting_land, stringResource(worldInTextRes(status.target)))
        is PadShipStatus.Unloading ->
            if (status.blockedResources.isNotEmpty()) {
                val blockedNames =
                    status.blockedResources.map {
                        stringResource(
                            resourceNameRes(it)
                        )
                    }.joinToString(", ")
                stringResource(
                    R.string.ship_status_silo_full,
                    stringResource(worldInTextRes(status.target)),
                    blockedNames
                )
            } else {
                stringResource(
                    R.string.ship_status_unloading,
                    stringResource(worldInTextRes(status.target)),
                    NumberFormatter.format(status.unloaded, mode),
                    NumberFormatter.format(status.total, mode),
                    NumberFormatter.formatDuration(status.remainingSec.toLong())
                )
            }
        is PadShipStatus.WaitingUnload ->
            stringResource(R.string.ship_status_waiting_unload, stringResource(worldInTextRes(status.target)))
        is PadShipStatus.Returning ->
            stringResource(R.string.ship_status_returning, NumberFormatter.formatDuration(status.remainingSec.toLong()))
        is PadShipStatus.Paused -> stringResource(R.string.ship_status_paused)
        is PadShipStatus.Storm -> stringResource(R.string.ship_status_storm)
    }
