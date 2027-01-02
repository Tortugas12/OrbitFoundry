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
import com.orbitfoundry.sim.MissionPlanner
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Pad
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private const val TWO_SHIPS = 2.0
private const val FIVE_SHIPS = 5.0
private const val PERCENT_SCALE = 100
private const val EPS = 1e-6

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
            if (speedMult < 1.0 - EPS) {
                val faster = NumberFormatter.formatPercent(1.0 - speedMult)
                stringResource(R.string.pad_flight_speed, faster)
            } else {
                stringResource(R.string.pad_flight_speed_base)
            }
        Text(text = speedNote, style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
        Text(
            text = shipStatusText(status),
            style = MaterialTheme.typography.labelLarge,
            color = if (mission != null) tokens.primaryAccent else tokens.onSurface
        )
        if (mission != null) {
            val pct = ((mission.deliveredTotal / mission.targetTotal.coerceAtLeast(1.0)) * PERCENT_SCALE).roundToInt()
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
                    (mission.deliveredTotal / mission.targetTotal.coerceAtLeast(1.0)).toFloat().coerceIn(
                        0f,
                        1f
                    )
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
        OutlinedButton(
            onClick = onOpenMissions,
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).testTag(OrbitTestTags.SHIPPING_BTN)
        ) {
            Text(stringResource(R.string.missions_open_btn), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Modal opened from PlanetPopup's "Request resources" button to start a multi-trip supply mission to [targetWorld]. */
@Composable
internal fun RequestResourcesDialog(
    targetWorld: BodyId,
    state: GameState,
    onAction: (SimInputEvent) -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val sources =
        state.bodies.values
            .filter { it.unlocked && it.id != targetWorld }
            .filter { b -> b.pads.any { it.activeType == ModuleType.LAUNCH_PAD } }
    var selectedSourceId by remember(targetWorld, sources.size) { mutableStateOf(sources.firstOrNull()?.id) }
    val sourceBody = sources.firstOrNull { it.id == selectedSourceId } ?: sources.firstOrNull()
    val pads = sourceBody?.pads?.filter { it.activeType == ModuleType.LAUNCH_PAD }.orEmpty()
    var selectedPadIndex by remember(sourceBody?.id, pads.size) {
        val idle = pads.firstOrNull { Shipping.shipmentAt(state, sourceBody!!.id, it.index) == null }
        mutableStateOf(idle?.index ?: pads.firstOrNull()?.index)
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
                    .testTag(OrbitTestTags.SHIPMENT_DIALOG),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.request_title, stringResource(worldInTextRes(targetWorld))),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                TextButton(onClick = onClose, modifier = Modifier.testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
                    Text(stringResource(R.string.action_close))
                }
            }
            RequestDialogBody(
                sources = sources,
                sourceBody = sourceBody,
                pads = pads,
                selectedPadIndex = selectedPadIndex,
                onSelectSource = { selectedSourceId = it },
                onSelectPad = { selectedPadIndex = it },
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
private fun RequestDialogBody(
    sources: List<BodyState>,
    sourceBody: BodyState?,
    pads: List<Pad>,
    selectedPadIndex: Int?,
    onSelectSource: (BodyId) -> Unit,
    onSelectPad: (Int) -> Unit,
    targetWorld: BodyId,
    state: GameState,
    mode: NumberFormatMode,
    onAction: (SimInputEvent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (sourceBody == null || selectedPadIndex == null) {
        Text(
            text = stringResource(R.string.request_no_sources),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalOrbitColors.current.onSurfaceMuted
        )
        return
    }
    val pad = pads.firstOrNull { it.index == selectedPadIndex } ?: pads.first()
    val capacity = Shipping.cargoOf(sourceBody, pad)
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SourcePlanetChips(sources, sourceBody.id, onSelectSource)
        if (pads.size > 1) PadPickerChips(sourceBody, pads, pad.index, mode, onSelectPad)
        MissionAmountEditor(
            state = state,
            source = sourceBody,
            pad = pad,
            targetWorld = targetWorld,
            capacity = capacity,
            mode = mode,
            onStart = { manifest ->
                onAction(SimInputEvent.ConfigureShipment(sourceBody.id, pad.index, targetWorld, manifest))
                onClose()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourcePlanetChips(
    sources: List<BodyState>,
    selected: BodyId,
    onPick: (BodyId) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.request_source_planet),
            style = MaterialTheme.typography.labelMedium,
            color = LocalOrbitColors.current.onSurfaceMuted
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (body in sources) {
                FilterChip(
                    selected = body.id == selected,
                    onClick = { onPick(body.id) },
                    label = { Text(stringResource(worldNameRes(body.id))) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PadPickerChips(
    source: BodyState,
    pads: List<Pad>,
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
            for (pad in pads) {
                val cap = NumberFormatter.format(Shipping.cargoOf(source, pad), mode)
                FilterChip(
                    selected = pad.index == selectedIndex,
                    onClick = { onPick(pad.index) },
                    label = {
                        Text(
                            stringResource(
                                R.string.shipment_pad_option,
                                stringResource(worldNameRes(source.id)),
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
private fun MissionAmountEditor(
    state: GameState,
    source: BodyState,
    pad: Pad,
    targetWorld: BodyId,
    capacity: Double,
    mode: NumberFormatMode,
    onStart: (Map<ResourceType, Double>) -> Unit
) {
    val tokens = LocalOrbitColors.current
    var draft by remember(source.id, pad.index, targetWorld) { mutableStateOf<Map<ResourceType, Double>>(emptyMap()) }
    val total = draft.values.sum()
    val trips = if (total > EPS) ceil(total / capacity.coerceAtLeast(1.0)).toInt().coerceAtLeast(1) else 0
    val estSec = MissionPlanner.estimateNewMissionSec(state, source.id, pad.index, targetWorld, draft)
    val oneWaySec = MissionPlanner.flightTimeSec(source.id, targetWorld, pad)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.request_total_selected, NumberFormatter.format(total, mode)),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.onSurface
            )
            TextButton(onClick = { draft = emptyMap() }) {
                Text(stringResource(R.string.shipment_clear), style = MaterialTheme.typography.labelSmall)
            }
        }
        if (total >= Shipping.SMALLEST_LOAD) {
            Text(
                text =
                    stringResource(
                        R.string.request_mission_estimate,
                        NumberFormatter.formatDuration(estSec.toLong()),
                        trips,
                        NumberFormatter.formatDuration(oneWaySec.toLong())
                    ),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primaryAccent
            )
        }
        for (resource in source.silo.known) {
            val stock = source.stock(resource)
            val current = draft[resource] ?: 0.0
            val sliderMax = maxOf(capacity * FIVE_SHIPS, stock, 1.0)
            ResourceRequestRow(
                resource = resource,
                stock = stock,
                selected = current,
                capacity = capacity,
                sliderMax = sliderMax,
                mode = mode,
                onChange = { next -> draft = if (next <= EPS) draft - resource else draft + (resource to next) }
            )
        }
        Button(
            onClick = { onStart(draft) },
            enabled = total >= Shipping.SMALLEST_LOAD,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag(OrbitTestTags.SHIPMENT_SAVE_BTN)
        ) {
            Text(stringResource(R.string.request_start_mission), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ResourceRequestRow(
    resource: ResourceType,
    stock: Double,
    selected: Double,
    capacity: Double,
    sliderMax: Double,
    mode: NumberFormatMode,
    onChange: (Double) -> Unit
) {
    val tokens = LocalOrbitColors.current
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
            value = selected.toFloat().coerceIn(0f, sliderMax.toFloat()),
            onValueChange = { onChange(it.toDouble()) },
            valueRange = 0f..sliderMax.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            QuickFillButton(R.string.request_one_ship) { onChange(capacity) }
            QuickFillButton(R.string.request_two_ships) { onChange(capacity * TWO_SHIPS) }
            QuickFillButton(R.string.request_five_ships) { onChange(capacity * FIVE_SHIPS) }
            if (stock >= Shipping.SMALLEST_LOAD) {
                QuickFillButton(R.string.request_in_stock) { onChange(floor(stock)) }
            }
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
