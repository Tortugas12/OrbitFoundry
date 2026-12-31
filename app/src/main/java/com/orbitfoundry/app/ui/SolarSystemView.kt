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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyRules
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.RetroUpgrades
import com.orbitfoundry.sim.RouteDestination
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.canvas.DysonPanel
import com.orbitfoundry.ui.canvas.DysonShellGeometry
import com.orbitfoundry.ui.canvas.SolarSystemGeometry
import com.orbitfoundry.ui.canvas.SolarSystemLayout
import com.orbitfoundry.ui.canvas.drawDustStorm
import com.orbitfoundry.ui.canvas.drawRetroRouteChevron
import com.orbitfoundry.ui.canvas.drawStarfield
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.canvas.drawStylizedBody
import com.orbitfoundry.ui.canvas.drawSunAndDysonShell
import com.orbitfoundry.ui.canvas.rememberAmbientPhase
import com.orbitfoundry.ui.components.HoverTooltipCard
import com.orbitfoundry.ui.components.colorForStatus
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens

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
                onBodyClicked = onBodyClicked,
                onBodyInspect = onBodyInspect,
                onZoomIn = onZoomIn
            )
            val hoverTarget = hoveredBody
            if (hoverTarget != null) {
                val unlocked = gameState.bodies.getValue(hoverTarget).unlocked
                val nextRetro = RetroUpgrades.nextForOrigin(hoverTarget, gameState)
                val detail =
                    if (unlocked && nextRetro != null) {
                        stringResource(
                            R.string.retro_ship_cue,
                            stringResource(resourceNameRes(nextRetro.resource)),
                            stringResource(retroUpgradeNameRes(nextRetro.id)),
                            stringResource(bodyNameRes(nextRetro.targetBodies.first()))
                        )
                    } else {
                        stringResource(
                            if (unlocked) R.string.tooltip_body_unlocked else R.string.tooltip_body_locked
                        )
                    }
                HoverTooltipCard(
                    title = stringResource(bodyNameRes(hoverTarget)),
                    subtitle = stringResource(bodyDescRes(hoverTarget)),
                    detailLine = detail,
                    modifier = Modifier.tooltipNear(hoverPos)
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
    val animPhase = rememberAmbientPhase()
    var pan by remember { mutableStateOf(Offset.Zero) }
    val totalSegments = gameState.dyson.totalSegments
    val panels = remember(totalSegments) { DysonShellGeometry.panels(totalSegments) }
    // The canvas redraws on every frame, but health and weather only change with the game state.
    val scene =
        remember(gameState) {
            SystemSceneState(
                gameState = gameState,
                health =
                    gameState.bodies.values.filter { it.unlocked }.associate { body ->
                        body.id to ThrottleCalculator.computeBodyBudget(body, gameState).statusHealth
                    },
                marsStorming = BodyRules.marsForecast(gameState).active
            )
        }
    Canvas(
        modifier =
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .testTag(OrbitTestTags.SOLAR_SYSTEM_CANVAS)
                .pointerInput(Unit) {
                    fun bodyAt(position: Offset): BodyId? =
                        SolarSystemGeometry.hitTestBody(
                            SolarSystemGeometry.computeLayout(size.toSize()),
                            position - pan
                        )
                    detectCanvasGestures(
                        CanvasGestureHandlers(
                            onTap = { bodyAt(it)?.let(latestClick) },
                            onSecondaryTap = { bodyAt(it)?.let(latestInspect) },
                            onHover = { pos -> latestHover(pos?.let(::bodyAt), pos ?: Offset.Zero) },
                            onPan = { pan = clampPan(pan + it, size) },
                            onZoomIn = { latestZoomIn() },
                            onZoomOut = {}
                        )
                    )
                }
    ) {
        drawStarfield(tokens)
        val layout = SolarSystemGeometry.computeLayout(size)
        translate(pan.x, pan.y) {
            drawSystemScene(layout, scene, selectedBody, panels, tokens, animPhase.value)
        }
    }
    SolarTrafficLayer(gameState = gameState, panels = panels, pan = pan, tokens = tokens)
}

private const val STATUS_OFFSET_X = 1.1f
private const val STATUS_OFFSET_Y = 0.9f
private const val STATUS_RADIUS_RATIO = 0.34f

private class SystemSceneState(
    val gameState: GameState,
    val health: Map<BodyId, StatusHealth>,
    val marsStorming: Boolean
)

private fun DrawScope.drawSystemScene(
    layout: SolarSystemLayout,
    scene: SystemSceneState,
    selectedBody: BodyId,
    panels: List<DysonPanel>,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val gameState = scene.gameState
    drawSunAndDysonShell(
        center = layout.sunCenter,
        sunRadius = layout.sunRadius,
        panels = panels,
        completed = gameState.dyson.segmentsCompleted,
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
    drawRouteLines(layout, gameState, tokens)
    for (node in layout.nodes) {
        val status = scene.health[node.bodyId]
        if (selectedBody == node.bodyId) {
            drawCircle(
                color = tokens.primaryAccent,
                radius = node.nodeRadius * 1.45f,
                center = node.center,
                style = Stroke(width = 3f)
            )
        }
        drawStylizedBody(
            bodyId = node.bodyId,
            center = node.center,
            radius = node.nodeRadius,
            unlocked = status != null,
            tokens = tokens,
            animPhase = animPhase,
            sunCenter = layout.sunCenter
        )
        if (node.bodyId == BodyId.MARS && scene.marsStorming) {
            drawDustStorm(node.center, node.nodeRadius, tokens)
        }
        if (status != null) {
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

private fun DrawScope.drawRouteLines(
    layout: SolarSystemLayout,
    gameState: GameState,
    tokens: OrbitColorTokens
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
    for (route in gameState.routes) {
        val start = layout.centerOf(route.sourceBody)
        val end = layout.targetOf(route.destination)?.first
        if (start != null && end != null) {
            drawLine(
                color = if (route.holding) tokens.holdingCargo else tokens.primaryAccent.copy(alpha = 0.45f),
                start = start,
                end = end,
                strokeWidth = 2f,
                pathEffect = dash
            )
            val dest = route.destination
            val isRetro =
                dest is RouteDestination.BodyTarget &&
                    RetroUpgrades.forOrigin(route.sourceBody).any {
                        it.resource == route.resource && dest.bodyId in it.targetBodies
                    }
            if (isRetro) {
                drawRetroRouteChevron(start, end, tokens)
            }
        }
    }
}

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
            val labelRes = if (unlocked) R.string.hud_body_shortcut else R.string.hud_body_shortcut_locked
            Text(
                text = stringResource(labelRes, bodyId.index + 1, name),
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
