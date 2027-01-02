package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyBudget
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyProductionStep
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Ice
import com.orbitfoundry.sim.Nights
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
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

/** The landing project for any world beyond Earth. */
internal val landingProjects: Map<BodyId, ProjectId> =
    mapOf(
        BodyId.MOON to ProjectId.MOON_LANDING,
        BodyId.MARS to ProjectId.MARS_LANDING,
        BodyId.BELT to ProjectId.BELT_LANDING,
        BodyId.EUROPA to ProjectId.EUROPA_LANDING
    )

/** Modal popup showing a planet's full production stats, landing project, View/Travel, and Request resources. */
@Composable
internal fun PlanetPopup(
    world: BodyId?,
    here: BodyId,
    state: GameState,
    onAction: (com.orbitfoundry.sim.SimInputEvent) -> Unit,
    onViewHere: () -> Unit,
    onTravel: (BodyId) -> Unit,
    onRequestResources: (BodyId) -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(tokens.background.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose
                ).padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 520.dp)
                    .heightIn(max = 680.dp)
                    .fillMaxWidth()
                    .background(tokens.surface, shape)
                    .border(1.dp, tokens.ringLine, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ).padding(16.dp)
                    .testTag(OrbitTestTags.PLANET_POPUP),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PopupHeader(world, here, onClose)
            if (world == null) {
                Text(
                    text = stringResource(R.string.sky_unknown_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onSurfaceMuted
                )
            } else {
                val body = state.body(world)
                if (body.unlocked) {
                    UnlockedPlanetContent(
                        body,
                        here,
                        state,
                        onViewHere,
                        onTravel,
                        onRequestResources,
                        Modifier.weight(1f, fill = false)
                    )
                } else {
                    LockedPlanetContent(world, state, onAction, Modifier.weight(1f, fill = false))
                }
            }
        }
    }
}

@Composable
private fun PopupHeader(
    world: BodyId?,
    here: BodyId,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val title =
        if (world == null) stringResource(R.string.world_unknown) else stringResource(worldNameRes(world))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = tokens.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (world == here) {
                Tag(stringResource(R.string.planet_you_are_here), tokens.primaryAccent)
            }
        }
        TextButton(onClick = onClose, modifier = Modifier.testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun LockedPlanetContent(
    world: BodyId,
    state: GameState,
    onAction: (com.orbitfoundry.sim.SimInputEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val project = landingProjects[world]
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (project != null && state.journey.isKnown(project)) {
            ProjectCard(state, project, onAction)
        } else {
            Text(
                text = stringResource(R.string.sky_not_landed, stringResource(worldInTextRes(world))),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
        }
    }
}

@Composable
private fun UnlockedPlanetContent(
    body: BodyState,
    here: BodyId,
    state: GameState,
    onViewHere: () -> Unit,
    onTravel: (BodyId) -> Unit,
    onRequestResources: (BodyId) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val budget = remember(state, body.id) { ThrottleCalculator.computeBodyBudget(body, state) }
    val rates = remember(state, body.id) { BodyProductionStep.observedRatesPerSec(body, state) }
    val activePads = state.shipping.shipments.count { it.bodyId == body.id && !it.isPaused && it.manifest.isNotEmpty() }
    val incoming = state.shuttles.count { !it.isReturning && it.target == body.id }
    val hasOtherWorlds = state.bodies.values.count { it.unlocked } > 1
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PowerOverviewCard(budget, mode)
            EnvironmentAndDistricts(body, budget, state)
            ProductionSection(body, rates, mode)
            Text(
                text = stringResource(R.string.planet_ships_summary, activePads, incoming),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (body.id == here) {
                Button(
                    onClick = onViewHere,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag(OrbitTestTags.PLANET_VIEW_BTN)
                ) {
                    Text(stringResource(R.string.planet_view_here), style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(
                    onClick = { onTravel(body.id) },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag(OrbitTestTags.PLANET_TRAVEL_BTN)
                ) {
                    Text(stringResource(R.string.planet_travel_here), style = MaterialTheme.typography.labelLarge)
                }
            }
            if (hasOtherWorlds) {
                OutlinedButton(
                    onClick = { onRequestResources(body.id) },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag(OrbitTestTags.PLANET_SEND_BTN)
                ) {
                    Text(stringResource(R.string.planet_send_resources), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun PowerOverviewCard(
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
private fun EnvironmentAndDistricts(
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
private fun ProductionSection(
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
