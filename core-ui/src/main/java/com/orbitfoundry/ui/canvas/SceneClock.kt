package com.orbitfoundry.ui.canvas

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.flow.collectLatest
import kotlin.coroutines.coroutineContext

private const val MS_PER_SEC = 1_000f
private const val LONGEST_FRAME_SEC = 0.1f
private const val WRAP_SEC = 3_600.0
private const val SPIN_UP_PER_SEC = 1.6f

/**
 * Time for everything that moves in the scene. Each building also has a clock of its own that runs as fast as the
 * building works, so whatever follows it slows down and stops together with the building.
 *
 * Read it only while drawing: reading [seconds] makes the canvas redraw each frame without recomposing the screen.
 */
@Stable
class SceneClock {
    var seconds by mutableFloatStateOf(0f)
        private set

    /** False while the device is set to show no animations. Everything then stands still. */
    var isMoving by mutableStateOf(true)
        internal set

    private var worked = DoubleArray(0)
    private var paces = FloatArray(0)

    fun worked(index: Int): Float = (worked.getOrElse(index) { 0.0 } % WRAP_SEC).toFloat()

    /** 0 for a building at rest, 1 for one at full speed. Changes gradually, like a machine running up or down. */
    fun pace(index: Int): Float = paces.getOrElse(index) { 0f }

    internal fun advance(
        deltaSec: Float,
        activity: List<Float>
    ) {
        if (paces.size != activity.size) {
            worked = DoubleArray(activity.size)
            paces = activity.toFloatArray()
        }
        val easing = (deltaSec * SPIN_UP_PER_SEC).coerceAtMost(1f)
        for (index in activity.indices) {
            paces[index] += (activity[index] - paces[index]) * easing
            worked[index] += (deltaSec * paces[index]).toDouble()
        }
        seconds += deltaSec
    }
}

/**
 * Runs while the screen is shown and follows the system's animation setting when that changes. [onFrame] is told how many
 * seconds went by.
 */
@Composable
fun rememberSceneClock(
    activity: List<Float>,
    onFrame: (Float) -> Unit = {}
): SceneClock {
    val clock = remember { SceneClock() }
    val latestActivity by rememberUpdatedState(activity)
    val latestOnFrame by rememberUpdatedState(onFrame)
    LaunchedEffect(clock) {
        val motion = coroutineContext[MotionDurationScale]
        snapshotFlow { (motion?.scaleFactor ?: 1f) > 0f }.collectLatest { moving ->
            clock.isMoving = moving
            if (moving) {
                var last = withInfiniteAnimationFrameMillis { it }
                while (true) {
                    withInfiniteAnimationFrameMillis { now ->
                        val passed = ((now - last) / MS_PER_SEC).coerceIn(0f, LONGEST_FRAME_SEC)
                        last = now
                        latestOnFrame(passed)
                        clock.advance(passed, latestActivity)
                    }
                }
            }
        }
    }
    return clock
}
