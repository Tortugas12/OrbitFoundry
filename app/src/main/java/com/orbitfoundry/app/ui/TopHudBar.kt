package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyProductionStep
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.OverdriveState
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.abs
import kotlin.math.floor

/** Shown from the start. The others appear with the first of their kind. */
private val alwaysShown = setOf(ResourceType.ORE, ResourceType.ALLOYS)
private const val MIN_SHOWN_RATE = 0.05
private val warmPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)

/** Stock and what it is doing, spare power, and the few things to press. A narrow window gives the stock its own line. */
@Composable
internal fun TopHudBar(
    state: GameState,
    bodyId: BodyId,
    isNarrow: Boolean,
    onTriggerOverdrive: () -> Unit,
    stage: SupplyStage,
    onOpenSettings: () -> Unit,
    tabs: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(modifier = modifier.fillMaxWidth().testTag(OrbitTestTags.TOP_HUD).background(tokens.surface)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChipRow(modifier = Modifier.weight(1f)) {
                PowerChip(state, bodyId)
                if (!isNarrow) StockChips(state, bodyId, stage)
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
        if (isNarrow) {
            ChipRow(modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 6.dp)) {
                StockChips(state, bodyId, stage, stacked = true)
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
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun PowerChip(
    state: GameState,
    bodyId: BodyId
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val budget = remember(state) { ThrottleCalculator.computeBodyBudget(state.body(bodyId), state) }
    val lowPower = budget.powerRatio < 1.0
    HudChip(
        name = stringResource(R.string.hud_power_label),
        value = NumberFormatter.formatPower(budget.sparePower, mode),
        trend = if (lowPower) stringResource(R.string.hud_low) else "",
        trendColor = tokens.warningAmber
    ) {
        if (lowPower) {
            StatusBadgeDot(StatusHealth.POWER_SOFT_THROTTLED, stringResource(R.string.hud_low))
        } else {
            GlyphIcon(HudGlyph.POWER, tokens.warningAmber)
        }
    }
}

@Composable
private fun StockChips(
    state: GameState,
    bodyId: BodyId,
    stage: SupplyStage,
    stacked: Boolean = false
) {
    val tokens = LocalOrbitColors.current
    val body = state.body(bodyId)
    val mode = state.settings.numberFormatMode
    val budget = remember(state) { ThrottleCalculator.computeBodyBudget(body, state) }
    val rates = remember(state) { BodyProductionStep.observedRatesPerSec(body, state) }
    for (resource in ResourceType.entries) {
        val stock = body.stock(resource)
        val rate = rates[resource] ?: 0.0
        if (resource !in alwaysShown && stock < 1.0 && rate <= 0.0) continue
        val isFull = stock >= budget.storageCap
        HudChip(
            name = stringResource(resourceNameRes(resource)),
            value = NumberFormatter.format(floor(stock), mode),
            trend =
                when {
                    isFull -> stringResource(R.string.hud_full)
                    abs(rate) < MIN_SHOWN_RATE -> ""
                    else -> NumberFormatter.formatRate(rate, mode)
                },
            trendColor = if (rate > 0.0 && !isFull) tokens.balanced else tokens.onSurfaceMuted,
            modifier = Modifier.onGloballyPositioned { stage.counters[resource] = it.boundsInRoot().center },
            stacked = stacked
        ) { ResourceIcon(resource, tokens.primaryAccent) }
    }
}

/** Screen readers hear the name that sighted players get from the icon's shape. */
@Composable
private fun HudChip(
    name: String,
    value: String,
    trend: String,
    trendColor: Color,
    modifier: Modifier = Modifier,
    stacked: Boolean = false,
    icon: @Composable () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val description = stringResource(R.string.hud_chip_description, name, value, trend)
    Row(
        modifier =
            modifier
                .clearAndSetSemantics { contentDescription = description }
                .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        if (stacked) {
            // The second line keeps its place while empty, so the bar never changes height.
            Column {
                Text(text = value, style = MaterialTheme.typography.labelLarge, color = tokens.onSurface)
                Text(text = trend, style = MaterialTheme.typography.labelSmall, color = trendColor)
            }
        } else {
            Text(text = value, style = MaterialTheme.typography.labelLarge, color = tokens.onSurface)
            if (trend.isNotEmpty()) {
                Text(text = trend, style = MaterialTheme.typography.labelSmall, color = trendColor)
            }
        }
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
