package com.orbitfoundry.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.StatusMessage
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.MissionPlanner
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Pad
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.roundToInt

private const val STATUS_PERCENT_SCALE = 100
private const val STATUS_EPS = 1e-6

/** Read-only Launch Pad status inside the building panel, with a button to open Supply Missions in Solar System. */
@Composable
internal fun LaunchPadStatusSection(
    state: GameState,
    body: BodyState,
    pad: Pad,
    onAction: (SimInputEvent) -> Unit,
    onOpenMissions: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val fuelNeeded = Shipping.fuelFor(body, pad)
    val rate = Shipping.cargoRatePerSec(body, pad, state)
    val speedMult = MissionPlanner.speedMultiplier(pad)
    val status = MissionPlanner.padShipStatus(state, body.id, pad.index)
    val mission = Shipping.shipmentAt(state, body.id, pad.index)

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.note_launch_fuel, NumberFormatter.format(fuelNeeded, mode)),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurfaceMuted
        )
        Text(
            text = stringResource(R.string.shipment_loading_rate, NumberFormatter.format(rate, mode)),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurfaceMuted
        )
        val speedNote =
            if (speedMult < 1.0 - STATUS_EPS) {
                val faster = NumberFormatter.formatPercent(1.0 - speedMult)
                stringResource(R.string.pad_flight_speed, faster)
            } else {
                stringResource(R.string.pad_flight_speed_base)
            }
        Text(text = speedNote, style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
        val isBlocked =
            status is com.orbitfoundry.sim.PadShipStatus.Unloading && status.blockedResources.isNotEmpty()
        Text(
            text = shipStatusText(status, mode),
            style = MaterialTheme.typography.labelLarge,
            color =
                when {
                    isBlocked -> tokens.warningAmber
                    mission != null -> tokens.primaryAccent
                    else -> tokens.onSurface
                }
        )
        if (mission != null) {
            ActiveMissionSummary(state, body, pad, mission, mode, onAction)
        }
        OutlinedButton(
            onClick = onOpenMissions,
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).testTag(OrbitTestTags.SHIPPING_BTN)
        ) {
            Text(stringResource(R.string.missions_open_btn), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ActiveMissionSummary(
    state: GameState,
    body: BodyState,
    pad: Pad,
    mission: com.orbitfoundry.sim.PadShipment,
    mode: com.orbitfoundry.sim.NumberFormatMode,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val pct =
        ((mission.deliveredTotal / mission.targetTotal.coerceAtLeast(1.0)) * STATUS_PERCENT_SCALE).roundToInt()
    val eta = MissionPlanner.estimateMissionRemainingSec(state, mission)
    Text(
        text =
            stringResource(
                R.string.missions_percent_complete,
                pct,
                NumberFormatter.format(mission.deliveredTotal, mode),
                NumberFormatter.format(mission.targetTotal, mode)
            ),
        style = MaterialTheme.typography.labelSmall,
        color = tokens.onSurfaceMuted
    )
    LinearProgressIndicator(
        progress = {
            (mission.deliveredTotal / mission.targetTotal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
        },
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        text = stringResource(R.string.missions_overall_eta, NumberFormatter.formatDuration(eta.toLong())),
        style = MaterialTheme.typography.labelSmall,
        color = tokens.onSurfaceMuted
    )
    if (!mission.isCancelling) {
        OutlinedButton(
            onClick = { onAction(SimInputEvent.ClearShipment(body.id, pad.index)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp).testTag(OrbitTestTags.SHIPMENT_CLEAR_BTN)
        ) {
            Text(stringResource(R.string.missions_cancel), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** The factory tab shows the name of the world the player is currently on. */
@StringRes
internal fun tabNameRes(
    tab: GameTab,
    bodyId: BodyId
): Int =
    when (tab) {
        GameTab.FACTORY -> worldNameRes(bodyId)
        GameTab.SOLAR_SYSTEM -> R.string.tab_solar_system
        GameTab.RESEARCH -> R.string.tab_research
    }

@Composable
internal fun StatusToastPill(
    message: StatusMessage,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val text = stringResource(statusMessageRes(message))
    Row(
        modifier =
            modifier
                .widthIn(max = 360.dp)
                .background(tokens.surfaceElevated, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = tokens.primaryAccent)
    }
}

/** None of this costs anything, so there is no price to show. */
@Composable
internal fun Rearrange(
    state: GameState,
    body: BodyState,
    pad: Pad,
    onAction: (SimInputEvent) -> Unit,
    onMove: () -> Unit,
    onDismantle: () -> Unit
) {
    var swapping by remember(pad.index) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = onMove, modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.MOVE_BTN)) {
            Text(stringResource(R.string.action_move), style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
            onClick = { swapping = !swapping },
            modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.SWAP_BTN)
        ) {
            Text(stringResource(R.string.action_swap), style = MaterialTheme.typography.labelMedium)
        }
        if (swapping) {
            BuildMenu(state, body.id, pad.index, suggested = null) {
                swapping = false
                onAction(SimInputEvent.SwapModule(body.id, pad.index, it))
            }
        }
        OutlinedButton(
            onClick = onDismantle,
            modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.DISMANTLE_BTN)
        ) {
            Text(stringResource(R.string.action_dismantle), style = MaterialTheme.typography.labelMedium)
        }
    }
}
