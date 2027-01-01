package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Pad
import com.orbitfoundry.sim.PadShipment
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.Weather
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.floor
import kotlin.math.min

private const val QUARTER = 0.25
private const val HALF = 0.5
private const val EPS = 1e-6

/** Inline cargo ship controls inside a Launch Pad's building panel. */
@Composable
internal fun LaunchPadShipmentSection(
    state: GameState,
    body: BodyState,
    pad: Pad,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val targets = state.bodies.values.filter { it.unlocked && it.id != body.id }.map { it.id }
    val shipment = Shipping.shipmentAt(state, body.id, pad.index)
    val capacity = Shipping.cargoOf(body, pad)
    val fuelNeeded = Shipping.fuelFor(body, pad)
    val rate = Shipping.cargoRatePerSec(body, pad, state)
    var editing by remember(body.id, pad.index) { mutableStateOf(shipment == null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
        if (targets.isEmpty()) {
            Text(
                text = stringResource(R.string.shipment_no_other_worlds),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
            return
        }
        if (shipment != null) {
            DockedProgressCard(state, body, pad, shipment, fuelNeeded, mode, onAction)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { editing = !editing },
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                ) {
                    Text(
                        text = stringResource(if (editing) R.string.action_close else R.string.shipment_edit),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                OutlinedButton(
                    onClick = { onAction(SimInputEvent.ClearShipment(body.id, pad.index)) },
                    modifier = Modifier.heightIn(min = 40.dp).testTag(OrbitTestTags.SHIPMENT_CLEAR_BTN)
                ) {
                    Text(stringResource(R.string.shipment_clear), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (editing) {
            ShipmentEditor(
                source = body,
                targets = targets,
                initialTarget = shipment?.target ?: targets.first(),
                initialManifest = shipment?.manifest.orEmpty(),
                capacity = capacity,
                mode = mode,
                hasExisting = shipment != null,
                onApply = { target, manifest ->
                    onAction(SimInputEvent.ConfigureShipment(body.id, pad.index, target, manifest))
                    editing = false
                }
            )
        }
    }
}

/** Modal dialog opened from PlanetPopup's "Send resources" button, pre-targeted to [targetWorld]. */
@Composable
internal fun ShipmentDialog(
    targetWorld: BodyId,
    here: BodyId,
    state: GameState,
    onAction: (SimInputEvent) -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val candidates =
        state.bodies.values
            .filter { it.unlocked && it.id != targetWorld }
            .flatMap { body ->
                body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }.map { body to it }
            }.sortedByDescending { (body, _) -> body.id == here }

    var selectedIndex by remember(targetWorld, candidates.size) {
        val preferred =
            candidates.indexOfFirst { (b, p) ->
                Shipping.shipmentAt(state, b.id, p.index)?.target == targetWorld
            }.takeIf { it >= 0 }
                ?: candidates.indexOfFirst { (b, p) -> Shipping.shipmentAt(state, b.id, p.index) == null }
                    .takeIf { it >= 0 }
                ?: 0
        mutableStateOf(preferred)
    }

    val shape = RoundedCornerShape(16.dp)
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
                    .widthIn(max = 520.dp)
                    .heightIn(max = 680.dp)
                    .fillMaxWidth()
                    .background(tokens.surface, shape)
                    .border(1.dp, tokens.ringLine, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ).padding(16.dp)
                    .testTag(OrbitTestTags.SHIPMENT_DIALOG),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.shipment_send_to, stringResource(worldInTextRes(targetWorld))),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                TextButton(onClick = onClose, modifier = Modifier.testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
                    Text(stringResource(R.string.action_close))
                }
            }
            ShipmentDialogContent(
                candidates = candidates,
                selectedIndex = selectedIndex,
                onSelectIndex = { selectedIndex = it },
                targetWorld = targetWorld,
                state = state,
                mode = mode,
                onAction = onAction,
                onClose = onClose,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

@Composable
private fun ShipmentDialogContent(
    candidates: List<Pair<BodyState, Pad>>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    targetWorld: BodyId,
    state: GameState,
    mode: NumberFormatMode,
    onAction: (SimInputEvent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (candidates.isEmpty()) {
        Text(
            text = stringResource(R.string.shipment_no_pads),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalOrbitColors.current.onSurfaceMuted
        )
        return
    }
    val (sourceBody, pad) = candidates[selectedIndex.coerceIn(candidates.indices)]
    val existing = Shipping.shipmentAt(state, sourceBody.id, pad.index)
    val capacity = Shipping.cargoOf(sourceBody, pad)
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (candidates.size > 1) PadPickerChips(candidates, selectedIndex, mode, onSelectIndex)
        ShipmentEditor(
            source = sourceBody,
            targets = listOf(targetWorld),
            initialTarget = targetWorld,
            initialManifest = if (existing?.target == targetWorld) existing.manifest else emptyMap(),
            capacity = capacity,
            mode = mode,
            hasExisting = existing != null && existing.target == targetWorld,
            onApply = { target, manifest ->
                onAction(SimInputEvent.ConfigureShipment(sourceBody.id, pad.index, target, manifest))
                onClose()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PadPickerChips(
    candidates: List<Pair<BodyState, Pad>>,
    selectedIndex: Int,
    mode: NumberFormatMode,
    onPick: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.shipment_pad_picker),
            style = MaterialTheme.typography.labelMedium,
            color = LocalOrbitColors.current.onSurfaceMuted
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            candidates.forEachIndexed { idx, (body, pad) ->
                val cap = NumberFormatter.format(Shipping.cargoOf(body, pad), mode)
                FilterChip(
                    selected = idx == selectedIndex,
                    onClick = { onPick(idx) },
                    label = {
                        Text(
                            stringResource(
                                R.string.shipment_pad_option,
                                stringResource(worldNameRes(body.id)),
                                pad.index + 1,
                                cap
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun DockedProgressCard(
    state: GameState,
    body: BodyState,
    pad: Pad,
    shipment: PadShipment,
    fuelNeeded: Double,
    mode: NumberFormatMode,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val cargoTarget = shipment.targetTotal.coerceAtLeast(EPS)
    val cargoProgress = (shipment.loadedTotal / cargoTarget).toFloat().coerceIn(0f, 1f)
    val fuelProgress = if (fuelNeeded > EPS) (shipment.fuelLoaded / fuelNeeded).toFloat().coerceIn(0f, 1f) else 1f
    val statusText = shipmentStatusText(state, body, pad, shipment)
    val canLaunchNow =
        !Weather.isStorm(body, state) &&
            shipment.loadedTotal >= Shipping.SMALLEST_LOAD &&
            body.stock(ResourceType.FUEL) + shipment.fuelLoaded + EPS >= fuelNeeded

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surface, RoundedCornerShape(10.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.shipment_route_summary, stringResource(worldInTextRes(shipment.target))),
                style = MaterialTheme.typography.titleSmall,
                color = tokens.onSurface
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = if (shipment.isPaused) tokens.warningAmber else tokens.primaryAccent
            )
        }
        Text(
            text =
                stringResource(
                    R.string.shipment_cargo_progress,
                    NumberFormatter.format(shipment.loadedTotal, mode),
                    NumberFormatter.format(shipment.targetTotal, mode)
                ),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurface
        )
        LinearProgressIndicator(progress = { cargoProgress }, modifier = Modifier.fillMaxWidth())
        if (fuelNeeded > EPS) {
            Text(
                text =
                    stringResource(
                        R.string.shipment_fuel_progress,
                        NumberFormatter.format(shipment.fuelLoaded, mode),
                        NumberFormatter.format(fuelNeeded, mode)
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
            )
            LinearProgressIndicator(progress = { fuelProgress }, modifier = Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onAction(SimInputEvent.PauseShipment(body.id, pad.index, !shipment.isPaused)) },
                modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag(OrbitTestTags.SHIPMENT_PAUSE_BTN)
            ) {
                Text(
                    text = stringResource(if (shipment.isPaused) R.string.action_resume else R.string.action_pause),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Button(
                onClick = { onAction(SimInputEvent.LaunchShipmentNow(body.id, pad.index)) },
                enabled = canLaunchNow,
                modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag(OrbitTestTags.SHIPMENT_LAUNCH_NOW_BTN)
            ) {
                Text(stringResource(R.string.shipment_launch_now), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun shipmentStatusText(
    state: GameState,
    body: BodyState,
    pad: Pad,
    shipment: PadShipment
): String =
    when {
        shipment.isPaused -> stringResource(R.string.shipment_status_paused)
        Weather.isStorm(body, state) -> stringResource(R.string.shipment_status_storm)
        Shipping.activeLoadRates(body, pad, state).isNotEmpty() -> stringResource(R.string.shipment_status_loading)
        else -> stringResource(R.string.shipment_waiting_stock)
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShipmentEditor(
    source: BodyState,
    targets: List<BodyId>,
    initialTarget: BodyId,
    initialManifest: Map<ResourceType, Double>,
    capacity: Double,
    mode: NumberFormatMode,
    hasExisting: Boolean,
    onApply: (BodyId, Map<ResourceType, Double>) -> Unit
) {
    val tokens = LocalOrbitColors.current
    var target by remember(source.id, initialTarget) { mutableStateOf(initialTarget) }
    var draft by remember(source.id, initialTarget, initialManifest) { mutableStateOf(initialManifest) }
    val selectedTotal = draft.values.sum()
    val resources = source.silo.known

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (targets.size > 1) {
            Text(
                text = stringResource(R.string.shipment_destination),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (world in targets) {
                    FilterChip(
                        selected = world == target,
                        onClick = { target = world },
                        label = { Text(stringResource(worldNameRes(world))) }
                    )
                }
            }
        }
        EditorCapacityHeader(
            selectedTotal = selectedTotal,
            capacity = capacity,
            mode = mode,
            onEvenSplit = {
                val active = draft.keys.ifEmpty { resources.toSet() }
                val each = if (active.isEmpty()) 0.0 else capacity / active.size
                draft = active.associateWith { each }
            },
            onClear = { draft = emptyMap() }
        )
        for (resource in resources) {
            val current = draft[resource] ?: 0.0
            val others = selectedTotal - current
            val maxForThis = (capacity - others).coerceAtLeast(0.0)
            ResourceDraftRow(
                resource = resource,
                stock = source.stock(resource),
                selected = current,
                maxAllowed = maxForThis,
                capacity = capacity,
                mode = mode,
                onChange = { next ->
                    draft = if (next <= EPS) draft - resource else draft + (resource to min(next, maxForThis))
                }
            )
        }
        Button(
            onClick = { onApply(target, draft) },
            enabled = selectedTotal >= Shipping.SMALLEST_LOAD,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag(OrbitTestTags.SHIPMENT_SAVE_BTN)
        ) {
            Text(
                text = stringResource(if (hasExisting) R.string.shipment_update else R.string.shipment_save),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun ResourceDraftRow(
    resource: ResourceType,
    stock: Double,
    selected: Double,
    maxAllowed: Double,
    capacity: Double,
    mode: NumberFormatMode,
    onChange: (Double) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val cap = capacity.coerceAtLeast(1.0)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag(OrbitTestTags.shipmentResource(resource.name)),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceIcon(resource, size = 18.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(resourceNameRes(resource)),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.onSurface
                )
                Text(
                    text = stringResource(R.string.shipment_stock_avail, NumberFormatter.format(floor(stock), mode)),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurfaceMuted
                )
            }
            Text(
                text = NumberFormatter.format(selected, mode),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected > EPS) tokens.primaryAccent else tokens.onSurfaceMuted
            )
        }
        Slider(
            value = selected.toFloat().coerceIn(0f, cap.toFloat()),
            onValueChange = { onChange(min(it.toDouble(), maxAllowed)) },
            valueRange = 0f..cap.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickFillButton(R.string.shipment_quarter) { onChange(min(capacity * QUARTER, maxAllowed)) }
            QuickFillButton(R.string.shipment_half) { onChange(min(capacity * HALF, maxAllowed)) }
            QuickFillButton(R.string.shipment_max) { onChange(maxAllowed) }
        }
    }
}

@Composable
private fun QuickFillButton(
    label: Int,
    onClick: () -> Unit
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 32.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun EditorCapacityHeader(
    selectedTotal: Double,
    capacity: Double,
    mode: NumberFormatMode,
    onEvenSplit: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text =
                stringResource(
                    R.string.shipment_selected_cap,
                    NumberFormatter.format(selectedTotal, mode),
                    NumberFormatter.format(capacity, mode)
                ),
            style = MaterialTheme.typography.labelLarge,
            color = LocalOrbitColors.current.onSurface
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onEvenSplit) {
                Text(stringResource(R.string.shipment_even_split), style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onClear) {
                Text(stringResource(R.string.shipment_clear), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
