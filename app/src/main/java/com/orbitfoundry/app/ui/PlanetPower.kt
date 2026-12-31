package com.orbitfoundry.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionEffect
import com.orbitfoundry.sim.BodyBudget
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.components.PowerBar
import com.orbitfoundry.ui.components.PowerReading
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** The power of the whole planet, to stand below a district's temperature. [next] is the action on offer. */
@Composable
internal fun PlanetPower(
    state: GameState,
    body: BodyState,
    budget: BodyBudget,
    next: ActionEffect? = null
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val made = budget.powerFromAll
    val needed = budget.powerDemand
    val nextMade = made + (next?.powerProduced ?: 0.0)
    val nextNeeded = needed + (next?.powerNeeded ?: 0.0)
    val isLow = budget.powerRatio < 1.0
    val neededText = stringResource(R.string.hud_power_needed, amountText(needed, nextNeeded, mode))
    val madeText = stringResource(R.string.hud_power_made, amountText(made, nextMade, mode))
    val name = stringResource(R.string.hud_power_label)
    val low = if (isLow) stringResource(R.string.hud_low) else ""
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.PLANET_POWER)
                .clearAndSetSemantics { contentDescription = "$name: $neededText, $madeText. $low" },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLow) StatusBadgeDot(StatusHealth.POWER_SOFT_THROTTLED, low) else PowerIcon()
            Text(
                text = neededText,
                style = MaterialTheme.typography.labelLarge,
                color = if (isLow) tokens.warningAmber else tokens.onSurface
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(text = madeText, style = MaterialTheme.typography.labelMedium, color = tokens.onSurfaceMuted)
        }
        PowerBar(PowerReading.of(made, needed, nextMade, nextNeeded))
    }
    BatteryAndNight(state, body, budget)
}

@Composable
private fun amountText(
    now: Double,
    next: Double,
    mode: NumberFormatMode
): String {
    val before = NumberFormatter.formatPowerTotal(now, mode)
    val after = NumberFormatter.formatPowerTotal(next, mode)
    return if (before == after) before else before + stringResource(R.string.now_arrow) + after
}
