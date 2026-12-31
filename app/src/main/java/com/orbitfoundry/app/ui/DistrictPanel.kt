package com.orbitfoundry.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.BudgetMeterBar
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** For a closed district, what it takes to open it. For an open one, how warm it is and what belongs there. */
@Composable
internal fun DistrictPanel(
    state: GameState,
    body: BodyState,
    districtId: DistrictId,
    onOpen: () -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val def = Districts.def(districtId)
    val isOpen = districtId in body.openDistricts
    Column(
        modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.DISTRICT_PANEL),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val pads =
            if (isOpen) {
                val free = body.freePads().count { Districts.districtOf(body.id, it.index) == districtId }
                stringResource(R.string.district_pads_free, free, def.padCount)
            } else {
                stringResource(R.string.district_pads, def.padCount)
            }
        PanelHeader(stringResource(districtNameRes(districtId)), pads, OrbitTestTags.PANEL_CLOSE_BTN, onClose)
        Text(
            text = stringResource(districtDescRes(districtId)),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurface
        )
        val fits =
            def.fits.map {
                stringResource(
                    moduleNameRes(it)
                )
            }.joinToString(stringResource(R.string.list_separator))
        Text(
            text =
                stringResource(R.string.district_fits, NumberFormatter.formatPercent(Districts.FIT_BONUS), fits),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurfaceMuted
        )
        if (isOpen) {
            HeatMeter(state, body, districtId)
        } else {
            OpenSection(state, body, districtId, onOpen)
        }
    }
}

@Composable
private fun HeatMeter(
    state: GameState,
    body: BodyState,
    districtId: DistrictId
) {
    val tokens = LocalOrbitColors.current
    val budget = ThrottleCalculator.computeBodyBudget(body, state).districts[districtId] ?: return
    val mode = state.settings.numberFormatMode
    BudgetMeterBar(
        label = stringResource(R.string.heat_label),
        valueText =
            stringResource(
                R.string.heat_value,
                NumberFormatter.format(budget.heat, mode),
                NumberFormatter.format(budget.cooling, mode)
            ),
        fraction = if (budget.cooling > 0.0) (budget.heat / budget.cooling).toFloat() else 0f,
        barColor = if (budget.isHot) tokens.heatAlert else tokens.balanced
    )
    Text(
        text =
            if (budget.isHot) {
                stringResource(R.string.heat_hot, NumberFormatter.formatPercent(budget.thermalThrottle))
            } else {
                stringResource(R.string.heat_fine)
            },
        style = MaterialTheme.typography.labelMedium,
        color = tokens.onSurfaceMuted
    )
}

@Composable
private fun OpenSection(
    state: GameState,
    body: BodyState,
    districtId: DistrictId,
    onOpen: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val def = Districts.def(districtId)
    CostChips(def.openCost, body.stockpiles, state.settings.numberFormatMode)
    val canOpen = Districts.canOpen(body, districtId)
    val after = def.after
    if (!canOpen && after != null) {
        Text(
            text = stringResource(R.string.district_open_after, stringResource(districtNameRes(after))),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.warningAmber
        )
    }
    Button(
        onClick = onOpen,
        enabled = canOpen && ActionProcessor.canAfford(body.stockpiles, def.openCost),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = tokens.primaryAccent,
                contentColor = tokens.background,
                disabledContainerColor = tokens.surfaceElevated,
                disabledContentColor = tokens.onSurfaceMuted
            ),
        modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.OPEN_DISTRICT_BTN)
    ) {
        Text(stringResource(R.string.action_open_district), style = MaterialTheme.typography.labelMedium)
    }
}
