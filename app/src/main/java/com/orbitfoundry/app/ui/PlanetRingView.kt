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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyRules
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.RingAdjacency
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.canvas.PlanetRingGeometry
import com.orbitfoundry.ui.canvas.PlanetRingLayout
import com.orbitfoundry.ui.canvas.drawDustStorm
import com.orbitfoundry.ui.canvas.drawGlowingRingArcs
import com.orbitfoundry.ui.canvas.drawModuleSilhouette
import com.orbitfoundry.ui.canvas.drawSlotLink
import com.orbitfoundry.ui.canvas.drawStarfield
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.canvas.drawStylizedBody
import com.orbitfoundry.ui.canvas.drawVeinGauge
import com.orbitfoundry.ui.canvas.rememberAmbientPhase
import com.orbitfoundry.ui.components.HoverTooltipCard
import com.orbitfoundry.ui.components.colorForStatus
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens

private const val SLOT_LABEL_RATIO = 0.42f
private const val SLOT_LABEL_DROP = 0.32f
private const val BADGE_LIFT = 0.34f
private const val BADGE_RATIO = 0.28f

@Composable
fun PlanetRingView(
    body: BodyState,
    gameState: GameState,
    selectedSlotIndex: Int?,
    movingFromSlot: Int?,
    onSelectSlot: (Int) -> Unit,
    onCancelMove: () -> Unit,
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
        RingAdvisory(
            body = body,
            gameState = gameState,
            movingType = movingFromSlot?.let { body.slots.getOrNull(it)?.moduleType },
            onCancelMove = onCancelMove,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
        ) {
            PlanetRingCanvas(
                body = body,
                gameState = gameState,
                selectedSlotIndex = movingFromSlot ?: selectedSlotIndex,
                status = budget.statusHealth,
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
                maxSlots = com.orbitfoundry.sim.RetroRingSupport.maxSlotsForBody(body.id, gameState),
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
    gameState: GameState,
    selectedSlotIndex: Int?,
    status: StatusHealth,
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
    val animPhase = rememberAmbientPhase()
    var pan by remember { mutableStateOf(Offset.Zero) }
    val textMeasurer = rememberTextMeasurer()
    val labels = body.slots.map { slot -> slot.moduleType?.let { stringResource(moduleShortNameRes(it)) } }
    val scene =
        RingScene(
            selectedSlotIndex = selectedSlotIndex,
            status = status,
            holdingCargo = gameState.routes.any { it.sourceBody == body.id && it.holding },
            storming = body.id == BodyId.MARS && BodyRules.marsForecast(gameState).active,
            animPhase = animPhase,
            veinFractions =
                if (body.id == BodyId.ASTEROID_BELT) {
                    body.slots.map { BodyRules.veinRemainingFraction(body, gameState, it.index).toFloat() }
                } else {
                    emptyList()
                }
        )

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
            drawRingScene(layout, body, scene, tokens)
            drawSlotLabels(layout, labels, textMeasurer, tokens)
        }
    }
}

private class RingScene(
    val selectedSlotIndex: Int?,
    val status: StatusHealth,
    val holdingCargo: Boolean,
    val storming: Boolean,
    val animPhase: Float,
    val veinFractions: List<Float>
)

private fun DrawScope.drawSlotLabels(
    layout: PlanetRingLayout,
    labels: List<String?>,
    textMeasurer: TextMeasurer,
    tokens: OrbitColorTokens
) {
    val style =
        TextStyle(
            color = tokens.onSurface,
            fontSize = (layout.slotRadius * SLOT_LABEL_RATIO).toSp(),
            fontWeight = FontWeight.SemiBold
        )
    for ((idx, label) in labels.withIndex()) {
        val center = layout.slotCenters.getOrNull(idx)
        if (label != null && center != null) {
            val text = textMeasurer.measure(label, style)
            val top = center.y + layout.slotRadius * SLOT_LABEL_DROP - text.size.height / 2f
            drawText(textLayoutResult = text, topLeft = Offset(center.x - text.size.width / 2f, top))
        }
    }
}

private fun DrawScope.drawRingScene(
    layout: PlanetRingLayout,
    body: BodyState,
    scene: RingScene,
    tokens: OrbitColorTokens
) {
    val status = scene.status
    val throttled = status != StatusHealth.BALANCED && status != StatusHealth.HOLDING_CARGO
    val ringColor = if (throttled) tokens.warningAmber.copy(alpha = 0.72f) else tokens.ringLine
    drawCircle(
        color = ringColor,
        radius = layout.ringRadius,
        center = layout.center,
        style = Stroke(width = if (throttled) 5f else 3f)
    )
    drawGlowingRingArcs(
        center = layout.center,
        ringRadius = layout.ringRadius,
        throttled = throttled,
        tokens = tokens,
        animPhase = scene.animPhase
    )
    drawStylizedBody(
        bodyId = body.id,
        center = layout.center,
        radius = layout.planetRadius,
        unlocked = body.unlocked,
        tokens = tokens,
        animPhase = scene.animPhase
    )
    if (scene.storming) {
        drawDustStorm(layout.center, layout.planetRadius, tokens)
    }
    // Matching neighbours link both ways, but one line between them is enough.
    for (link in RingAdjacency.allLinks(body).distinctBy { setOf(it.slotIndex, it.neighborIndex) }) {
        drawSlotLink(
            kind = link.kind,
            from = layout.slotCenters[link.neighborIndex],
            to = layout.slotCenters[link.slotIndex],
            slotRadius = layout.slotRadius,
            tokens = tokens
        )
    }
    for (idx in layout.slotCenters.indices) {
        val moduleType = body.slots.getOrNull(idx)?.moduleType
        val badgeStatus =
            when {
                scene.holdingCargo && moduleType == ModuleType.LAUNCH_PAD -> StatusHealth.HOLDING_CARGO
                throttled -> status
                else -> StatusHealth.BALANCED
            }
        drawSlotNode(
            center = layout.slotCenters[idx],
            radius = layout.slotRadius,
            isSelected = scene.selectedSlotIndex == idx,
            moduleType = moduleType,
            badgeStatus = badgeStatus,
            throttled = throttled,
            tokens = tokens
        )
        scene.veinFractions.getOrNull(idx)?.let { fraction ->
            drawVeinGauge(layout.slotCenters[idx], layout.slotRadius, fraction, tokens)
        }
    }
}

private fun DrawScope.drawSlotNode(
    center: Offset,
    radius: Float,
    isSelected: Boolean,
    moduleType: ModuleType?,
    badgeStatus: StatusHealth,
    throttled: Boolean,
    tokens: OrbitColorTokens
) {
    val occupied = moduleType != null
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
    if (moduleType != null) {
        val silhouetteLift = radius * BADGE_LIFT * 0.5f
        val silhouetteRadius = radius * BADGE_RATIO * 1.4f
        val silhouetteAlpha = 0.55f
        val badgeOffset = radius * 0.55f
        val badgeRadius = radius * BADGE_RATIO * 0.85f
        drawModuleSilhouette(
            moduleType = moduleType,
            center = Offset(center.x, center.y - silhouetteLift),
            radius = silhouetteRadius,
            color = tokens.primaryAccent.copy(alpha = silhouetteAlpha)
        )
        drawStatusShapeOnCanvas(
            status = badgeStatus,
            center = Offset(center.x + badgeOffset, center.y - badgeOffset),
            radius = badgeRadius,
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
    val links = RingAdjacency.linksFor(body, slotIndex)
    val detail =
        if (links.isNotEmpty()) {
            linkText(links.maxBy { it.bonus })
        } else if (slot.moduleType != null) {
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
                slot.moduleType?.let {
                    stringResource(
                        R.string.hud_slot_short_level,
                        slot.index + 1,
                        stringResource(moduleNameRes(it)),
                        slot.level
                    )
                } ?: stringResource(R.string.hud_slot_short, slot.index + 1)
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
