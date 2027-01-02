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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyBudget
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Ice
import com.orbitfoundry.sim.Nights
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.Weather
import com.orbitfoundry.ui.components.PowerBar
import com.orbitfoundry.ui.components.PowerReading
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.components.StorageBar
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private const val MIN_SHOWN_RATE = 0.05
private const val SECONDS_PER_MIN = 60.0

@Composable
internal fun PowerOverviewCard(
    budget: BodyBudget,
    mode: NumberFormatMode
) {
    val tokens = LocalOrbitColors.current
    val isLow = budget.powerRatio < 1.0
    val made = stringResource(R.string.hud_power_made, NumberFormatter.formatPowerTotal(budget.powerFromAll, mode))
    val needed = stringResource(R.string.hud_power_needed, NumberFormatter.formatPowerTotal(budget.powerDemand, mode))
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(12.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLow) StatusBadgeDot(StatusHealth.POWER_SOFT_THROTTLED, stringResource(R.string.hud_low))
                Text(
                    text = made,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isLow) tokens.warningAmber else tokens.onSurface
                )
            }
            Text(
                text = needed,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
        }
        PowerBar(PowerReading.of(budget.powerFromAll, budget.powerDemand), Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EnvironmentAndDistricts(
    body: BodyState,
    budget: BodyBudget,
    state: GameState
) {
    val tokens = LocalOrbitColors.current
    val envNote = environmentNote(body, state)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.planet_districts_title),
                style = MaterialTheme.typography.titleSmall,
                color = tokens.onSurface
            )
            if (envNote != null) {
                Text(text = envNote, style = MaterialTheme.typography.labelSmall, color = tokens.warningAmber)
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (districtId in body.openDistricts) {
                DistrictChip(body, districtId, budget, state)
            }
        }
    }
}

@Composable
private fun DistrictChip(
    body: BodyState,
    districtId: DistrictId,
    budget: BodyBudget,
    state: GameState
) {
    val tokens = LocalOrbitColors.current
    val district = budget.districts[districtId] ?: return
    val coldest = Ice.coldLimitNow(body, districtId, state)
    val health =
        when {
            district.isHot -> StatusHealth.HEAT_SOFT_THROTTLED
            district.isCold && coldest != null -> StatusHealth.FROZEN
            else -> StatusHealth.BALANCED
        }
    val temp = temperatureText(district.temperature, state.settings.temperatureUnit)
    Row(
        modifier =
            Modifier
                .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusBadgeDot(health, stringResource(districtNameRes(districtId)))
        Text(
            text = "${stringResource(districtNameRes(districtId))} · $temp",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurface
        )
    }
}

@Composable
internal fun ProductionSection(
    body: BodyState,
    rates: Map<ResourceType, Double>,
    mode: NumberFormatMode
) {
    val tokens = LocalOrbitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.planet_production_title),
            style = MaterialTheme.typography.titleSmall,
            color = tokens.onSurface
        )
        for (resource in body.silo.known) {
            val stock = body.stock(resource)
            val space = CommonSilo.spaceFor(body.silo, resource)
            val rate = rates[resource] ?: 0.0
            ResourceStatRow(resource, stock, space, rate, mode)
        }
    }
}

@Composable
private fun ResourceStatRow(
    resource: ResourceType,
    stock: Double,
    space: Double,
    rate: Double,
    mode: NumberFormatMode
) {
    val tokens = LocalOrbitColors.current
    val isFull = space > 0.0 && stock >= space
    val rateText =
        when {
            space <= 0.0 -> stringResource(R.string.hud_no_space)
            isFull -> stringResource(R.string.hud_full)
            abs(rate) < MIN_SHOWN_RATE -> ""
            else -> NumberFormatter.formatRate(rate, mode)
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceIcon(resource, size = 20.dp)
            Text(
                text = stringResource(resourceNameRes(resource)),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${NumberFormatter.format(floor(stock), mode)} / ${NumberFormatter.format(space, mode)}",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
            if (rateText.isNotEmpty()) {
                Text(
                    text = rateText,
                    style = MaterialTheme.typography.labelMedium,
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
private fun environmentNote(
    body: BodyState,
    state: GameState
): String? =
    when {
        Catalog.bodyDef(body.id).hasNights -> {
            val min = ceil(Nights.changesInSec(body, state) / SECONDS_PER_MIN).toInt()
            stringResource(if (Nights.isDark(body, state)) R.string.sunrise_in else R.string.sunset_in, min)
        }
        Weather.isStorm(body, state) -> {
            val min = ceil(Weather.changesInSec(body, state) / SECONDS_PER_MIN).toInt()
            stringResource(R.string.storm_ends_in, min)
        }
        Catalog.bodyDef(body.id).hasStorms && Weather.hasForecast(state) -> {
            val min = ceil(Weather.changesInSec(body, state) / SECONDS_PER_MIN).toInt()
            stringResource(R.string.storm_in, min)
        }
        else -> null
    }
