package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.RouteDestination
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.canvas.SolarSystemGeometry
import com.orbitfoundry.ui.canvas.SolarSystemLayout
import com.orbitfoundry.ui.canvas.drawStarfield
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.canvas.drawStylizedBody
import com.orbitfoundry.ui.canvas.drawSunAndDysonRing
import com.orbitfoundry.ui.components.HoverTooltipCard
import com.orbitfoundry.ui.components.colorForStatus
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.roundToInt

@Composable
fun SolarSystemView(
    gameState: GameState,
    selectedBody: BodyId,
    onBodyClicked: (BodyId) -> Unit,
    onBodyInspect: (BodyId) -> Unit,
    onZoomIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    var hoveredBody by remember { mutableStateOf<BodyId?>(null) }
    var hoverPos by remember { mutableStateOf(Offset.Zero) }

    val latestClick by rememberUpdatedState(onBodyClicked)
    val latestInspect by rememberUpdatedState(onBodyInspect)
    val latestZoomIn by rememberUpdatedState(onZoomIn)

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(OrbitTestTags.SOLAR_SYSTEM_VIEW)
                .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            SolarSystemCanvas(
                gameState = gameState,
                selectedBody = selectedBody,
                tokens = tokens,
                onHoverChanged = { body, pos ->
                    hoveredBody = body
                    hoverPos = pos
                },
                onBodyClicked = latestClick,
                onBodyInspect = latestInspect,
                onZoomIn = latestZoomIn
            )
            val hoverTarget = hoveredBody
            if (hoverTarget != null) {
                val unlocked = gameState.bodies.getValue(hoverTarget).unlocked
                HoverTooltipCard(
                    title = stringResource(bodyNameRes(hoverTarget)),
                    subtitle = stringResource(bodyDescRes(hoverTarget)),
                    detailLine =
                        stringResource(
                            if (unlocked) R.string.tooltip_body_unlocked else R.string.tooltip_body_locked
                        ),
                    modifier =
                        Modifier.offset {
                            IntOffset(
                                hoverPos.x.roundToInt() + 14,
                                hoverPos.y.roundToInt() + 14
                            )
                        }
                )
            }
            Text(
                text = stringResource(R.string.hud_hint_controls),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
            )
        }
        BodyShortcutStrip(gameState = gameState, selectedBody = selectedBody, onBodyClicked = onBodyClicked)
    }
}

@Composable
private fun SolarSystemCanvas(
    gameState: GameState,
    selectedBody: BodyId,
    tokens: OrbitColorTokens,
    onHoverChanged: (BodyId?, Offset) -> Unit,
    onBodyClicked: (BodyId) -> Unit,
    onBodyInspect: (BodyId) -> Unit,
    onZoomIn: () -> Unit
) {
    val latestHover by rememberUpdatedState(onHoverChanged)
    val latestClick by rememberUpdatedState(onBodyClicked)
    val latestInspect by rememberUpdatedState(onBodyInspect)
    val latestZoomIn by rememberUpdatedState(onZoomIn)
    Canvas(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom > 1.15f) latestZoomIn()
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val event = awaitPointerEvent()
                        val layout = SolarSystemGeometry.computeLayout(size.toSize())
                        val change = event.changes.firstOrNull() ?: return@awaitEachGesture
                        val hit = SolarSystemGeometry.hitTestBody(layout, change.position)
                        when (event.type) {
                            PointerEventType.Move -> latestHover(hit, change.position)
                            PointerEventType.Exit -> latestHover(null, Offset.Zero)
                            PointerEventType.Scroll -> if (change.scrollDelta.y < 0f) latestZoomIn()
                            PointerEventType.Press ->
                                if (hit != null) {
                                    if (event.buttons.isSecondaryPressed) latestInspect(hit) else latestClick(hit)
                                }
                            else -> Unit
                        }
                    }
                }
    ) {
        drawStarfield(tokens)
        val layout = SolarSystemGeometry.computeLayout(size)
        drawSystemScene(layout, gameState, selectedBody, tokens)
    }
}

private const val STATUS_OFFSET_X = 1.1f
private const val STATUS_OFFSET_Y = 0.9f
private const val STATUS_RADIUS_RATIO = 0.34f
private const val SHUTTLE_RADIUS_PX = 5.5f

private fun DrawScope.drawSystemScene(
    layout: SolarSystemLayout,
    gameState: GameState,
    selectedBody: BodyId,
    tokens: OrbitColorTokens
) {
    drawSunAndDysonRing(
        center = layout.sunCenter,
        sunRadius = layout.sunRadius,
        dysonFraction = gameState.dyson.progressFraction.toFloat(),
        tokens = tokens
    )
    for (node in layout.nodes) {
        drawCircle(
            color = tokens.ringLine.copy(alpha = 0.55f),
            radius = node.orbitRadius,
            center = layout.sunCenter,
            style = Stroke(width = 1.6f)
        )
    }
    drawShuttleArcs(layout, gameState, tokens)
    for (node in layout.nodes) {
        val body = gameState.bodies.getValue(node.bodyId)
        if (selectedBody == node.bodyId) {
            drawCircle(
                color = tokens.primaryAccent,
                radius = node.nodeRadius * 1.45f,
                center = node.center,
                style = Stroke(width = 3f)
            )
        }
        drawStylizedBody(node.bodyId, node.center, node.nodeRadius, body.unlocked, tokens)
        if (body.unlocked) {
            val status = ThrottleCalculator.computeBodyBudget(body, gameState).statusHealth
            val badgeCenter =
                Offset(
                    node.center.x + node.nodeRadius * STATUS_OFFSET_X,
                    node.center.y - node.nodeRadius * STATUS_OFFSET_Y
                )
            drawStatusShapeOnCanvas(
                status = status,
                center = badgeCenter,
                radius = node.nodeRadius * STATUS_RADIUS_RATIO,
                color = colorForStatus(status, tokens)
            )
        }
    }
}

private fun DrawScope.drawShuttleArcs(
    layout: SolarSystemLayout,
    gameState: GameState,
    tokens: OrbitColorTokens
) {
    val centers = layout.nodes.associate { it.bodyId to it.center }
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
    for (route in gameState.routes) {
        val start = centers[route.sourceBody]
        val end = resolveDestinationCenter(route.destination, layout, centers)
        if (start != null && end != null) {
            drawLine(
                color = if (route.holding) tokens.holdingCargo else tokens.primaryAccent.copy(alpha = 0.45f),
                start = start,
                end = end,
                strokeWidth = 2f,
                pathEffect = dash
            )
        }
    }
    for (shuttle in gameState.shuttles) {
        val start = centers[shuttle.sourceBody]
        val end = resolveDestinationCenter(shuttle.destination, layout, centers)
        if (start != null && end != null) {
            val progress = shuttleProgress(shuttle.totalDurationSec, shuttle.remainingSec)
            val pos = Offset(start.x + (end.x - start.x) * progress, start.y + (end.y - start.y) * progress)
            drawCircle(color = tokens.secondaryAccent, radius = SHUTTLE_RADIUS_PX, center = pos)
        }
    }
}

private fun resolveDestinationCenter(
    destination: RouteDestination,
    layout: SolarSystemLayout,
    centers: Map<BodyId, Offset>
): Offset? =
    when (destination) {
        RouteDestination.DysonEscrow -> layout.sunCenter
        is RouteDestination.BodyTarget -> centers[destination.bodyId]
    }

private fun shuttleProgress(
    totalSec: Double,
    remainingSec: Double
): Float = if (totalSec <= 0.0) 1f else (1.0 - (remainingSec / totalSec)).toFloat().coerceIn(0f, 1f)

@Composable
private fun BodyShortcutStrip(
    gameState: GameState,
    selectedBody: BodyId,
    onBodyClicked: (BodyId) -> Unit
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (bodyId in BodyId.entries) {
            val unlocked = gameState.bodies.getValue(bodyId).unlocked
            val selected = selectedBody == bodyId
            val name = stringResource(bodyNameRes(bodyId))
            val label = stringResource(R.string.hud_body_shortcut, bodyId.index + 1, name)
            val fullLabel = if (unlocked) label else "$label (${stringResource(R.string.hud_locked)})"
            Text(
                text = fullLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) tokens.background else tokens.onSurface,
                modifier =
                    Modifier
                        .testTag(OrbitTestTags.bodyChip(bodyId.name))
                        .background(
                            color = if (selected) tokens.primaryAccent else tokens.surfaceElevated,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) tokens.primaryAccent else tokens.border,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onBodyClicked(bodyId) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}
