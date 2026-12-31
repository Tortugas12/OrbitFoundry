package com.orbitfoundry.ui.canvas

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalContext
import kotlin.coroutines.coroutineContext

private const val ORBIT_CYCLE_MS = 18_000

/**
 * Returns true when animations are permitted. Respects Android's system animator scale
 * (`MotionDurationScale == 0`) so reduced-motion users get crisp static hero frames.
 */
@Composable
fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale =
            try {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                )
            } catch (_: SecurityException) {
                1f
            }
        scale > 0f
    }
}

/**
 * Continuous 0..1 phase for ambient cloud drift, asteroid rotation, and ring flow.
 * Freezes cleanly at 0f when reduced motion is enabled.
 */
@Composable
fun rememberAmbientPhase(motionEnabled: Boolean = rememberMotionEnabled()): Float {
    if (!motionEnabled) return 0f
    val transition = rememberInfiniteTransition(label = "orbitAmbientPhase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = ORBIT_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
        label = "ambientPhaseValue"
    )
    return phase
}

/** Helper for coroutine-based animations to inspect the active [MotionDurationScale]. */
suspend fun isCoroutineMotionEnabled(): Boolean {
    val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    return scale > 0f
}
