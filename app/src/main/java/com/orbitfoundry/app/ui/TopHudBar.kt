package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.app.viewmodel.ZoomLevel
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopHudBar(
    uiState: OrbitUiState,
    onToggleZoom: () -> Unit,
    onOpenDyson: () -> Unit,
    onTriggerOverdrive: () -> Unit,
    onClaimBoost: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val state = uiState.gameState
    val body = state.bodies.getValue(uiState.selectedBody)
    val budget = ThrottleCalculator.computeBodyBudget(body, state)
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
                .background(tokens.surface.copy(alpha = 0.88f))
                .border(width = 1.dp, color = tokens.border)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.diorama_brand),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurfaceMuted
                )
                Text(text = headerTitle, style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
                if (body.unlocked) {
                    StatusBadgeDot(
                        status = budget.statusHealth,
                        contentDescriptionText = stringResource(statusNameRes(budget.statusHealth)),
                        size = 10.dp
                    )
                }
            }
            TopHudActions(
                zoomLevel = uiState.zoomLevel,
                overdriveActiveSec = state.overdrive.activeRemainingSec,
                overdriveCooldownSec = state.overdrive.cooldownRemainingSec,
                boostReady = state.overdrive.boostShuttleReady,
                dysonSegments = state.dyson.segmentsCompleted,
                onOpenDyson = onOpenDyson,
                onToggleZoom = onToggleZoom,
                onTriggerOverdrive = onTriggerOverdrive,
                onClaimBoost = onClaimBoost
            )
        }
        CompactResourceIconStrip(
            powerProduced = budget.powerProduced,
            stockpiles = body.stockpiles,
            specialty = Catalog.bodyDef(body.id).specialtyResource,
            shuttlesCount = state.shuttles.size + state.prestige.starChartRelics,
            mode = mode,
            tokens = tokens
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
    dysonSegments: Int,
    onOpenDyson: () -> Unit,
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

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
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
        Row(
            modifier =
                Modifier
                    .testTag(OrbitTestTags.NAV_DYSON_BTN)
                    .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, tokens.warningAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenDyson)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceMetricIcon(kind = MetricIconKind.ROCKET, tint = tokens.warningAmber)
            Text(
                text = "$dysonSegments%",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurface
            )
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

private enum class MetricIconKind {
    POWER,
    CARGO,
    GEM,
    GEAR,
    ROCKET
}

@Composable
private fun CompactResourceIconStrip(
    powerProduced: Double,
    stockpiles: Map<ResourceType, Double>,
    specialty: ResourceType?,
    shuttlesCount: Int,
    mode: NumberFormatMode,
    tokens: OrbitColorTokens
) {
    val ore = NumberFormatter.format(stockpiles[ResourceType.ORE] ?: 0.0, mode)
    val alloys = NumberFormatter.format(stockpiles[ResourceType.ALLOYS] ?: 0.0, mode)
    val components = NumberFormatter.format(stockpiles[ResourceType.COMPONENTS] ?: 0.0, mode)
    val specialtyVal = specialty?.let { NumberFormatter.format(stockpiles[it] ?: 0.0, mode) }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconValueChip(MetricIconKind.POWER, NumberFormatter.format(powerProduced, mode), tokens.warningAmber, tokens)
        IconValueChip(MetricIconKind.CARGO, ore, tokens.secondaryAccent, tokens)
        IconValueChip(MetricIconKind.GEAR, alloys, tokens.primaryAccent, tokens)
        IconValueChip(MetricIconKind.GEM, specialtyVal ?: components, tokens.balanced, tokens)
        IconValueChip(MetricIconKind.ROCKET, shuttlesCount.toString(), tokens.holdingCargo, tokens)
    }
}

@Composable
private fun IconValueChip(
    kind: MetricIconKind,
    value: String,
    tint: Color,
    tokens: OrbitColorTokens
) {
    Row(
        modifier =
            Modifier
                .background(tokens.surfaceElevated.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ResourceMetricIcon(kind = kind, tint = tint)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = tokens.onSurface)
    }
}

@Composable
private fun ResourceMetricIcon(
    kind: MetricIconKind,
    tint: Color
) {
    Canvas(modifier = Modifier.size(14.dp)) {
        drawMetricGlyph(kind, tint)
    }
}

private fun DrawScope.drawMetricGlyph(
    kind: MetricIconKind,
    tint: Color
) {
    val w = size.width
    val h = size.height
    when (kind) {
        MetricIconKind.POWER -> {
            val x1 = w * 0.58f
            val x2 = w * 0.20f
            val x3 = w * 0.52f
            val x4 = w * 0.42f
            val x5 = w * 0.82f
            val x6 = w * 0.50f
            val yMidLow = h * 0.56f
            val yMidHigh = h * 0.42f
            val bolt =
                Path().apply {
                    moveTo(x1, 0f)
                    lineTo(x2, yMidLow)
                    lineTo(x3, yMidLow)
                    lineTo(x4, h)
                    lineTo(x5, yMidHigh)
                    lineTo(x6, yMidHigh)
                    close()
                }
            drawPath(bolt, tint)
        }
        MetricIconKind.CARGO -> {
            val topLeft = Offset(w * 0.14f, h * 0.18f)
            val boxSize = Size(w * 0.72f, h * 0.64f)
            drawRect(tint, topLeft, boxSize)
        }
        MetricIconKind.GEM -> {
            val cx = w * 0.5f
            val topY = h * 0.08f
            val midY = h * 0.42f
            val botY = h * 0.92f
            val rightX = w * 0.90f
            val leftX = w * 0.10f
            val gem =
                Path().apply {
                    moveTo(cx, topY)
                    lineTo(rightX, midY)
                    lineTo(cx, botY)
                    lineTo(leftX, midY)
                    close()
                }
            drawPath(gem, tint)
        }
        MetricIconKind.GEAR -> {
            val outerR = w * 0.36f
            val innerR = w * 0.12f
            val ringW = w * 0.18f
            drawCircle(tint, outerR, center, style = Stroke(width = ringW))
            drawCircle(tint, innerR, center)
        }
        MetricIconKind.ROCKET -> {
            val cx = w * 0.5f
            val topY = h * 0.05f
            val finY = h * 0.72f
            val botY = h * 0.92f
            val rightX = w * 0.80f
            val leftX = w * 0.20f
            val ship =
                Path().apply {
                    moveTo(cx, topY)
                    lineTo(rightX, finY)
                    lineTo(cx, botY)
                    lineTo(leftX, finY)
                    close()
                }
            drawPath(ship, tint)
        }
    }
}
