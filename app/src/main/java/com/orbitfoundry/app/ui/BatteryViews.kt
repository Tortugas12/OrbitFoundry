package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyBudget
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Nights
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.PowerYellow

private fun BodyBudget.chargeShare(body: BodyState): Double =
    if (batteryCapacity <= 0.0) 0.0 else (body.charge / batteryCapacity).coerceIn(0.0, 1.0)

private fun BodyBudget.flowText(mode: NumberFormatMode): String =
    if (NumberFormatter.formatPower(batteryFlow, mode) == NumberFormatter.formatPower(0.0, mode)) {
        ""
    } else {
        NumberFormatter.formatPower(batteryFlow, mode)
    }

/** How full all batteries together are, and what goes in or comes out. Nothing on a world without any. */
@Composable
internal fun BatteryChip(
    state: GameState,
    body: BodyState
) {
    val budget = remember(state, body.id) { ThrottleCalculator.computeBodyBudget(body, state) }
    if (budget.batteryCapacity <= 0.0) return
    val tokens = LocalOrbitColors.current
    val share = budget.chargeShare(body)
    val percent = NumberFormatter.formatPercent(share)
    val flow = budget.flowText(state.settings.numberFormatMode)
    val description = stringResource(R.string.battery_description, percent, flow)
    Row(
        modifier =
            Modifier
                .testTag(OrbitTestTags.BATTERY_CHIP)
                .clearAndSetSemantics { contentDescription = description }
                .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BatteryGauge(share.toFloat())
        Column {
            Text(text = percent, style = MaterialTheme.typography.labelLarge, color = tokens.onSurface)
            val color = if (budget.batteryFlow < 0.0) tokens.warningAmber else tokens.balanced
            Text(text = flow, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

/** Below the power bar: what the batteries hold, and how fast the planet is once the sun is gone. */
@Composable
internal fun BatteryAndNight(
    state: GameState,
    body: BodyState,
    budget: BodyBudget
) {
    val outlook = remember(state, body.id) { Nights.outlook(body, state) } ?: return
    val mode = state.settings.numberFormatMode
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (budget.batteryCapacity > 0.0) {
            val share = budget.chargeShare(body)
            val full = stringResource(R.string.battery_charge, NumberFormatter.formatPercent(share))
            FactRow(stringResource(R.string.battery_label), "$full ${budget.flowText(mode)}") {
                BatteryGauge(share.toFloat())
            }
        }
        FactRow(stringResource(R.string.night_speed), NumberFormatter.formatPercent(outlook.speed))
    }
}

@Composable
private fun FactRow(
    label: String,
    value: String,
    picture: @Composable () -> Unit = {}
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        picture()
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = tokens.onSurfaceMuted)
        Spacer(modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = tokens.onSurface)
    }
}

@Composable
private fun BatteryGauge(share: Float) {
    val tokens = LocalOrbitColors.current
    Canvas(modifier = Modifier.size(width = 28.dp, height = 15.dp)) {
        val line = 1.5.dp.toPx()
        val tip = size.width * 0.09f
        val shell = Size(size.width - tip - line, size.height - line)
        val corner = CornerRadius(size.height * 0.2f)
        val inset = line * 2f
        val room = Size(shell.width - inset * 2f + line, shell.height - inset * 2f + line)
        val tipSize = Size(tip, size.height * 0.45f)
        drawRoundRect(tokens.onSurface, Offset(line / 2f, line / 2f), shell, corner, Stroke(line))
        drawRect(tokens.onSurface, Offset(size.width - tip, (size.height - tipSize.height) / 2f), tipSize)
        drawRect(PowerYellow, Offset(inset, inset), room.copy(width = room.width * share))
    }
}
