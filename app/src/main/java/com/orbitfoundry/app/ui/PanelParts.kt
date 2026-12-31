package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionEffect
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyBudget
import com.orbitfoundry.sim.Change
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.PowerBar
import com.orbitfoundry.ui.components.PowerReading
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.ceil

@Composable
internal fun PanelHeader(
    title: String,
    subtitle: String?,
    closeTag: String,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = tokens.onSurface)
            if (subtitle != null) {
                Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
            }
        }
        TextButton(onClick = onClose, modifier = Modifier.testTag(closeTag)) {
            Text(
                text = stringResource(R.string.action_close),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primaryAccent
            )
        }
    }
}

@Composable
internal fun OverlayHeader(
    title: String,
    onClose: () -> Unit
) = PanelHeader(title = title, subtitle = null, closeTag = OrbitTestTags.OVERLAY_CLOSE_BTN, onClose = onClose)

/** A button that says what it costs. Whatever is short stands out and says how much is missing. */
@Composable
internal fun PriceButton(
    label: String,
    price: Price,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = tokens.primaryAccent,
                contentColor = tokens.background,
                disabledContainerColor = tokens.surfaceElevated,
                disabledContentColor = tokens.onSurface
            ),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
            PriceLine(price, if (enabled) tokens.background else tokens.onSurface, Alignment.CenterHorizontally)
        }
    }
}

/** What something costs and what the player has. */
internal data class Price(
    val cost: Map<ResourceType, Double>,
    val pool: Map<ResourceType, Double>,
    val mode: NumberFormatMode
) {
    val isAffordable: Boolean
        get() = ActionProcessor.canAfford(pool, cost)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PriceLine(
    price: Price,
    color: Color,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp, alignment),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for ((resource, needed) in price.cost) {
            val missing = ceil(needed - (price.pool[resource] ?: 0.0))
            val name = stringResource(resourceNameRes(resource))
            val amount = NumberFormatter.format(needed, price.mode)
            val shade = if (missing > 0.0) tokens.warningAmber else color
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                ResourceIcon(resource)
                Text(
                    text =
                        if (missing > 0.0) {
                            val more = NumberFormatter.format(missing, price.mode)
                            stringResource(R.string.cost_short, amount, name, more)
                        } else {
                            stringResource(R.string.cost_met, amount, name)
                        },
                    style = MaterialTheme.typography.labelLarge,
                    color = shade
                )
            }
        }
    }
}

/** Where an action would move the power bar. Says nothing for one that doesn't touch the power. */
@Composable
internal fun PowerPreview(
    budget: BodyBudget,
    effect: ActionEffect
) {
    if (NumberFormatter.shownPowerChange(effect.sparePower) == 0.0) return
    val made = budget.powerProduced
    val needed = budget.powerDemand
    PowerBar(PowerReading.of(made, needed, made + effect.powerProduced, needed + effect.powerNeeded))
}

private const val NO_CHANGE = "0"

/** One line of a preview. */
internal data class EffectLine(
    val text: String,
    val isGood: Boolean
)

/** What an action would change, as the game itself works it out. */
@Composable
internal fun effectLines(
    effect: ActionEffect,
    settings: SettingsState
): List<EffectLine> {
    val mode = settings.numberFormatMode
    val lines = mutableListOf<EffectLine>()
    for ((resource, change) in effect.rates) {
        if (NumberFormatter.format(change, mode) == NO_CHANGE) continue
        val name = stringResource(resourceNameRes(resource))
        lines += EffectLine("${NumberFormatter.formatRate(change, mode)} $name", change > 0.0)
    }
    val power = NumberFormatter.shownPowerChange(effect.sparePower)
    if (power != 0.0) lines += EffectLine(NumberFormatter.formatPower(power, mode), power > 0.0)
    for (change in effect.temperature.values) {
        val degrees = shownDegrees(change, settings.temperatureUnit)
        if (degrees != 0L) lines += EffectLine(temperatureChangeText(degrees, settings.temperatureUnit), degrees < 0L)
    }
    if (effect.storage != 0.0) {
        val label = stringResource(R.string.effect_storage)
        lines += EffectLine("${signed(effect.storage, mode)} $label", effect.storage > 0.0)
    }
    speedLine(R.string.effect_planet_speed, null, effect.power)?.let { lines += it }
    for ((district, change) in effect.heat) {
        speedLine(R.string.effect_district_speed, district, change)?.let { lines += it }
    }
    return lines
}

private fun signed(
    value: Double,
    mode: NumberFormatMode
): String = if (value > 0.0) "+${NumberFormatter.format(value, mode)}" else NumberFormatter.format(value, mode)

/** Only worth a line when buildings would really run faster or slower. */
@Composable
private fun speedLine(
    textRes: Int,
    district: DistrictId?,
    change: Change
): EffectLine? {
    val before = ThrottleCalculator.computeSoftThrottleFromRatio(change.before)
    val after = ThrottleCalculator.computeSoftThrottleFromRatio(change.after)
    val from = NumberFormatter.formatPercent(before)
    val to = NumberFormatter.formatPercent(after)
    if (from == to) return null
    val text =
        if (district == null) {
            stringResource(textRes, from, to)
        } else {
            stringResource(textRes, stringResource(districtNameRes(district)), from, to)
        }
    return EffectLine(text, after > before)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EffectSummary(
    lines: List<EffectLine>,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (line in lines) {
            Text(
                text = line.text,
                style = MaterialTheme.typography.labelMedium,
                color = if (line.isGood) tokens.balanced else tokens.onSurfaceMuted
            )
        }
    }
}

@Composable
internal fun Tag(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = LocalOrbitColors.current.onSurface,
        modifier =
            modifier
                .background(color.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}
