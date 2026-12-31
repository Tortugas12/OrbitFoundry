package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.CargoLogisticsStep
import com.orbitfoundry.sim.CargoRoute
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.RouteDestination
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.components.StatusBadgePill
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun RoutesPanel(
    gameState: GameState,
    onCreateRoute: (BodyId, RouteDestination, ResourceType, Double) -> Unit,
    onToggleRoute: (String, Boolean) -> Unit,
    onRemoveRoute: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val launchBodies =
        BodyId.entries.filter { id ->
            val body = gameState.bodies.getValue(id)
            body.unlocked && body.slots.any { it.moduleType == ModuleType.LAUNCH_PAD && it.level > 0 }
        }
    var selectedSource by remember(launchBodies) { mutableStateOf(launchBodies.firstOrNull() ?: BodyId.EARTH) }
    var selectedDest by remember(selectedSource) {
        mutableStateOf<RouteDestination>(RouteDestination.DysonEscrow)
    }
    var selectedResource by remember { mutableStateOf(ResourceType.ALLOYS) }

    Column(
        modifier =
            modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .background(tokens.surface, RoundedCornerShape(14.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(14.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OverlayHeader(title = stringResource(R.string.routes_title), onClose = onClose)
        Text(
            text = stringResource(R.string.routes_in_flight, gameState.shuttles.size),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.primaryAccent
        )
        if (launchBodies.isEmpty()) {
            Text(
                text = stringResource(R.string.routes_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
        } else {
            val destOptions = buildDestinationOptions(gameState, selectedSource)
            val effectiveDest = if (selectedDest in destOptions) selectedDest else RouteDestination.DysonEscrow
            RouteCreatorRow(
                launchBodies = launchBodies,
                destOptions = destOptions,
                selectedSource = selectedSource,
                selectedDest = effectiveDest,
                selectedResource = selectedResource,
                gameState = gameState,
                onSelectSource = { selectedSource = it },
                onSelectDest = { selectedDest = it },
                onSelectResource = { selectedResource = it },
                onAdd = {
                    onCreateRoute(
                        selectedSource,
                        effectiveDest,
                        selectedResource,
                        Catalog.DEFAULT_BATCH_SIZE
                    )
                }
            )
        }
        for (route in gameState.routes) {
            ActiveRouteRow(
                route = route,
                gameState = gameState,
                onToggle = { onToggleRoute(route.id, !route.enabled) },
                onDelete = { onRemoveRoute(route.id) }
            )
        }
    }
}

private fun buildDestinationOptions(
    gameState: GameState,
    sourceBody: BodyId
): List<RouteDestination> =
    buildList {
        add(RouteDestination.DysonEscrow)
        for (bodyId in BodyId.entries) {
            if (bodyId != sourceBody && gameState.bodies.getValue(bodyId).unlocked) {
                add(RouteDestination.BodyTarget(bodyId))
            }
        }
    }

@Composable
private fun RouteCreatorRow(
    launchBodies: List<BodyId>,
    destOptions: List<RouteDestination>,
    selectedSource: BodyId,
    selectedDest: RouteDestination,
    selectedResource: ResourceType,
    gameState: GameState,
    onSelectSource: (BodyId) -> Unit,
    onSelectDest: (RouteDestination) -> Unit,
    onSelectResource: (ResourceType) -> Unit,
    onAdd: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val mode = gameState.settings.numberFormatMode
    val fuelCost = CargoLogisticsStep.launchFuelCost(selectedSource, gameState, selectedDest)
    val destLabel = destinationLabel(selectedDest)
    val nextRetro = com.orbitfoundry.sim.RetroUpgrades.nextForOrigin(selectedSource, gameState)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SourceSelectorRow(launchBodies, selectedSource, onSelectSource)
        DestinationSelectorRow(destOptions, selectedDest, onSelectDest)
        ResourceSelectorRow(selectedResource, onSelectResource)
        if (nextRetro != null) {
            Text(
                text =
                    stringResource(
                        R.string.retro_ship_cue,
                        stringResource(resourceNameRes(nextRetro.resource)),
                        stringResource(retroUpgradeNameRes(nextRetro.id)),
                        stringResource(bodyNameRes(nextRetro.targetBodies.first()))
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.warningAmber
            )
        }
        Text(
            text = stringResource(R.string.routes_fuel_cost, NumberFormatter.format(fuelCost, mode)),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(R.string.routes_add_to_dest, destLabel))
        }
    }
}

@Composable
private fun SourceSelectorRow(
    launchBodies: List<BodyId>,
    selectedSource: BodyId,
    onSelectSource: (BodyId) -> Unit
) {
    Text(
        text = stringResource(R.string.routes_source_picker),
        style = MaterialTheme.typography.labelSmall,
        color = LocalOrbitColors.current.onSurface
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (bodyId in launchBodies) {
            OutlinedButton(onClick = { onSelectSource(bodyId) }) {
                val prefix = if (bodyId == selectedSource) "• " else ""
                Text(
                    text = prefix + stringResource(bodyNameRes(bodyId)),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun DestinationSelectorRow(
    destOptions: List<RouteDestination>,
    selectedDest: RouteDestination,
    onSelectDest: (RouteDestination) -> Unit
) {
    Text(
        text = stringResource(R.string.routes_dest_picker),
        style = MaterialTheme.typography.labelSmall,
        color = LocalOrbitColors.current.onSurface
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (dest in destOptions) {
            OutlinedButton(onClick = { onSelectDest(dest) }) {
                val prefix = if (dest == selectedDest) "• " else ""
                Text(
                    text = prefix + destinationLabel(dest),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun ResourceSelectorRow(
    selectedResource: ResourceType,
    onSelectResource: (ResourceType) -> Unit
) {
    Text(
        text = stringResource(R.string.routes_resource_picker),
        style = MaterialTheme.typography.labelSmall,
        color = LocalOrbitColors.current.onSurface
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (res in ResourceType.entries) {
            OutlinedButton(onClick = { onSelectResource(res) }) {
                val prefix = if (res == selectedResource) "• " else ""
                Text(
                    text = prefix + stringResource(resourceNameRes(res)),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun destinationLabel(destination: RouteDestination): String =
    when (destination) {
        RouteDestination.DysonEscrow -> stringResource(R.string.routes_dyson_escrow)
        is RouteDestination.BodyTarget -> stringResource(bodyNameRes(destination.bodyId))
    }

@Composable
private fun ActiveRouteRow(
    route: CargoRoute,
    gameState: GameState,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val mode = gameState.settings.numberFormatMode
    val destName = destinationLabel(route.destination)
    val sourceBody = gameState.bodies.getValue(route.sourceBody)
    val effectiveBatch =
        CargoLogisticsStep.payloadCapacity(sourceBody, route.batchSize, gameState.dyson, gameState)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val fromLabel = stringResource(R.string.routes_source_label, stringResource(bodyNameRes(route.sourceBody)))
            Text(
                text = "$fromLabel • " + stringResource(R.string.routes_dest_label, destName),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurface
            )
            if (route.holding) {
                StatusBadgePill(
                    status = StatusHealth.HOLDING_CARGO,
                    label = stringResource(R.string.status_holding_cargo)
                )
            }
        }
        Text(
            text =
                stringResource(
                    R.string.routes_batch_label,
                    NumberFormatter.format(effectiveBatch, mode),
                    stringResource(resourceNameRes(route.resource))
                ),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onToggle) {
                val toggleRes = if (route.enabled) R.string.routes_pause else R.string.routes_resume
                Text(text = stringResource(toggleRes), style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onDelete) {
                Text(text = stringResource(R.string.routes_delete), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun OverlayHeader(
    title: String,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = tokens.onSurface)
        TextButton(onClick = onClose, modifier = Modifier.testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
            Text(text = stringResource(R.string.action_close), style = MaterialTheme.typography.labelMedium)
        }
    }
}
