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
import com.orbitfoundry.sim.Change
import com.orbitfoundry.sim.DistrictBudget
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.Temperature
import com.orbitfoundry.sim.TemperatureUnit
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.components.Thermometer
import com.orbitfoundry.ui.components.ThermometerReading
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
internal fun temperatureText(
    fahrenheit: Double,
    unit: TemperatureUnit
): String {
    val degrees = Temperature.degrees(fahrenheit, unit)
    return when (unit) {
        TemperatureUnit.FAHRENHEIT -> stringResource(R.string.temperature_fahrenheit, degrees)
        TemperatureUnit.CELSIUS -> stringResource(R.string.temperature_celsius, degrees)
    }
}

/** By how many degrees the shown number will change. */
internal fun shownDegrees(
    change: Change,
    unit: TemperatureUnit
): Long = Temperature.degrees(change.after, unit) - Temperature.degrees(change.before, unit)

@Composable
internal fun temperatureChangeText(
    degrees: Long,
    unit: TemperatureUnit
): String =
    when (unit) {
        TemperatureUnit.FAHRENHEIT -> stringResource(R.string.temperature_change_fahrenheit, degrees)
        TemperatureUnit.CELSIUS -> stringResource(R.string.temperature_change_celsius, degrees)
    }

/** The large thermometer of a district. [next] is where the action on offer would take it, [coldest] where drills freeze. */
@Composable
internal fun DistrictThermometer(
    budget: DistrictBudget,
    unit: TemperatureUnit,
    modifier: Modifier = Modifier,
    next: Double? = null,
    coldest: Double? = null
) {
    val tokens = LocalOrbitColors.current
    val bodyId = budget.id.bodyId
    val now = temperatureText(budget.temperature, unit)
    val hottest = temperatureText(Temperature.zoneTop(bodyId), unit)
    val target =
        if (coldest == null) {
            stringResource(R.string.temperature_target, hottest)
        } else {
            stringResource(R.string.temperature_target_range, temperatureText(coldest, unit), hottest)
        }
    val isFrozen = coldest != null && budget.isCold
    val name = stringResource(districtNameRes(budget.id))
    val description = stringResource(R.string.temperature_description, name, now, target)
    val nextText = next?.let { temperatureText(it, unit) }?.takeIf { it != now }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.THERMOMETER)
                .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (budget.isHot) StatusBadgeDot(StatusHealth.HEAT_SOFT_THROTTLED, name)
            if (isFrozen) StatusBadgeDot(StatusHealth.FROZEN, name)
            Text(
                text = now,
                style = MaterialTheme.typography.titleMedium,
                color =
                    when {
                        budget.isHot -> tokens.heatAlert
                        isFrozen -> tokens.primaryAccent
                        else -> tokens.onSurface
                    }
            )
            if (nextText != null) {
                Text(
                    text = stringResource(R.string.temperature_next, nextText),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.onSurfaceMuted
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(text = target, style = MaterialTheme.typography.labelMedium, color = tokens.onSurfaceMuted)
        }
        Thermometer(ThermometerReading.of(bodyId, budget.temperature, next.takeIf { nextText != null }, coldest))
    }
}
