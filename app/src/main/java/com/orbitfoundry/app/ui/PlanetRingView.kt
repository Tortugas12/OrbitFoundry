package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.FtueStep
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.canvas.PlanetRingGeometry
import com.orbitfoundry.ui.canvas.PlanetRingLayout
import com.orbitfoundry.ui.canvas.drawStarfield
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.canvas.drawStylizedBody
import com.orbitfoundry.ui.components.HoverTooltipCard
import com.orbitfoundry.ui.components.colorForStatus
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens

@Composable
fun PlanetRingView(
    body: BodyState,
    gameState: GameState,
    selectedSlotIndex: Int?,
    onSelectSlot: (Int) -> Unit,
    onQuickUpgradeSlot: (Int) -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val budget = ThrottleCalculator.computeBodyBudget(body, gameState)
    var hoveredSlot by remember { mutableStateOf<Int?>(null) }
    var hoverPos by remember { mutableStateOf(Offset.Zero) }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(OrbitTestTags.PLANET_RING_VIEW)
                .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (gameState.ftueStep != FtueStep.COMPLETE) {
            DiegeticFtueBanner(step = gameState.ftueStep, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
        ) {
            PlanetRingCanvas(
                body = body,
                selectedSlotIndex = selectedSlotIndex,
                status = budget.statusHealth,
                holdingCargo = gameState.routes.any { it.sourceBody == body.id && it.holding },
                tokens = tokens,
                onPointerHover = { slot, pos ->
                    hoveredSlot = slot
                    hoverPos = pos
                },
                onTapSlot = onSelectSlot,
                onSecondarySlot = { idx ->
                    // Quick upgrade for a module; an empty slot has nothing to upgrade, so inspect it instead.
                    val occupied = body.slots.getOrNull(idx)?.moduleType != null
                    if (occupied) onQuickUpgradeSlot(idx) else onSelectSlot(idx)
                },
                onZoomOutGesture = onZoomOut
            )
            RingBudgetCornerBadge(
                powerRatio = budget.powerRatio,
                thermalRatio = budget.thermalRatio,
                throttle = budget.throttleFactor,
                slotCount = body.slotCount,
                maxSlots = Catalog.bodyDef(body.id).maxSlots,
                modifier = Modifier.align(Alignment.TopStart)
            )
            val hoverIdx = hoveredSlot
            if (hoverIdx != null) {
                SlotHoverOverlay(body = body, slotIndex = hoverIdx, hoverPos = hoverPos)
            }
        }
        KeyboardSlotStrip(body = body, selectedSlotIndex = selectedSlotIndex, onSelectSlot = onSelectSlot)
    }
}

@Composable
private fun PlanetRingCanvas(
    body: BodyState,
    selectedSlotIndex: Int?,
    status: StatusHealth,
    holdingCargo: Boolean,
    tokens: OrbitColorTokens,
    onPointerHover: (Int?, Offset) -> Unit,
    onTapSlot: (Int) -> Unit,
    onSecondarySlot: (Int) -> Unit,
    onZoomOutGesture: () -> Unit
) {
    val latestTap by rememberUpdatedState(onTapSlot)
    val latestSecondary by rememberUpdatedState(onSecondarySlot)
    val latestHover by rememberUpdatedState(onPointerHover)
    val latestZoomOut by rememberUpdatedState(onZoomOutGesture)
    val latestCount by rememberUpdatedState(body.slotCount)
    var pan by remember { mutableStateOf(Offset.Zero) }

    Canvas(
        modifier =
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .testTag(OrbitTestTags.PLANET_RING_CANVAS)
                .pointerInput(Unit) {
                    fun slotAt(position: Offset): Int? =
                        PlanetRingGeometry.hitTestSlot(
                            PlanetRingGeometry.computeLayout(size.toSize(), latestCount),
                            position - pan
                        )
                    detectCanvasGestures(
                        CanvasGestureHandlers(
                            onTap = { slotAt(it)?.let(latestTap) },
                            onSecondaryTap = { slotAt(it)?.let(latestSecondary) },
                            onHover = { pos -> latestHover(pos?.let(::slotAt), pos ?: Offset.Zero) },
                            onPan = { pan = clampPan(pan + it, size) },
                            onZoomIn = {},
                            onZoomOut = { latestZoomOut() }
                        )
                    )
                }
    ) {
        drawStarfield(tokens)
        val layout = PlanetRingGeometry.computeLayout(size, body.slotCount)
        translate(pan.x, pan.y) {
            drawRingScene(layout, body, selectedSlotIndex, status, holdingCargo, tokens)
        }
    }
}

private fun DrawScope.drawRingScene(
    layout: PlanetRingLayout,
    body: BodyState,
    selectedSlotIndex: Int?,
    status: StatusHealth,
    holdingCargo: Boolean,
    tokens: OrbitColorTokens
) {
    val throttled = status != StatusHealth.BALANCED && status != StatusHealth.HOLDING_CARGO
    val ringColor = if (throttled) tokens.warningAmber.copy(alpha = 0.72f) else tokens.ringLine
    drawCircle(
        color = ringColor,
        radius = layout.ringRadius,
        center = layout.center,
        style = Stroke(width = if (throttled) 5f else 3f)
    )
    drawStylizedBody(body.id, layout.center, layout.planetRadius, body.unlocked, tokens)
    for (idx in layout.slotCenters.indices) {
        val moduleType = body.slots.getOrNull(idx)?.moduleType
        val badgeStatus =
            when {
                holdingCargo && moduleType == ModuleType.LAUNCH_PAD -> StatusHealth.HOLDING_CARGO
                throttled -> status
                else -> StatusHealth.BALANCED
            }
        drawSlotNode(
            center = layout.slotCenters[idx],
            radius = layout.slotRadius,
            isSelected = selectedSlotIndex == idx,
            occupied = moduleType != null,
            badgeStatus = badgeStatus,
            throttled = throttled,
            tokens = tokens
        )
    }
}

private fun DrawScope.drawSlotNode(
    center: Offset,
    radius: Float,
    isSelected: Boolean,
    occupied: Boolean,
    badgeStatus: StatusHealth,
    throttled: Boolean,
    tokens: OrbitColorTokens
) {
    val fill = if (occupied) tokens.surfaceElevated else tokens.surface.copy(alpha = 0.85f)
    val stroke =
        when {
            isSelected -> tokens.primaryAccent
            occupied && throttled -> tokens.warningAmber
            occupied -> tokens.balanced
            else -> tokens.border
        }
    drawCircle(color = fill, radius = radius, center = center)
    drawCircle(color = stroke, radius = radius, center = center, style = Stroke(width = if (isSelected) 4f else 2f))
    if (occupied) {
        drawStatusShapeOnCanvas(
            status = badgeStatus,
            center = center,
            radius = radius * 0.36f,
            color = colorForStatus(badgeStatus, tokens)
        )
    }
}

@Composable
private fun SlotHoverOverlay(
    body: BodyState,
    slotIndex: Int,
    hoverPos: Offset
) {
    val slot = body.slots.getOrNull(slotIndex) ?: return
    val title =
        slot.moduleType?.let { stringResource(moduleNameRes(it)) }
            ?: stringResource(R.string.inspector_empty)
    val subtitle =
        if (slot.moduleType != null) {
            stringResource(R.string.inspector_level, slot.level)
        } else {
            stringResource(R.string.inspector_title, slotIndex + 1)
        }
    val detail =
        if (slot.moduleType != null) {
            stringResource(R.string.tooltip_occupied_slot)
        } else {
            stringResource(R.string.tooltip_empty_slot)
        }
    HoverTooltipCard(
        title = title,
        subtitle = subtitle,
        detailLine = detail,
        modifier = Modifier.tooltipNear(hoverPos)
    )
}

@Composable
private fun RingBudgetCornerBadge(
    powerRatio: Double,
    thermalRatio: Double,
    throttle: Double,
    slotCount: Int,
    maxSlots: Int,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .background(tokens.surface.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.hud_throttle_label, NumberFormatter.formatPercent(throttle)),
            style = MaterialTheme.typography.labelMedium,
            color = if (throttle < 1.0) tokens.warningAmber else tokens.balanced
        )
        Text(
            text = stringResource(R.string.hud_power_value, NumberFormatter.formatPercent(powerRatio)),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        Text(
            text = stringResource(R.string.hud_heat_value, NumberFormatter.formatPercent(thermalRatio)),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        Text(
            text = stringResource(R.string.hud_slot_count, slotCount, maxSlots),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    }
}

@Composable
private fun KeyboardSlotStrip(
    body: BodyState,
    selectedSlotIndex: Int?,
    onSelectSlot: (Int) -> Unit
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (slot in body.slots) {
            val isSelected = selectedSlotIndex == slot.index
            val chipLabel =
                if (slot.moduleType != null) {
                    stringResource(R.string.hud_slot_short_level, slot.index + 1, slot.level)
                } else {
                    stringResource(R.string.hud_slot_short, slot.index + 1)
                }
            Text(
                text = chipLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) tokens.background else tokens.onSurface,
                modifier =
                    Modifier
                        .testTag(OrbitTestTags.slotChip(slot.index))
                        .background(
                            color = if (isSelected) tokens.primaryAccent else tokens.surfaceElevated,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isSelected) tokens.primaryAccent else tokens.border,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectSlot(slot.index) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}
