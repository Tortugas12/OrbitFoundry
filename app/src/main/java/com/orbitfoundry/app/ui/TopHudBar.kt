package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.app.viewmodel.ZoomLevel
import com.orbitfoundry.sim.BodyProductionStep
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.StatusBadgePill
import com.orbitfoundry.ui.theme.LocalOrbitColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopHudBar(
    uiState: OrbitUiState,
    onToggleZoom: () -> Unit,
    onTriggerOverdrive: () -> Unit,
    onClaimBoost: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val state = uiState.gameState
    val body = state.bodies.getValue(uiState.selectedBody)
    val budget = ThrottleCalculator.computeBodyBudget(body, state)
    val rates = BodyProductionStep.computeNetRatesPerSec(body, state)
    val mode = state.settings.numberFormatMode
    val headerTitle =
        if (uiState.zoomLevel == ZoomLevel.SOLAR_SYSTEM) {
            stringResource(R.string.hud_system_label, state.currentSystem.name, state.currentSystem.spectralClass)
        } else {
            stringResource(bodyNameRes(body.id))
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.TOP_HUD)
                .background(tokens.surface.copy(alpha = 0.94f))
                .border(width = 1.dp, color = tokens.border)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.heightIn(min = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = headerTitle, style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
                if (body.unlocked) {
                    StatusBadgePill(
                        status = budget.statusHealth,
                        label = stringResource(statusNameRes(budget.statusHealth))
                    )
                } else {
                    Text(
                        text = stringResource(R.string.hud_locked),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.onSurfaceMuted
                    )
                }
            }
            TopHudActions(
                zoomLevel = uiState.zoomLevel,
                overdriveActiveSec = state.overdrive.activeRemainingSec,
                overdriveCooldownSec = state.overdrive.cooldownRemainingSec,
                boostReady = state.overdrive.boostShuttleReady,
                onToggleZoom = onToggleZoom,
                onTriggerOverdrive = onTriggerOverdrive,
                onClaimBoost = onClaimBoost
            )
        }
        ResourceStripRow(
            stockpiles = body.stockpiles,
            rates = rates,
            specialty = Catalog.bodyDef(body.id).specialtyResource,
            mode = mode
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopHudActions(
    zoomLevel: ZoomLevel,
    overdriveActiveSec: Double,
    overdriveCooldownSec: Double,
    boostReady: Boolean,
    onToggleZoom: () -> Unit,
    onTriggerOverdrive: () -> Unit,
    onClaimBoost: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val zoomLabel =
        if (zoomLevel == ZoomLevel.PLANET_RING) {
            stringResource(R.string.nav_zoom_system)
        } else {
            stringResource(R.string.nav_zoom_planet)
        }
    val overdriveLabel =
        when {
            overdriveActiveSec > 0.0 ->
                stringResource(
                    R.string.action_overdrive_active,
                    NumberFormatter.formatDuration(overdriveActiveSec.toLong())
                )
            overdriveCooldownSec > 0.0 ->
                stringResource(
                    R.string.action_overdrive_cd,
                    NumberFormatter.formatDuration(overdriveCooldownSec.toLong())
                )
            else -> stringResource(R.string.action_overdrive)
        }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (boostReady) {
            Button(
                onClick = onClaimBoost,
                modifier = Modifier.testTag(OrbitTestTags.BOOST_BTN),
                colors = warmButtonColors()
            ) {
                Text(text = stringResource(R.string.action_claim_boost), style = MaterialTheme.typography.labelSmall)
            }
        }
        Button(
            onClick = onTriggerOverdrive,
            enabled = overdriveCooldownSec <= 0.0,
            modifier = Modifier.testTag(OrbitTestTags.OVERDRIVE_BTN),
            colors = warmButtonColors(tokens.warningAmber)
        ) {
            Text(text = overdriveLabel, style = MaterialTheme.typography.labelSmall)
        }
        Button(
            onClick = onToggleZoom,
            modifier = Modifier.testTag(OrbitTestTags.ZOOM_TOGGLE_BTN),
            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent)
        ) {
            Text(text = zoomLabel, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Amber call-to-action button whose label stays readable in all three themes. */
@Composable
internal fun warmButtonColors(container: Color = LocalOrbitColors.current.secondaryAccent): ButtonColors =
    ButtonDefaults.buttonColors(containerColor = container, contentColor = LocalOrbitColors.current.onWarm)

@Composable
private fun ResourceStripRow(
    stockpiles: Map<ResourceType, Double>,
    rates: Map<ResourceType, Double>,
    specialty: ResourceType?,
    mode: NumberFormatMode
) {
    val tokens = LocalOrbitColors.current
    val displayed =
        buildList {
            add(ResourceType.ORE)
            add(ResourceType.ALLOYS)
            add(ResourceType.COMPONENTS)
            add(ResourceType.HULLS)
            add(ResourceType.FUEL)
            if (specialty != null) add(specialty)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for (res in displayed) {
            val amount = NumberFormatter.format(stockpiles[res] ?: 0.0, mode)
            val rate = NumberFormatter.formatRate(rates[res] ?: 0.0, mode)
            Row(
                modifier =
                    Modifier
                        .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(resourceNameRes(res)),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurfaceMuted
                )
                Text(text = amount, style = MaterialTheme.typography.labelMedium, color = tokens.onSurface)
                Text(text = rate, style = MaterialTheme.typography.labelSmall, color = tokens.primaryAccent)
            }
        }
    }
}
