package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.floor

private const val TWO_SHIPS = 2.0
private const val FIVE_SHIPS = 5.0
private const val ROW_EPS = 1e-6

@Composable
internal fun ResourceRequestRow(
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
                color = if (selected > ROW_EPS) tokens.primaryAccent else tokens.onSurfaceMuted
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

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SourcePlanetChips(
    sources: List<com.orbitfoundry.sim.BodyState>,
    selected: com.orbitfoundry.sim.BodyId,
    onPick: (com.orbitfoundry.sim.BodyId) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.request_source_planet),
            style = MaterialTheme.typography.labelMedium,
            color = LocalOrbitColors.current.onSurfaceMuted
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (body in sources) {
                androidx.compose.material3.FilterChip(
                    selected = body.id == selected,
                    onClick = { onPick(body.id) },
                    label = { Text(stringResource(worldNameRes(body.id))) }
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PadPickerChips(
    state: com.orbitfoundry.sim.GameState,
    source: com.orbitfoundry.sim.BodyState,
    pads: List<com.orbitfoundry.sim.Pad>,
    selectedIndex: Int?,
    mode: NumberFormatMode,
    onPick: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.shipment_pad_picker),
            style = MaterialTheme.typography.labelMedium,
            color = LocalOrbitColors.current.onSurfaceMuted
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (pad in pads) {
                val idle = isPadIdle(state, source.id, pad.index)
                val cap = NumberFormatter.format(Shipping.cargoOf(source, pad), mode)
                val labelText =
                    if (idle) {
                        stringResource(
                            R.string.shipment_pad_option,
                            stringResource(worldNameRes(source.id)),
                            pad.index + 1,
                            cap
                        )
                    } else {
                        stringResource(
                            R.string.request_pad_busy,
                            stringResource(worldNameRes(source.id)),
                            pad.index + 1
                        )
                    }
                androidx.compose.material3.FilterChip(
                    selected = idle && pad.index == selectedIndex,
                    enabled = idle,
                    onClick = { if (idle) onPick(pad.index) },
                    label = { Text(labelText) }
                )
            }
        }
    }
}
