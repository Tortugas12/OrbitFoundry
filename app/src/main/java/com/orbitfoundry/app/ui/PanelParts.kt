package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.RatioChange
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.theme.LocalOrbitColors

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

/** A price with what the player has. A part that is still missing says so in words as well as in color. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CostChips(
    cost: Map<ResourceType, Double>,
    pool: Map<ResourceType, Double>,
    mode: NumberFormatMode,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for ((resource, needed) in cost) {
            val have = pool[resource] ?: 0.0
            val name = stringResource(resourceNameRes(resource))
            val price = NumberFormatter.format(needed, mode)
            val enough = have >= needed
            Row(
                modifier =
                    Modifier
                        .background(tokens.background.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ResourceIcon(resource, if (enough) tokens.primaryAccent else tokens.warningAmber)
                Text(
                    text =
                        if (enough) {
                            stringResource(R.string.cost_met, price, name)
                        } else {
                            stringResource(R.string.cost_short, NumberFormatter.format(have, mode), price, name)
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurface
                )
            }
        }
    }
}

/** One line of a preview. */
internal data class EffectLine(
    val text: String,
    val isGood: Boolean
)

/** What an action would change, as the game itself works it out. */
@Composable
internal fun effectLines(
    effect: ActionEffect,
    mode: NumberFormatMode
): List<EffectLine> {
    val lines = mutableListOf<EffectLine>()
    for ((resource, change) in effect.rates) {
        val name = stringResource(resourceNameRes(resource))
        lines += EffectLine("${NumberFormatter.formatRate(change, mode)} $name", change > 0.0)
    }
    val power = effect.powerProduced - effect.powerDemand
    if (power != 0.0) {
        lines += EffectLine("${signed(power, mode)} ${stringResource(R.string.hud_power_label)}", power > 0.0)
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
    change: RatioChange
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
