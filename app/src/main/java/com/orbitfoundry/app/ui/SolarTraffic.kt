package com.orbitfoundry.app.ui

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.RouteDestination
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.canvas.DysonPanel
import com.orbitfoundry.ui.canvas.SolarSystemGeometry
import com.orbitfoundry.ui.canvas.SolarSystemLayout
import com.orbitfoundry.ui.canvas.drawArrivalPulse
import com.orbitfoundry.ui.canvas.drawNewestPanelGlow
import com.orbitfoundry.ui.canvas.drawShuttle
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.sin

private const val MILLIS_PER_SEC = 1_000f
private const val PULSE_SEC = 0.9f
private const val MAX_PULSES = 12
private const val MAX_LIVE_STEP_SEC = 2.0
private const val SHUTTLE_SIZE_RATIO = 0.2f
private const val GLOW_PERIOD_SEC = 2.4f
private const val GLOW_STRENGTH = 0.6f

private class ArrivalPulse(
    val destination: RouteDestination,
    val startedAt: Float
)

/**
 * Everything that moves on the solar map. It has its own canvas, so only this layer redraws on every frame. With
 * animations turned off in the system settings it still updates once per game second.
 */
@Composable
internal fun SolarTrafficLayer(
    gameState: GameState,
    panels: List<DysonPanel>,
    pan: Offset,
    tokens: OrbitColorTokens
) {
    val clock = rememberFrameClock()
    val pulses = rememberArrivalPulses(gameState, clock)
    // The game moves once a second; the time since that step fills in the frames between.
    val steppedAt = remember(gameState.simTimeSec) { Snapshot.withoutReadObservation { clock.value } }
    Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val now = clock.value
        val layout = SolarSystemGeometry.computeLayout(size)
        translate(pan.x, pan.y) {
            drawNewestPlate(layout, gameState, panels, now, tokens)
            drawShuttles(layout, gameState.shuttles, (now - steppedAt).coerceIn(0f, 1f), tokens)
            for (pulse in pulses) {
                val target = layout.targetOf(pulse.destination)
                val age = (now - pulse.startedAt) / PULSE_SEC
                if (target != null && age in 0f..1f) {
                    drawArrivalPulse(target.first, target.second, age, tokens)
                }
            }
        }
    }
}

@Composable
private fun rememberFrameClock(): State<Float> {
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val motionOff = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        if (!motionOff) {
            val start = withInfiniteAnimationFrameMillis { it }
            while (true) {
                withInfiniteAnimationFrameMillis { seconds.floatValue = (it - start) / MILLIS_PER_SEC }
            }
        }
    }
    return seconds
}

@Composable
private fun rememberArrivalPulses(
    gameState: GameState,
    clock: State<Float>
): List<ArrivalPulse> {
    val pulses = remember { mutableStateListOf<ArrivalPulse>() }
    val previous = remember { mutableStateOf(gameState) }
    LaunchedEffect(gameState.simTimeSec) {
        val now = clock.value
        pulses.removeAll { now - it.startedAt > PULSE_SEC }
        val landed = landedShuttles(previous.value, gameState).map { it.destination }.distinct()
        for (destination in landed.take(MAX_PULSES - pulses.size)) {
            pulses.add(ArrivalPulse(destination, now))
        }
        previous.value = gameState
    }
    return pulses
}

/** Shuttles that finished their trip between two live steps. A long absence or a jump is not an arrival to show. */
internal fun landedShuttles(
    before: GameState,
    after: GameState
): List<ShuttleInFlight> {
    val elapsed = after.simTimeSec - before.simTimeSec
    val live = elapsed > 0.0 && elapsed <= MAX_LIVE_STEP_SEC
    if (!live || before.currentSystem != after.currentSystem) return emptyList()
    val flying = after.shuttles.mapTo(HashSet()) { it.id }
    return before.shuttles.filter { it.id !in flying }
}

internal fun shuttleProgress(
    shuttle: ShuttleInFlight,
    sinceStepSec: Float
): Float {
    if (shuttle.totalDurationSec <= 0.0) return 1f
    val remaining = shuttle.remainingSec - sinceStepSec
    return (1.0 - remaining / shuttle.totalDurationSec).toFloat().coerceIn(0f, 1f)
}

private fun DrawScope.drawShuttles(
    layout: SolarSystemLayout,
    shuttles: List<ShuttleInFlight>,
    sinceStepSec: Float,
    tokens: OrbitColorTokens
) {
    for (shuttle in shuttles) {
        val start = layout.centerOf(shuttle.sourceBody)
        val end = layout.targetOf(shuttle.destination)?.first
        if (start != null && end != null) {
            drawShuttle(
                start = start,
                end = end,
                progress = shuttleProgress(shuttle, sinceStepSec),
                size = layout.sunRadius * SHUTTLE_SIZE_RATIO,
                tokens = tokens
            )
        }
    }
}

private fun DrawScope.drawNewestPlate(
    layout: SolarSystemLayout,
    gameState: GameState,
    panels: List<DysonPanel>,
    now: Float,
    tokens: OrbitColorTokens
) {
    val newest = panels.getOrNull(gameState.dyson.segmentsCompleted - 1) ?: return
    val wave = (sin(now * 2.0 * PI / GLOW_PERIOD_SEC).toFloat() + 1f) / 2f
    drawNewestPanelGlow(layout.sunCenter, layout.sunRadius, newest, wave * GLOW_STRENGTH, tokens)
}

internal fun SolarSystemLayout.centerOf(bodyId: BodyId): Offset? = nodes.firstOrNull { it.bodyId == bodyId }?.center

/** Center and size of whatever a shuttle is flying to. */
internal fun SolarSystemLayout.targetOf(destination: RouteDestination): Pair<Offset, Float>? =
    when (destination) {
        RouteDestination.DysonEscrow -> sunCenter to sunRadius
        is RouteDestination.BodyTarget ->
            nodes.firstOrNull { it.bodyId == destination.bodyId }?.let { it.center to it.nodeRadius }
    }
