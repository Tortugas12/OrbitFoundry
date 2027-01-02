package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Button in the top-right of the Solar System screen opening the Supply Missions overview. */
@Composable
internal fun MissionsButton(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(12.dp)
    val label =
        if (count > 0) stringResource(R.string.missions_btn_count, count) else stringResource(R.string.missions_btn)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(tokens.surfaceElevated)
                .border(1.dp, tokens.ringLine, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag(OrbitTestTags.MISSIONS_BTN),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (count > 0) tokens.primaryAccent else tokens.onSurface
        )
    }
}

@Composable
internal fun BoxScope.SolarOverlays(
    pick: SkyPick?,
    requestTarget: BodyId?,
    requestStation: Boolean,
    showMissions: Boolean,
    here: BodyId,
    atStation: Boolean,
    state: GameState,
    onAction: (SimInputEvent) -> Unit,
    onViewHere: () -> Unit,
    onTravel: (BodyId) -> Unit,
    onTravelToStation: () -> Unit,
    onRequestResources: (BodyId) -> Unit,
    onRequestStation: () -> Unit,
    onClosePick: () -> Unit,
    onCloseRequest: () -> Unit,
    onCloseMissions: () -> Unit
) {
    when (pick) {
        is SkyPick.World ->
            PlanetPopup(
                world = pick.world,
                here = here,
                state = state,
                onAction = onAction,
                onViewHere = onViewHere,
                onTravel = onTravel,
                onRequestResources = onRequestResources,
                onClose = onClosePick
            )
        SkyPick.Station ->
            SolarStationPopup(
                state = state,
                atStation = atStation,
                onTravelToStation = onTravelToStation,
                onRequestResources = onRequestStation,
                onClose = onClosePick
            )
        else -> PickCard(pick, state, onClosePick)
    }
    if (requestStation) {
        RequestResourcesDialog(
            targetWorld = BodyId.EARTH,
            state = state,
            onAction = onAction,
            onClose = onCloseRequest,
            toDysonStation = true
        )
    } else {
        requestTarget?.let { target ->
            RequestResourcesDialog(
                targetWorld = target,
                state = state,
                onAction = onAction,
                onClose = onCloseRequest
            )
        }
    }
    if (showMissions) {
        MissionsDialog(state = state, onAction = onAction, onClose = onCloseMissions)
    }
}

/** What is known about the ship or sphere that was tapped. A ship that has landed takes its card along. */
@Composable
private fun BoxScope.PickCard(
    pick: SkyPick?,
    state: GameState,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val ship = (pick as? SkyPick.Ship)?.let { chosen -> state.shuttles.firstOrNull { it.id == chosen.id } }
    if (pick == null || (pick is SkyPick.Ship && ship == null)) return
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier =
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, end = 10.dp, bottom = 68.dp)
                .widthIn(max = 340.dp)
                .background(tokens.surfaceElevated, shape)
                .border(1.dp, tokens.ringLine, shape)
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                .testTag(OrbitTestTags.SKY_CARD)
                .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (ship != null) {
            ResourceIcon(ship.primaryResource)
            ShipFacts(ship, state, Modifier.weight(1f, fill = false))
        } else {
            Text(
                text = sphereText(state),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
    }
}

@Composable
private fun sphereText(state: GameState): String {
    val count = DysonSphere.built(state).size
    val parts =
        if (DysonSphere.isOn(state)) {
            stringResource(R.string.sky_sphere_on)
        } else {
            stringResource(R.string.sky_sphere_parts, count, DysonSphere.parts.size)
        }
    if (count == 0) return parts
    return parts + " " + stringResource(R.string.sky_sphere_power, spherePower(state))
}

@Composable
private fun ShipFacts(
    ship: ShuttleInFlight,
    state: GameState,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    if (ship.isReturning) {
        Column(modifier = modifier) {
            Text(
                text = stringResource(R.string.sky_returning_to, stringResource(worldInTextRes(ship.source))),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.onSurface
            )
            Text(
                text =
                    stringResource(
                        R.string.sky_returning_in,
                        NumberFormatter.formatDuration(ship.remainingSec.toLong())
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
        }
        return
    }
    val cargo = ship.effectiveCargo
    val headline =
        if (cargo.size <= 1) {
            "${NumberFormatter.format(ship.totalCargo, mode)} ${stringResource(resourceNameRes(ship.primaryResource))}"
        } else {
            stringResource(R.string.shipment_mixed_cargo, NumberFormatter.format(ship.totalCargo, mode), cargo.size)
        }
    val arrival =
        if (ship.remainingSec > 0.0) {
            stringResource(R.string.sky_lands_in, NumberFormatter.formatDuration(ship.remainingSec.toLong()))
        } else {
            stringResource(R.string.sky_waits)
        }
    Column(modifier = modifier) {
        Text(text = headline, style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
        if (cargo.size > 1) {
            for ((resource, amount) in cargo.entries.sortedByDescending { it.value }) {
                Text(
                    text = "${NumberFormatter.format(amount, mode)} ${stringResource(resourceNameRes(resource))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurfaceMuted
                )
            }
        }
        val dest =
            if (ship.toDysonStation) {
                stringResource(R.string.dyson_station_title)
            } else {
                stringResource(worldInTextRes(ship.target))
            }
        Text(
            text = stringResource(R.string.sky_way, stringResource(worldInTextRes(ship.source)), dest),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurface
        )
        Text(text = arrival, style = MaterialTheme.typography.bodyMedium, color = tokens.onSurfaceMuted)
    }
}

internal fun shipsOnMap(
    shuttles: List<ShuttleInFlight>,
    nowSec: Double
): List<com.orbitfoundry.ui.canvas.ShipOnMap> = shuttles.filterNot { it.isUnloading }.map { shipOnMap(it, nowSec) }

internal fun shipOnMap(
    shuttle: ShuttleInFlight,
    nowSec: Double
): com.orbitfoundry.ui.canvas.ShipOnMap {
    val from = if (shuttle.isReturning) shuttle.target else shuttle.source
    val to = if (shuttle.isReturning) shuttle.source else shuttle.target
    val isWaiting = !shuttle.isReturning && shuttle.remainingSec <= 0.0
    val arrival =
        when {
            isWaiting -> nowSec - 60.0
            shuttle.departedAtSec > 0.0 -> shuttle.departedAtSec + shuttle.totalSec
            else -> nowSec + shuttle.remainingSec
        }
    val flight =
        com.orbitfoundry.ui.canvas.SkyFlight(
            from = from,
            to = to,
            launchSec = arrival - shuttle.totalSec,
            arrivalSec = arrival,
            fromStation = shuttle.toDysonStation && shuttle.isReturning,
            toStation = shuttle.toDysonStation && !shuttle.isReturning
        )
    val color = com.orbitfoundry.ui.theme.resourceColor(shuttle.primaryResource)
    return com.orbitfoundry.ui.canvas.ShipOnMap(
        shuttle.id,
        flight,
        color,
        owner = shuttle.source,
        isWaiting = isWaiting
    )
}
