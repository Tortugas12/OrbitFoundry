package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import com.orbitfoundry.sim.SupplyKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ShuttlePose(
    val center: Offset,
    val facesLeft: Boolean,
    /** Nose up is negative. */
    val tiltDegrees: Float
)

/** The way a supply shuttle takes across the part of the window that no panel covers, so it can always be caught. */
object ShuttleFlight {
    /** Half the length of a shuttle, in dp. It starts and ends this far outside. */
    const val REACH = 46f
    private const val FULL_TURN = (2.0 * PI).toFloat()
    private const val JOIN = 0.10f
    private const val LOOK_AHEAD = 0.004f
    private const val MAX_TILT = 16f

    /** Where it waits while the device shows no animations. */
    fun resting(area: Size): ShuttlePose {
        val spot = Offset(area.width * 0.5f, area.height * 0.42f)
        return ShuttlePose(spot, facesLeft = false, tiltDegrees = 0f)
    }

    /** [progress] runs from 0 to 1 over the whole visit. */
    fun poseAt(
        kind: SupplyKind,
        progress: Float,
        area: Size
    ): ShuttlePose {
        val along = progress.coerceIn(0f, 1f - LOOK_AHEAD)
        val here = place(kind, along, area)
        val way = place(kind, along + LOOK_AHEAD, area) - here
        val steepness = way.y / way.getDistance().coerceAtLeast(0.001f)
        val tilt = steepness * MAX_TILT * if (way.x < 0f) -1f else 1f
        return ShuttlePose(here, way.x < 0f, tilt)
    }

    private fun place(
        kind: SupplyKind,
        progress: Float,
        area: Size
    ): Offset {
        val start = Offset(-REACH, area.height * 0.30f)
        val end = Offset(area.width + REACH, area.height * 0.26f)
        if (kind.passes == 1) {
            val arc = sin(progress * PI.toFloat()) * area.height * 0.16f
            return lerp(start, end, progress) + Offset(0f, arc)
        }
        val angle = progress * kind.passes * FULL_TURN - FULL_TURN / 4f
        val reachX = (area.width / 2f - REACH).coerceAtLeast(0f) * 0.86f
        val reachY = (area.height / 2f - REACH).coerceAtLeast(0f) * 0.62f
        val round = Offset(area.width / 2f + cos(angle) * reachX, area.height / 2f + sin(angle) * reachY)
        val arriving = smooth((progress / JOIN).coerceAtMost(1f))
        val leaving = smooth(((progress - (1f - JOIN)) / JOIN).coerceAtLeast(0f))
        return lerp(lerp(start, round, arriving), end, leaving)
    }

    private fun smooth(share: Float): Float {
        val eased = share * share * (3f - 2f * share)
        return eased
    }
}
