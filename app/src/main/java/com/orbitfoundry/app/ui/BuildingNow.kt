package com.orbitfoundry.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionEffect
import com.orbitfoundry.sim.BuildingReport
import com.orbitfoundry.sim.Change
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.NightOutlook
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.OverdriveReach
import com.orbitfoundry.sim.PushChange
import com.orbitfoundry.sim.RemovalReport
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.theme.LocalOrbitColors

private const val SECONDS_PER_HOUR = 3_600.0

/**
 * What a building makes, what it uses and what it does to the temperature. With an action on offer also what that would
 * turn each of them into. [onlyChanges] leaves out what stays as it is.
 */
@Composable
internal fun BuildingStats(
    now: BuildingReport,
    next: BuildingReport?,
    settings: SettingsState,
    onlyChanges: Boolean = false
) {
    val mode = settings.numberFormatMode
    val after = next ?: now
    val lines =
        amounts(R.string.now_makes, now.made, after.made, mode, moreIsBetter = true) +
            power(R.string.now_makes, now.powerMade, after.powerMade, mode, moreIsBetter = true) +
            amounts(R.string.now_uses, now.used, after.used, mode, moreIsBetter = false) +
            power(R.string.now_uses, now.powerUsed, after.powerUsed, mode, moreIsBetter = false) +
            energy(now.storage, after.storage, mode) +
            amount(R.string.now_carries, now.cargo, after.cargo, mode) +
            help(R.string.now_helps, now.help, after.help, sign = "+") +
            help(R.string.now_saves, now.saves, after.saves, sign = "") +
            help(R.string.now_saves_power, now.savesPower, after.savesPower, sign = "") +
            amount(R.string.now_cools, now.cooling, after.cooling, mode) +
            heat(now.temperature, after.temperature, settings)
    val shown = if (onlyChanges) lines.filter { it.isChange } else lines
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.forEachIndexed { nth, line -> StatRow(line, isFirst = shown.getOrNull(nth - 1)?.label != line.label) }
    }
}

/** What the whole planet does with a building and without it. Leaves out what stays as it is. */
@Composable
internal fun RemovalStats(
    report: RemovalReport,
    settings: SettingsState
) {
    val mode = settings.numberFormatMode
    val goods = stringResource(R.string.planet_goods)
    val rates =
        report.rates.map { (resource, change) ->
            val before = NumberFormatter.formatRate(change.before, mode)
            val after = NumberFormatter.formatRate(change.after, mode)
            StatLine(goods, before, after, change.after > change.before, resource)
        }
    val made = report.powerMade
    val needed = report.powerNeeded
    val power =
        power(R.string.planet_power_made, made.before, made.after, mode, moreIsBetter = true) +
            power(R.string.planet_power_needed, needed.before, needed.after, mode, moreIsBetter = false)
    val heat =
        report.effect.temperature.map { (district, change) ->
            StatLine(
                label = stringResource(districtNameRes(district)),
                before = temperatureText(change.before, settings.temperatureUnit),
                after = temperatureText(change.after, settings.temperatureUnit),
                isBetter = report.effect.likes(district, change),
                symbol = Symbol.HEAT
            )
        }
    val lines = (rates + power + heat).filter { it.isChange }
    if (lines.isEmpty()) {
        Text(
            text = stringResource(R.string.dismantle_no_change),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalOrbitColors.current.onSurface
        )
    }
    lines.forEachIndexed { nth, line -> StatRow(line, isFirst = lines.getOrNull(nth - 1)?.label != line.label) }
    SpeedChanges(report.effect)
}

/** Cooler is better, except for drills in the cold. */
internal fun ActionEffect.likes(
    district: DistrictId,
    change: Change
): Boolean = drills[district]?.let { it.after > it.before } ?: (change.after < change.before)

/** Only worth a line when buildings would really run faster or slower. */
@Composable
internal fun SpeedChanges(effect: ActionEffect) {
    val planet = stringResource(R.string.now_planet_speed)
    val night =
        effect.night?.let {
            speed(hardTimesLabel(it.after), Change(it.before.speed, it.after.speed))
        }
    val lines =
        listOfNotNull(speed(planet, effect.power), night) +
            effect.heat.map { (district, change) ->
                speed(stringResource(R.string.now_district_speed, stringResource(districtNameRes(district))), change)
            } +
            effect.drills.map { (district, change) ->
                speed(stringResource(R.string.now_drill_speed, stringResource(districtNameRes(district))), change)
            }
    for (line in lines) if (line.isChange) StatRow(line)
}

/** What a push reaches and how long it lasts, for a choice that changes it. */
@Composable
internal fun PushStats(change: PushChange) {
    val (before, after) = change
    StatRow(
        StatLine(
            label = stringResource(R.string.action_overdrive),
            before = reachText(before),
            after = reachText(after),
            isBetter = after.districts >= before.districts && after.seconds >= before.seconds
        )
    )
}

@Composable
private fun reachText(reach: OverdriveReach): String {
    val districts = pluralStringResource(R.plurals.push_districts, reach.districts, reach.districts)
    return stringResource(R.string.push_reach, districts, NumberFormatter.formatDuration(reach.seconds.toLong()))
}

@Composable
internal fun hardTimesLabel(outlook: NightOutlook): String =
    stringResource(if (outlook.isStorm) R.string.storm_speed else R.string.night_speed)

/** What a Robot Hub adds to the factories in its reach, or what a Reclaimer saves them. */
@Composable
private fun help(
    label: Int,
    before: Double,
    after: Double,
    sign: String
): List<StatLine> {
    if (before <= 0.0 && after <= 0.0) return emptyList()
    val old = sign + NumberFormatter.formatPercent(before)
    return listOf(StatLine(stringResource(label), old, sign + NumberFormatter.formatPercent(after), after > before))
}

/** What a battery holds. */
@Composable
private fun energy(
    before: Double,
    after: Double,
    mode: NumberFormatMode
): List<StatLine> {
    if (before <= 0.0 && after <= 0.0) return emptyList()
    val label = stringResource(R.string.now_stores)
    return listOf(
        StatLine(label, energyText(before, mode), energyText(after, mode), after > before, symbol = Symbol.POWER)
    )
}

/** Power that lasts for an hour. */
@Composable
internal fun energyText(
    stored: Double,
    mode: NumberFormatMode
): String = stringResource(R.string.energy, NumberFormatter.formatPowerTotal(stored / SECONDS_PER_HOUR, mode))

/** A plain number, such as what a ship carries. Not worth a line for a building that has none. */
@Composable
private fun amount(
    label: Int,
    before: Double,
    after: Double,
    mode: NumberFormatMode
): List<StatLine> {
    if (before <= 0.0 && after <= 0.0) return emptyList()
    return listOf(
        StatLine(
            stringResource(label),
            NumberFormatter.format(before, mode),
            NumberFormatter.format(after, mode),
            after > before
        )
    )
}

private enum class Symbol {
    POWER,
    HEAT
}

private data class StatLine(
    val label: String,
    val before: String,
    val after: String,
    val isBetter: Boolean,
    val resource: ResourceType? = null,
    val symbol: Symbol? = null
) {
    val isChange: Boolean
        get() = before != after
}

@Composable
private fun amounts(
    label: Int,
    before: Map<ResourceType, Double>,
    after: Map<ResourceType, Double>,
    mode: NumberFormatMode,
    moreIsBetter: Boolean
): List<StatLine> =
    (before.keys + after.keys).map { resource ->
        val old = before[resource] ?: 0.0
        val new = after[resource] ?: 0.0
        StatLine(
            label = stringResource(label),
            before = stringResource(R.string.now_rate, NumberFormatter.format(old, mode)),
            after = stringResource(R.string.now_rate, NumberFormatter.format(new, mode)),
            isBetter = new > old == moreIsBetter,
            resource = resource
        )
    }

@Composable
private fun power(
    label: Int,
    before: Double,
    after: Double,
    mode: NumberFormatMode,
    moreIsBetter: Boolean
): List<StatLine> {
    if (before <= 0.0 && after <= 0.0) return emptyList()
    val line =
        StatLine(
            label = stringResource(label),
            before = NumberFormatter.formatPowerTotal(before, mode),
            after = NumberFormatter.formatPowerTotal(after, mode),
            isBetter = after > before == moreIsBetter,
            symbol = Symbol.POWER
        )
    return listOf(line)
}

@Composable
private fun heat(
    before: Change,
    after: Change,
    settings: SettingsState
): List<StatLine> {
    val old = shownDegrees(before, settings.temperatureUnit)
    val new = shownDegrees(after, settings.temperatureUnit)
    val line =
        StatLine(
            label = stringResource(R.string.now_heat),
            before = temperatureChangeText(old, settings.temperatureUnit),
            after = temperatureChangeText(new, settings.temperatureUnit),
            isBetter = new < old,
            symbol = Symbol.HEAT
        )
    return listOf(line)
}

private fun speed(
    label: String,
    change: Change
): StatLine {
    val before = ThrottleCalculator.computeSoftThrottleFromRatio(change.before)
    val after = ThrottleCalculator.computeSoftThrottleFromRatio(change.after)
    return StatLine(label, NumberFormatter.formatPercent(before), NumberFormatter.formatPercent(after), after > before)
}

@Composable
private fun StatRow(
    line: StatLine,
    isFirst: Boolean = true
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (isFirst) line.label else "",
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurfaceMuted,
            // Read out on every line, but shown only once.
            modifier = Modifier.weight(1f).semantics { contentDescription = line.label }
        )
        line.resource?.let { ResourceIcon(it) }
        when (line.symbol) {
            Symbol.POWER -> PowerIcon()
            Symbol.HEAT -> HeatIcon()
            null -> Unit
        }
        val arrow = stringResource(R.string.now_arrow)
        val name = line.resource?.let { " " + stringResource(resourceNameRes(it)) }.orEmpty()
        val text =
            buildAnnotatedString {
                if (line.isChange) {
                    append(line.before + arrow)
                    val color = if (line.isBetter) tokens.balanced else tokens.heatAlert
                    withStyle(SpanStyle(color)) { append(line.after) }
                } else {
                    append(line.after)
                }
                append(name)
            }
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = tokens.onSurfaceMuted)
    }
}
