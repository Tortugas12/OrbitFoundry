package com.orbitfoundry.ui.canvas

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.flow.collectLatest
import kotlin.coroutines.coroutineContext

private const val ORBIT_CYCLE_MS = 18_000L

/**
 * Continuous 0..1 phase for ambient cloud drift, asteroid rotation, and ring flow. It rests at 0f while the system's
 * animations are turned off, and follows that setting when it changes. Read the value only while drawing, so a frame
 * redraws the canvas without recomposing the screen around it. Motion stays smooth across the wrap from 1 to 0 only
 * when the phase is multiplied by a whole number.
 */
@Composable
fun rememberAmbientPhase(): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val motion = coroutineContext[MotionDurationScale]
        snapshotFlow { (motion?.scaleFactor ?: 1f) > 0f }.collectLatest { moving ->
            phase.floatValue = 0f
            if (moving) {
                val start = withInfiniteAnimationFrameMillis { it }
                while (true) {
                    withInfiniteAnimationFrameMillis {
                        phase.floatValue = ((it - start) % ORBIT_CYCLE_MS) / ORBIT_CYCLE_MS.toFloat()
                    }
                }
            }
        }
    }
    return phase
}

/** Helper for coroutine-based animations to inspect the active [MotionDurationScale]. */
suspend fun isCoroutineMotionEnabled(): Boolean {
    val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    return scale > 0f
}
