package com.orbitfoundry.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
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
import com.orbitfoundry.sim.SlotLink
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.canvas.drawDustStorm
import com.orbitfoundry.ui.canvas.drawSlotLink
import com.orbitfoundry.ui.canvas.drawVeinGauge
import com.orbitfoundry.ui.canvas.isCoroutineMotionEnabled
import com.orbitfoundry.ui.canvas.rememberAmbientPhase
import com.orbitfoundry.ui.components.HoverTooltipCard
import com.orbitfoundry.ui.diorama.BuildingSpriteResolver
import com.orbitfoundry.ui.diorama.BuildingTier
import com.orbitfoundry.ui.diorama.DioramaGeometry
import com.orbitfoundry.ui.diorama.DioramaLayout
import com.orbitfoundry.ui.diorama.drawAutonomousRovers
import com.orbitfoundry.ui.diorama.drawDioramaStatusBadge
import com.orbitfoundry.ui.diorama.drawEmptyBuildPad
import com.orbitfoundry.ui.diorama.drawHoveringDrones
import com.orbitfoundry.ui.diorama.drawInDp
import com.orbitfoundry.ui.diorama.drawPlanetHorizonBackdrop
import com.orbitfoundry.ui.diorama.drawRocketLaunchChoreography
import com.orbitfoundry.ui.diorama.drawTieredBuilding
import com.orbitfoundry.ui.diorama.drawUpgradeSparkBurst
import com.orbitfoundry.ui.diorama.rememberBuildingSprites
import com.orbitfoundry.ui.diorama.rememberPlanetBackdrop
import com.orbitfoundry.ui.diorama.toDp
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.sin

private const val LAUNCH_ANIM_MS = 2_400
private const val UPGRADE_ANIM_MS = 520
private const val FRESH_LAUNCH_SEC = 2.0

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
            // In the sky, where it covers no building.
            RingBudgetCornerBadge(
                powerRatio = budget.powerRatio,
                thermalRatio = budget.thermalRatio,
                throttle = budget.throttleFactor,
                slotCount = body.slotCount,
                maxSlots = RetroRingSupport.maxSlotsForBody(body.id, gameState),
                modifier = Modifier.align(Alignment.End)
            )
        }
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
    val activeSlotCount =
        reconcileSlotCountDisplay(
            slotCount = body.slotCount,
            maxSlots = RetroRingSupport.maxSlotsForBody(body.id, gameState)
        ).first
    val latestCount by rememberUpdatedState(activeSlotCount)
    val anim = rememberDioramaAnimationState(body, gameState)
    val backdrop by rememberPlanetBackdrop(body.id)
    val sprites by rememberBuildingSprites(body.id)
    var pan by remember { mutableStateOf(Offset.Zero) }
    val scene =
        remember(body, gameState, selectedSlotIndex, status, backdrop, sprites) {
            dioramaScene(body, gameState, selectedSlotIndex, status, backdrop, sprites)
        }

    Canvas(
        modifier =
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .testTag(OrbitTestTags.PLANET_RING_CANVAS)
                .pointerInput(Unit) {
                    fun slotAt(position: Offset): Int? =
                        DioramaGeometry.hitTestSlot(
                            DioramaGeometry.computeLayout(size.toSize() / density, latestCount),
                            (position - pan).toDp(density)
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
        translate(pan.x, pan.y) {
            drawInDp {
                val layout = DioramaGeometry.computeLayout(size, activeSlotCount)
                drawDioramaScene(layout, scene, anim, tokens)
            }
        }
    }
}

/** Values that change on every frame. Read them only while drawing, so that nothing recomposes. */
private class DioramaAnimationState(
    val phase: State<Float>,
    val launch: Animatable<Float, AnimationVector1D>,
    val upgrade: Animatable<Float, AnimationVector1D>,
    val upgradedSlot: State<Int?>
)

@Composable
private fun rememberDioramaAnimationState(
    body: BodyState,
    gameState: GameState
): DioramaAnimationState {
    val phase = rememberAmbientPhase()
    val launch = remember(body.id) { Animatable(0f) }
    val newest = gameState.shuttles.lastOrNull { it.sourceBody == body.id }
    val seenId = remember(body.id) { newest?.id }
    LaunchedEffect(body.id, newest?.id) {
        val justLeft = newest != null && newest.totalDurationSec - newest.remainingSec <= FRESH_LAUNCH_SEC
        launch.snapTo(0f)
        if (justLeft && newest?.id != seenId) launch.playOnce(LAUNCH_ANIM_MS)
    }

    val upgrade = remember(body.id) { Animatable(0f) }
    val upgradedSlot = remember(body.id) { mutableStateOf<Int?>(null) }
    val levels = body.slots.map { it.level }
    val previousLevels = remember(body.id) { mutableStateOf(levels) }
    LaunchedEffect(body.id, levels) {
        val raised = raisedSlot(previousLevels.value, levels)
        previousLevels.value = levels
        upgrade.snapTo(0f)
        if (raised != null) {
            upgradedSlot.value = raised
            upgrade.playOnce(UPGRADE_ANIM_MS)
        }
    }
    return remember(body.id) { DioramaAnimationState(phase, launch, upgrade, upgradedSlot) }
}

/** Runs from 0 to 1 and rests at 0 again. Does nothing while the system's animations are turned off. */
private suspend fun Animatable<Float, AnimationVector1D>.playOnce(durationMs: Int) {
    if (!isCoroutineMotionEnabled()) return
    animateTo(1f, animationSpec = tween(durationMillis = durationMs))
    snapTo(0f)
}

/** The slot that was just built or upgraded. Moving a module or loading a save changes levels in other ways. */
internal fun raisedSlot(
    before: List<Int>,
    after: List<Int>
): Int? {
    val changed = after.indices.filter { after[it] != (before.getOrNull(it) ?: 0) }
    return changed.singleOrNull()?.takeIf { after[it] == (before.getOrNull(it) ?: 0) + 1 }
}

/** Clamps the displayed slot count against active max capacity so HUD never reports e.g. 18/12. */
internal fun reconcileSlotCountDisplay(
    slotCount: Int,
    maxSlots: Int
): Pair<Int, Int> {
    val safeMax = maxSlots.coerceAtLeast(0)
    val safeCount = slotCount.coerceIn(0, safeMax)
    return safeCount to safeMax
}

/** One building as it has to be drawn. Worked out once per game step instead of once per frame. */
private class CampusSlot(
    val moduleType: ModuleType,
    val tier: BuildingTier,
    val badge: StatusHealth,
    val upgradeReady: Boolean,
    val veinFraction: Float?,
    val sprite: ImageBitmap?
)

private class DioramaSceneState(
    val bodyId: BodyId,
    val selectedSlotIndex: Int?,
    val campusTier: BuildingTier,
    val dysonProgress: Float,
    val storming: Boolean,
    val backdrop: ImageBitmap?,
    /** Null marks an empty slot. */
    val slots: List<CampusSlot?>,
    val links: List<SlotLink>
)

private fun dioramaScene(
    body: BodyState,
    gameState: GameState,
    selectedSlotIndex: Int?,
    status: StatusHealth,
    backdrop: ImageBitmap?,
    sprites: Map<String, ImageBitmap>
): DioramaSceneState {
    val holding = gameState.routes.any { it.sourceBody == body.id && it.holding }
    val throttled = status != StatusHealth.BALANCED && status != StatusHealth.HOLDING_CARGO
    val slots =
        body.slots.map { slot ->
            slot.moduleType?.takeIf { slot.level > 0 }?.let { type ->
                val tier = BuildingTier.forLevel(slot.level)
                CampusSlot(
                    moduleType = type,
                    tier = tier,
                    badge =
                        when {
                            holding && type == ModuleType.LAUNCH_PAD -> StatusHealth.HOLDING_CARGO
                            throttled -> status
                            else -> StatusHealth.BALANCED
                        },
                    upgradeReady = canAffordNextLevel(body, type, slot.level),
                    veinFraction =
                        if (body.id == BodyId.ASTEROID_BELT) {
                            BodyRules.veinRemainingFraction(body, gameState, slot.index).toFloat()
                        } else {
                            null
                        },
                    sprite = BuildingSpriteResolver.resolveSprite(sprites, body.id, type)
                )
            }
        }
    return DioramaSceneState(
        bodyId = body.id,
        selectedSlotIndex = selectedSlotIndex,
        campusTier = BuildingTier.forLevel(body.slots.maxOfOrNull { it.level } ?: 1),
        dysonProgress = gameState.dyson.progressFraction.toFloat(),
        storming = body.id == BodyId.MARS && BodyRules.marsForecast(gameState).active,
        backdrop = backdrop,
        slots = slots,
        // Two matched modules link both ways; one line shows both.
        links = RingAdjacency.allLinks(body).distinctBy { setOf(it.slotIndex, it.neighborIndex) }
    )
}

private fun DrawScope.drawDioramaScene(
    layout: DioramaLayout,
    scene: DioramaSceneState,
    anim: DioramaAnimationState,
    tokens: OrbitColorTokens
) {
    val phase = anim.phase.value
    drawPlanetHorizonBackdrop(
        bodyId = scene.bodyId,
        layout = layout,
        campusTier = scene.campusTier,
        dysonProgress = scene.dysonProgress,
        tokens = tokens,
        animPhase = phase,
        backdrop = scene.backdrop
    )
    drawAutonomousRovers(layout, scene.campusTier, tokens, phase)
    drawHoveringDrones(layout, scene.campusTier, tokens, phase)
    if (scene.storming) {
        val stormCenter = Offset(size.width * 0.5f, layout.horizonTopY + size.height * 0.25f)
        val stormRadius = size.width * 0.36f
        drawDustStorm(stormCenter, stormRadius, tokens)
    }
    for (link in scene.links) {
        val slot = layout.slotCenters.getOrNull(link.slotIndex)
        val neighbor = layout.slotCenters.getOrNull(link.neighborIndex)
        if (slot != null && neighbor != null) drawSlotLink(link.kind, neighbor, slot, layout.slotRadius, tokens)
    }
    for (idx in layout.slotCenters.indices) {
        drawCampusSlot(idx, layout, scene, anim, tokens)
    }
}

private fun DrawScope.drawCampusSlot(
    idx: Int,
    layout: DioramaLayout,
    scene: DioramaSceneState,
    anim: DioramaAnimationState,
    tokens: OrbitColorTokens
) {
    val center = layout.slotCenters[idx]
    val radius = layout.slotRadius
    val phase = anim.phase.value
    val isSelected = scene.selectedSlotIndex == idx
    val slot = scene.slots.getOrNull(idx)
    if (slot == null) {
        drawEmptyBuildPad(center, radius, isSelected, tokens, phase)
        return
    }
    val burst = if (anim.upgradedSlot.value == idx) anim.upgrade.value else 0f
    val bounceAmp = 0.16f
    drawTieredBuilding(
        moduleType = slot.moduleType,
        tier = slot.tier,
        center = center,
        radius = radius,
        isSelected = isSelected,
        tokens = tokens,
        animPhase = phase,
        scaleFactor = 1f + sin(burst * PI).toFloat() * bounceAmp,
        sprite = slot.sprite
    )
    if (slot.moduleType == ModuleType.LAUNCH_PAD) {
        drawRocketLaunchChoreography(center, radius, slot.tier, anim.launch.value, tokens)
    }
    drawUpgradeSparkBurst(center, radius, burst, tokens)
    drawDioramaStatusBadge(center, radius, slot.badge, slot.upgradeReady, tokens)
    slot.veinFraction?.let { drawVeinGauge(center, radius, it, tokens) }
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
            stringResource(
                R.string.joined_facts,
                stringResource(R.string.inspector_level, slot.level),
                stringResource(R.string.diorama_tier_label, tier)
            )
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
    val (clampedSlots, safeMaxSlots) = reconcileSlotCountDisplay(slotCount, maxSlots)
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
                stringResource(
                    R.string.joined_facts,
                    stringResource(R.string.hud_power_value, NumberFormatter.formatPercent(powerRatio)),
                    stringResource(R.string.hud_heat_value, NumberFormatter.formatPercent(thermalRatio))
                ),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        Text(
            text = stringResource(R.string.hud_slot_count, clampedSlots, safeMaxSlots),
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
