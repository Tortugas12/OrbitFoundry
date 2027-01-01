package com.orbitfoundry.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Ice
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Overdrive
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** For a closed district, what it takes to open it. For an open one, how warm it is and what belongs there. */
@Composable
internal fun DistrictPanel(
    state: GameState,
    body: BodyState,
    districtId: DistrictId,
    onOpen: () -> Unit,
    onOverdrive: () -> Unit,
    exits: MenuExits
) {
    val tokens = LocalOrbitColors.current
    val def = Districts.def(districtId)
    val isOpen = districtId in body.openDistricts
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.DISTRICT_PANEL)
                .verticalScroll(remember(districtId) { ScrollState(0) }),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val pads =
            if (isOpen) {
                val free = body.freePads().count { Districts.districtOf(body.id, it.index) == districtId }
                stringResource(R.string.district_pads_free, free, def.padCount)
            } else {
                stringResource(R.string.district_pads, def.padCount)
            }
        PanelHeader(stringResource(districtNameRes(districtId)), pads, OrbitTestTags.PANEL_CLOSE_BTN, exits)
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
        if (def.windShare > 0.0) {
            Text(
                text = stringResource(R.string.district_wind, NumberFormatter.formatPercent(def.windShare)),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
        }
        if (def.hasRocks) {
            Text(
                text = stringResource(R.string.district_rocks),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
        }
        if (def.standsOnIce) {
            Text(
                text = stringResource(R.string.district_ice),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
        }
        if (isOpen) {
            HeatMeter(state, body, districtId)
            OverdriveSection(state, districtId, onOverdrive)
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
    val planet = ThrottleCalculator.computeBodyBudget(body, state)
    val budget = planet.districts[districtId] ?: return
    val coldest = Ice.coldLimitNow(body, districtId, state)
    DistrictThermometer(budget, state.settings.temperatureUnit, coldest = coldest)
    Text(
        text =
            if (budget.isHot) {
                stringResource(R.string.heat_hot, NumberFormatter.formatPercent(budget.thermalThrottle))
            } else if (coldest != null && budget.isCold) {
                stringResource(R.string.heat_frozen, NumberFormatter.formatPercent(budget.drillWork))
            } else {
                stringResource(R.string.heat_fine)
            },
        style = MaterialTheme.typography.labelMedium,
        color = tokens.onSurfaceMuted
    )
    PlanetPower(state, body, planet)
}

@Composable
private fun OverdriveSection(
    state: GameState,
    districtId: DistrictId,
    onOverdrive: () -> Unit
) {
    val overdrive = state.overdrive
    val isEverywhere = Overdrive.reachOf(state.body(districtId.bodyId)).districts > 1
    val time = { seconds: Double -> NumberFormatter.formatDuration(seconds.toLong()) }
    val label =
        when {
            Overdrive.isOn(state, districtId) ->
                stringResource(R.string.action_overdrive_active, time(overdrive.activeRemainingSec))
            overdrive.cooldownRemainingSec > 0.0 ->
                stringResource(R.string.action_overdrive_cd, time(overdrive.cooldownRemainingSec))
            else -> stringResource(if (isEverywhere) R.string.action_overdrive else R.string.action_overdrive_here)
        }
    val hotter = NumberFormatter.formatPercent(Overdrive.HEAT_FACTOR - 1.0)
    OutlinedButton(
        onClick = onOverdrive,
        enabled = overdrive.cooldownRemainingSec <= 0.0,
        modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.DISTRICT_OVERDRIVE_BTN)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
    Text(
        text =
            stringResource(
                if (isEverywhere) R.string.note_overdrive_everywhere else R.string.note_overdrive,
                hotter
            ),
        style = MaterialTheme.typography.labelSmall,
        color = LocalOrbitColors.current.onSurfaceMuted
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
    val price = Price(def.openCost, body.stockpiles, state.settings.numberFormatMode)
    val canOpen = Districts.canOpen(body, districtId)
    val after = def.after
    if (!canOpen && after != null) {
        Text(
            text = stringResource(R.string.district_open_after, stringResource(districtNameRes(after))),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.warningAmber
        )
    }
    PriceButton(
        label = stringResource(R.string.action_open_district),
        price = price,
        enabled = canOpen && price.isAffordable,
        tag = OrbitTestTags.OPEN_DISTRICT_BTN,
        onClick = onOpen
    )
}
