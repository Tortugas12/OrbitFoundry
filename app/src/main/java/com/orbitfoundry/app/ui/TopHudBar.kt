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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
                dysonProgress = state.dyson.progressFraction,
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
            shuttlesCount = state.shuttles.size,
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
    dysonProgress: Double,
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
                modifier = Modifier.align(Alignment.CenterVertically).testTag(OrbitTestTags.BOOST_BTN),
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
        val dysonPercent = NumberFormatter.formatPercent(dysonProgress)
        val dysonDescription =
            stringResource(R.string.hud_chip_description, stringResource(R.string.hud_dyson_label), dysonPercent)
        Row(
            modifier =
                Modifier
                    .align(Alignment.CenterVertically)
                    .testTag(OrbitTestTags.NAV_DYSON_BTN)
                    .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, tokens.warningAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onOpenDyson)
                    .semantics { contentDescription = dysonDescription }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceMetricIcon(kind = MetricIconKind.DYSON, tint = tokens.warningAmber)
            Text(
                text = dysonPercent,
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
    ORE,
    ALLOYS,
    COMPONENTS,
    HULLS,
    FUEL,
    SPECIALTY,
    ROCKET,
    DYSON
}

/** Stocks every body can hold. The later ones appear once the player has some, which keeps the early strip short. */
private val alwaysShown = listOf(ResourceType.ORE, ResourceType.ALLOYS, ResourceType.COMPONENTS)
private val shownWhenOwned = listOf(ResourceType.HULLS, ResourceType.FUEL)

private fun iconFor(resource: ResourceType): MetricIconKind =
    when (resource) {
        ResourceType.ORE -> MetricIconKind.ORE
        ResourceType.ALLOYS -> MetricIconKind.ALLOYS
        ResourceType.COMPONENTS -> MetricIconKind.COMPONENTS
        ResourceType.HULLS -> MetricIconKind.HULLS
        ResourceType.FUEL -> MetricIconKind.FUEL
        else -> MetricIconKind.SPECIALTY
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
    val owned = shownWhenOwned.filter { (stockpiles[it] ?: 0.0) >= 1.0 }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconValueChip(
            kind = MetricIconKind.POWER,
            name = stringResource(R.string.hud_power_label),
            value = NumberFormatter.format(powerProduced, mode),
            tint = tokens.warningAmber
        )
        for (resource in listOfNotNull(specialty) + alwaysShown + owned) {
            IconValueChip(
                kind = iconFor(resource),
                name = stringResource(resourceNameRes(resource)),
                value = NumberFormatter.format(stockpiles[resource] ?: 0.0, mode),
                tint = if (resource == specialty) tokens.balanced else tokens.primaryAccent
            )
        }
        IconValueChip(
            kind = MetricIconKind.ROCKET,
            name = stringResource(R.string.hud_shuttles_label),
            value = shuttlesCount.toString(),
            tint = tokens.holdingCargo
        )
    }
}

/** An icon and a number. Screen readers hear the name that sighted players get from the icon's shape. */
@Composable
private fun IconValueChip(
    kind: MetricIconKind,
    name: String,
    value: String,
    tint: Color
) {
    val tokens = LocalOrbitColors.current
    val description = stringResource(R.string.hud_chip_description, name, value)
    Row(
        modifier =
            Modifier
                .clearAndSetSemantics { contentDescription = description }
                .background(tokens.surfaceElevated.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp),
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
        when (kind) {
            MetricIconKind.COMPONENTS -> drawGearGlyph(tint)
            MetricIconKind.DYSON -> drawDysonGlyph(tint)
            MetricIconKind.FUEL -> drawFuelGlyph(tint)
            else -> drawPath(outlineGlyph(kind), tint)
        }
    }
}

private val glyphOutlines: Map<MetricIconKind, List<Offset>> =
    mapOf(
        // Lightning bolt
        MetricIconKind.POWER to
            listOf(
                Offset(0.58f, 0f),
                Offset(0.20f, 0.56f),
                Offset(0.48f, 0.56f),
                Offset(0.42f, 1f),
                Offset(0.82f, 0.42f),
                Offset(0.52f, 0.42f)
            ),
        // Lump of rock
        MetricIconKind.ORE to
            listOf(
                Offset(0.30f, 0.12f),
                Offset(0.72f, 0.18f),
                Offset(0.96f, 0.58f),
                Offset(0.76f, 0.92f),
                Offset(0.20f, 0.88f),
                Offset(0.04f, 0.48f)
            ),
        // Metal bar
        MetricIconKind.ALLOYS to
            listOf(Offset(0.24f, 0.26f), Offset(0.76f, 0.26f), Offset(1f, 0.78f), Offset(0f, 0.78f)),
        // Ship hull seen from the side
        MetricIconKind.HULLS to
            listOf(
                Offset(0f, 0.36f),
                Offset(0.62f, 0.36f),
                Offset(1f, 0.56f),
                Offset(0.80f, 0.80f),
                Offset(0.16f, 0.80f)
            ),
        // Cut gem
        MetricIconKind.SPECIALTY to
            listOf(Offset(0.5f, 0.04f), Offset(0.92f, 0.42f), Offset(0.5f, 0.96f), Offset(0.08f, 0.42f)),
        // Rocket with fins
        MetricIconKind.ROCKET to
            listOf(
                Offset(0.5f, 0f),
                Offset(0.68f, 0.30f),
                Offset(0.68f, 0.62f),
                Offset(0.92f, 0.94f),
                Offset(0.5f, 0.78f),
                Offset(0.08f, 0.94f),
                Offset(0.32f, 0.62f),
                Offset(0.32f, 0.30f)
            )
    )

private fun DrawScope.outlineGlyph(kind: MetricIconKind): Path =
    Path().apply {
        glyphOutlines.getValue(kind).forEachIndexed { index, point ->
            val x = point.x * size.width
            val y = point.y * size.height
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

private fun DrawScope.drawGearGlyph(tint: Color) {
    val teeth = 8
    val fullTurnDeg = 360f
    val toothWidth = size.width * 0.18f
    val toothTip = Offset(center.x, size.height * 0.02f)
    val toothBase = Offset(center.x, size.height * 0.24f)
    for (tooth in 0 until teeth) {
        rotate(degrees = tooth * fullTurnDeg / teeth) {
            drawLine(tint, toothTip, toothBase, toothWidth)
        }
    }
    val wheelRadius = size.width * 0.26f
    drawCircle(tint, wheelRadius, style = Stroke(width = toothWidth))
}

/** A star inside its shell. */
private fun DrawScope.drawDysonGlyph(tint: Color) {
    val dash = size.width * 0.24f
    val gap = size.width * 0.12f
    val shell =
        Stroke(width = size.width * 0.12f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap)))
    val starRadius = size.width * 0.20f
    val shellRadius = size.width * 0.43f
    drawCircle(tint, starRadius)
    drawCircle(tint, shellRadius, style = shell)
}

private fun DrawScope.drawFuelGlyph(tint: Color) {
    val bulbRadius = size.width * 0.32f
    val bulb = Offset(center.x, size.height * 0.66f)
    val shoulderY = size.height * 0.52f
    val tip =
        Path().apply {
            moveTo(center.x, 0f)
            lineTo(center.x + bulbRadius * 0.92f, shoulderY)
            lineTo(center.x - bulbRadius * 0.92f, shoulderY)
            close()
        }
    drawPath(tip, tint)
    drawCircle(tint, bulbRadius, bulb)
}
