package com.orbitfoundry.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyRules
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.RetroRingSupport
import com.orbitfoundry.sim.RingAdjacency
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.canvas.drawDustStorm
import com.orbitfoundry.ui.canvas.drawVeinGauge
import com.orbitfoundry.ui.canvas.rememberAmbientPhase
import com.orbitfoundry.ui.canvas.rememberMotionEnabled
import com.orbitfoundry.ui.components.HoverTooltipCard
import com.orbitfoundry.ui.diorama.BuildingTier
import com.orbitfoundry.ui.diorama.DioramaGeometry
import com.orbitfoundry.ui.diorama.DioramaLayout
import com.orbitfoundry.ui.diorama.drawAutonomousRovers
import com.orbitfoundry.ui.diorama.drawDioramaStatusBadge
import com.orbitfoundry.ui.diorama.drawEmptyBuildPad
import com.orbitfoundry.ui.diorama.drawHoveringDrones
import com.orbitfoundry.ui.diorama.drawPlanetHorizonBackdrop
import com.orbitfoundry.ui.diorama.drawRocketLaunchChoreography
import com.orbitfoundry.ui.diorama.drawTieredBuilding
import com.orbitfoundry.ui.diorama.drawUpgradeSparkBurst
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens

private const val LAUNCH_ANIM_MS = 2_400
private const val UPGRADE_ANIM_MS = 520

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

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(OrbitTestTags.PLANET_RING_VIEW)
    ) {
        PlanetDioramaCanvas(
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
                val occupied = body.slots.getOrNull(idx)?.moduleType != null
                if (occupied) onQuickUpgradeSlot(idx) else onSelectSlot(idx)
            },
            onZoomOutGesture = onZoomOut
        )
        Column(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RingAdvisory(
                body = body,
                gameState = gameState,
                movingType = movingFromSlot?.let { body.slots.getOrNull(it)?.moduleType },
                onCancelMove = onCancelMove
            )
        }
        RingBudgetCornerBadge(
            powerRatio = budget.powerRatio,
            thermalRatio = budget.thermalRatio,
            throttle = budget.throttleFactor,
            slotCount = body.slotCount,
            maxSlots = RetroRingSupport.maxSlotsForBody(body.id, gameState),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 44.dp)
        )
        val hoverIdx = hoveredSlot
        if (hoverIdx != null) {
            SlotHoverOverlay(body = body, slotIndex = hoverIdx, hoverPos = hoverPos)
        }
        KeyboardSlotStrip(
            body = body,
            selectedSlotIndex = selectedSlotIndex,
            onSelectSlot = onSelectSlot,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PlanetDioramaCanvas(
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
    val anim = rememberDioramaAnimationState(body, gameState, selectedSlotIndex)
    var pan by remember { mutableStateOf(Offset.Zero) }
    val maxLevel = body.slots.maxOfOrNull { it.level } ?: 1
    val scene =
        DioramaSceneState(
            selectedSlotIndex = selectedSlotIndex,
            status = status,
            campusTier = BuildingTier.forLevel(maxLevel),
            dysonProgress = gameState.dyson.progressFraction.toFloat(),
            holdingCargo = gameState.routes.any { it.sourceBody == body.id && it.holding },
            storming = body.id == BodyId.MARS && BodyRules.marsForecast(gameState).active,
            anim = anim,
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
                        DioramaGeometry.hitTestSlot(
                            DioramaGeometry.computeLayout(size.toSize(), latestCount),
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
        val layout = DioramaGeometry.computeLayout(size, body.slotCount)
        translate(pan.x, pan.y) {
            drawDioramaScene(layout, body, scene, tokens)
        }
    }
}

private class DioramaAnimationState(
    val animPhase: Float,
    val launchProgress: Float,
    val upgradedSlotIndex: Int?,
    val upgradeBurstProgress: Float
)

@Composable
private fun rememberDioramaAnimationState(
    body: BodyState,
    gameState: GameState,
    selectedSlotIndex: Int?
): DioramaAnimationState {
    val motionEnabled = rememberMotionEnabled()
    val animPhase = rememberAmbientPhase(motionEnabled)
    val latestMotion by rememberUpdatedState(motionEnabled)

    val launchProgress = remember { Animatable(0f) }
    var lastShuttleSeq by remember { mutableLongStateOf(gameState.nextShuttleSeq) }
    LaunchedEffect(gameState.nextShuttleSeq) {
        if (gameState.nextShuttleSeq > lastShuttleSeq) {
            lastShuttleSeq = gameState.nextShuttleSeq
            if (latestMotion) {
                launchProgress.snapTo(0.01f)
                launchProgress.animateTo(1f, animationSpec = tween(durationMillis = LAUNCH_ANIM_MS))
                launchProgress.snapTo(0f)
            }
        }
    }

    val upgradeProgress = remember { Animatable(0f) }
    val totalLevelSum = body.slots.sumOf { it.level }
    var lastLevelSum by remember(body.id) { mutableIntStateOf(totalLevelSum) }
    var upgradedSlotIdx by remember(body.id) { mutableStateOf<Int?>(null) }
    val latestSelected by rememberUpdatedState(selectedSlotIndex)
    LaunchedEffect(totalLevelSum) {
        if (totalLevelSum > lastLevelSum) {
            upgradedSlotIdx = latestSelected ?: body.slots.indexOfLast { it.level > 0 }.takeIf { it >= 0 }
            if (latestMotion) {
                upgradeProgress.snapTo(0.01f)
                upgradeProgress.animateTo(1f, animationSpec = tween(durationMillis = UPGRADE_ANIM_MS))
                upgradeProgress.snapTo(0f)
            }
        }
        lastLevelSum = totalLevelSum
    }

    return DioramaAnimationState(
        animPhase = animPhase,
        launchProgress = launchProgress.value,
        upgradedSlotIndex = upgradedSlotIdx,
        upgradeBurstProgress = upgradeProgress.value
    )
}

private class DioramaSceneState(
    val selectedSlotIndex: Int?,
    val status: StatusHealth,
    val campusTier: BuildingTier,
    val dysonProgress: Float,
    val holdingCargo: Boolean,
    val storming: Boolean,
    val anim: DioramaAnimationState,
    val veinFractions: List<Float>
)

private fun DrawScope.drawDioramaScene(
    layout: DioramaLayout,
    body: BodyState,
    scene: DioramaSceneState,
    tokens: OrbitColorTokens
) {
    drawPlanetHorizonBackdrop(
        bodyId = body.id,
        layout = layout,
        campusTier = scene.campusTier,
        dysonProgress = scene.dysonProgress,
        tokens = tokens,
        animPhase = scene.anim.animPhase
    )
    drawAutonomousRovers(layout, scene.campusTier, tokens, scene.anim.animPhase)
    drawHoveringDrones(layout, scene.campusTier, tokens, scene.anim.animPhase)
    if (scene.storming) {
        val stormCenter = Offset(size.width * 0.5f, layout.horizonTopY + size.height * 0.25f)
        val stormRadius = size.width * 0.36f
        drawDustStorm(stormCenter, stormRadius, tokens)
    }
    drawCampusBuildings(layout, body, scene, tokens)
}

private fun DrawScope.drawCampusBuildings(
    layout: DioramaLayout,
    body: BodyState,
    scene: DioramaSceneState,
    tokens: OrbitColorTokens
) {
    val throttled = scene.status != StatusHealth.BALANCED && scene.status != StatusHealth.HOLDING_CARGO
    for (idx in layout.slotCenters.indices) {
        drawSingleCampusSlot(idx, layout, body, scene, throttled, tokens)
    }
}

private fun DrawScope.drawSingleCampusSlot(
    idx: Int,
    layout: DioramaLayout,
    body: BodyState,
    scene: DioramaSceneState,
    throttled: Boolean,
    tokens: OrbitColorTokens
) {
    val center = layout.slotCenters[idx]
    val slot = body.slots.getOrNull(idx)
    val moduleType = slot?.moduleType
    val isSelected = scene.selectedSlotIndex == idx
    if (moduleType == null || slot.level <= 0) {
        drawEmptyBuildPad(center, layout.slotRadius, isSelected, tokens, scene.anim.animPhase)
        return
    }
    val tier = BuildingTier.forLevel(slot.level)
    val isUpgrading = scene.anim.upgradedSlotIndex == idx && scene.anim.upgradeBurstProgress > 0f
    val bounceAmp = 0.16f
    val bounceScale =
        if (isUpgrading) {
            1f + kotlin.math.sin(scene.anim.upgradeBurstProgress * kotlin.math.PI).toFloat() * bounceAmp
        } else {
            1f
        }
    drawTieredBuilding(
        moduleType = moduleType,
        tier = tier,
        center = center,
        radius = layout.slotRadius,
        isSelected = isSelected,
        tokens = tokens,
        animPhase = scene.anim.animPhase,
        scaleFactor = bounceScale
    )
    if (moduleType == ModuleType.LAUNCH_PAD && scene.anim.launchProgress > 0f) {
        drawRocketLaunchChoreography(center, layout.slotRadius, tier, scene.anim.launchProgress, tokens)
    }
    if (isUpgrading) {
        drawUpgradeSparkBurst(center, layout.slotRadius, scene.anim.upgradeBurstProgress, tokens)
    }
    val badgeStatus =
        when {
            scene.holdingCargo && moduleType == ModuleType.LAUNCH_PAD -> StatusHealth.HOLDING_CARGO
            throttled -> scene.status
            else -> StatusHealth.BALANCED
        }
    val upgradeReady = canAffordNextLevel(body, moduleType, slot.level)
    drawDioramaStatusBadge(
        center = center,
        radius = layout.slotRadius,
        status = badgeStatus,
        upgradeReady = upgradeReady,
        tokens = tokens
    )
    scene.veinFractions.getOrNull(idx)?.let { fraction ->
        drawVeinGauge(center, layout.slotRadius, fraction, tokens)
    }
}

private fun canAffordNextLevel(
    body: BodyState,
    type: ModuleType,
    level: Int
): Boolean {
    if (level >= Catalog.moduleDef(type).maxLevel) return false
    val cost = Catalog.moduleCostForLevel(type, level + 1)
    return cost.all { (res, needed) -> (body.stockpiles[res] ?: 0.0) >= needed }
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
            val tier = BuildingTier.forLevel(slot.level).tierNumber
            stringResource(R.string.inspector_level, slot.level) + " • " +
                stringResource(R.string.diorama_tier_label, tier)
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
                .background(tokens.surface.copy(alpha = 0.82f), RoundedCornerShape(8.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.hud_throttle_label, NumberFormatter.formatPercent(throttle)),
            style = MaterialTheme.typography.labelSmall,
            color = if (throttle < 1.0) tokens.warningAmber else tokens.balanced
        )
        Text(
            text =
                stringResource(R.string.hud_power_value, NumberFormatter.formatPercent(powerRatio)) + " • " +
                    stringResource(R.string.hud_heat_value, NumberFormatter.formatPercent(thermalRatio)),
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
    onSelectSlot: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier =
            modifier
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
                            color =
                                if (isSelected) {
                                    tokens.primaryAccent
                                } else {
                                    tokens.surfaceElevated.copy(alpha = 0.84f)
                                },
                            shape = RoundedCornerShape(8.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isSelected) tokens.primaryAccent else tokens.border,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectSlot(slot.index) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
