package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyProductionStep
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.OverdriveState
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.PowerBar
import com.orbitfoundry.ui.components.PowerReading
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.components.StorageBar
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.abs
import kotlin.math.floor

private const val MIN_SHOWN_RATE = 0.05
private const val WORLDS_BESIDE_STOCK = 2
private val warmPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)

/** Stock and how full its space is, power made and needed, and the few things to press. */
@Composable
internal fun TopHudBar(
    state: GameState,
    bodyId: BodyId,
    isNarrow: Boolean,
    onTriggerOverdrive: () -> Unit,
    stage: SupplyStage,
    onOpenSettings: () -> Unit,
    onOpenSilo: () -> Unit,
    tabs: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    // The stock gets its own line where the window is narrow, or once the names of many worlds would push it out of view.
    val hasStockLine = isNarrow || state.bodies.values.count { it.unlocked } > WORLDS_BESIDE_STOCK
    Column(modifier = modifier.fillMaxWidth().testTag(OrbitTestTags.TOP_HUD).background(tokens.surface)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = if (hasStockLine) 4.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isNarrow) {
                PowerMeter(state, bodyId, isNarrow, Modifier.weight(1f))
            } else if (hasStockLine) {
                Box(modifier = Modifier.weight(1f)) { PowerMeter(state, bodyId, isNarrow) }
            } else {
                ChipRow(modifier = Modifier.weight(1f)) {
                    PowerMeter(state, bodyId, isNarrow)
                    StockChips(state, bodyId, stage, onOpenSilo)
                }
            }
            if (!isNarrow) tabs()
            OverdriveButton(state.overdrive, onTriggerOverdrive)
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag(OrbitTestTags.SETTINGS_BTN)) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                    tint = tokens.onSurface
                )
            }
        }
        if (hasStockLine) {
            ChipRow(modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 6.dp)) {
                StockChips(state, bodyId, stage, onOpenSilo)
            }
        }
    }
}

@Composable
private fun ChipRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

/** What is made and what the factory needs, in words and as a bar. */
@Composable
private fun PowerMeter(
    state: GameState,
    bodyId: BodyId,
    isNarrow: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val budget = remember(state, bodyId) { ThrottleCalculator.computeBodyBudget(state.body(bodyId), state) }
    val isLow = budget.powerRatio < 1.0
    val made = stringResource(R.string.hud_power_made, NumberFormatter.formatPowerTotal(budget.powerFromAll, mode))
    val needed = stringResource(R.string.hud_power_needed, NumberFormatter.formatPowerTotal(budget.powerDemand, mode))
    val name = stringResource(R.string.hud_power_label)
    val low = if (isLow) stringResource(R.string.hud_low) else ""
    Row(
        modifier =
            modifier
                .testTag(OrbitTestTags.POWER_METER)
                .clearAndSetSemantics { contentDescription = "$name: $made, $needed. $low" }
                .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLow) StatusBadgeDot(StatusHealth.POWER_SOFT_THROTTLED, low) else PowerIcon()
        Column(modifier = Modifier.width(IntrinsicSize.Max), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val color = if (isLow) tokens.warningAmber else tokens.onSurface
            val style = MaterialTheme.typography.labelMedium
            if (isNarrow) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = made, style = style, color = color, maxLines = 1)
                    Text(text = needed, style = style, color = color, maxLines = 1)
                }
            } else {
                Text(text = made, style = style, color = color)
                Text(text = needed, style = style, color = color)
            }
            PowerBar(PowerReading.of(budget.powerFromAll, budget.powerDemand))
        }
    }
}

@Composable
private fun StockChips(
    state: GameState,
    bodyId: BodyId,
    stage: SupplyStage,
    onOpenSilo: () -> Unit
) {
    val body = state.body(bodyId)
    BatteryChip(state, body)
    val rates = remember(state, bodyId) { BodyProductionStep.observedRatesPerSec(body, state) }
    for (resource in body.silo.known) {
        StockChip(
            resource = resource,
            stock = body.stock(resource),
            space = CommonSilo.spaceFor(body.silo, resource),
            rate = rates[resource] ?: 0.0,
            mode = state.settings.numberFormatMode,
            onClick = onOpenSilo,
            modifier = Modifier.onGloballyPositioned { stage.counters[resource] = it.boundsInRoot().center }
        )
    }
}

/** Tapping one leads to the silo. Screen readers hear the name that sighted players get from the picture. */
@Composable
private fun StockChip(
    resource: ResourceType,
    stock: Double,
    space: Double,
    rate: Double,
    mode: NumberFormatMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(8.dp)
    val isFull = stock >= space
    val value = NumberFormatter.format(floor(stock), mode)
    val trend =
        when {
            space <= 0.0 -> stringResource(R.string.hud_no_space)
            isFull -> stringResource(R.string.hud_full)
            abs(rate) < MIN_SHOWN_RATE -> ""
            else -> NumberFormatter.formatRate(rate, mode)
        }
    val name = stringResource(resourceNameRes(resource))
    val description =
        stringResource(R.string.hud_stock_description, name, value, NumberFormatter.format(space, mode), trend)
    Column(
        modifier =
            modifier
                .testTag(OrbitTestTags.stockChip(resource.name))
                .clip(shape)
                .background(tokens.surfaceElevated)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.hud_open_silo),
                    onClick = onClick
                ).semantics { contentDescription = description }
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .width(IntrinsicSize.Max)
                .widthIn(min = 56.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceIcon(resource, size = 21.dp)
            // The second line keeps its place while empty, so the bar never changes height.
            Column {
                Text(text = value, style = MaterialTheme.typography.labelLarge, color = tokens.onSurface)
                Text(
                    text = trend,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        when {
                            isFull -> tokens.warningAmber
                            rate > 0.0 -> tokens.balanced
                            else -> tokens.onSurfaceMuted
                        }
                )
            }
        }
        StorageBar(resource, if (space > 0.0) (stock / space).toFloat() else 0f, Modifier.fillMaxWidth())
    }
}

@Composable
private fun OverdriveButton(
    overdrive: OverdriveState,
    onTrigger: () -> Unit
) {
    val label =
        when {
            overdrive.isActive ->
                stringResource(
                    R.string.action_overdrive_active,
                    NumberFormatter.formatDuration(overdrive.activeRemainingSec.toLong())
                )
            overdrive.cooldownRemainingSec > 0.0 ->
                stringResource(
                    R.string.action_overdrive_cd,
                    NumberFormatter.formatDuration(overdrive.cooldownRemainingSec.toLong())
                )
            else -> stringResource(R.string.action_overdrive)
        }
    WarmButton(label, OrbitTestTags.OVERDRIVE_BTN, overdrive.cooldownRemainingSec <= 0.0, onTrigger)
}

/** Amber button whose label stays readable in all three themes. */
@Composable
private fun WarmButton(
    label: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        contentPadding = warmPadding,
        modifier = Modifier.heightIn(min = 36.dp).testTag(tag),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = tokens.warningAmber,
                contentColor = tokens.onWarm,
                disabledContainerColor = tokens.surfaceElevated,
                disabledContentColor = tokens.onSurfaceMuted
            )
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
