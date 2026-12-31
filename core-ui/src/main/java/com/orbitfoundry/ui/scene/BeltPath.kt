package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import com.orbitfoundry.ui.scene.SceneArranger.GROUND_SLOPE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private const val HALF_TURN = PI.toFloat()

/** Corners flatter than this don't need a curve. */
private const val STRAIGHT = 0.02f

/** A quarter turn is made of this many short straight parts. */
private const val PARTS_PER_QUARTER = 8

/** Scene points seen from straight above. */
fun Offset.onGround() = Offset(x, y / GROUND_SLOPE)

fun Offset.onScreen() = Offset(x, y * GROUND_SLOPE)

private fun Offset.angle(): Float = atan2(y, x)

private fun Offset.dot(other: Offset): Float = x * other.x + y * other.y

/** A short straight part of a belt as it lies on the ground. */
class BeltPart(
    val from: Offset,
    val to: Offset,
    /** How much belt comes before this part. */
    val before: Float
) {
    private val span = to - from
    val length: Float = span.getDistance()
    val direction: Offset = if (length > 0f) span / length else Offset.Zero
}

/** A way over the ground with a curve instead of each corner, except for the [sharp] ones, given by their number. */
class BeltPath(
    corners: List<Offset>,
    curve: Float,
    sharp: Set<Int> = emptySet()
) {
    val parts: List<BeltPart>

    /** How far along the path each corner is, the start and the end included. */
    val stations: List<Float>

    val length: Float

    init {
        val points = mutableListOf(corners.first())
        // Where among the points each corner lies: in the middle of its curve.
        val middles = mutableListOf(0)
        for (nth in 1 until corners.lastIndex) {
            val corner = corners[nth]
            val bend = if (nth in sharp) listOf(corner) else bend(corners[nth - 1], corner, corners[nth + 1], curve)
            middles += points.size + bend.size / 2
            points += bend
        }
        points += corners.last()
        middles += points.lastIndex
        var walked = 0f
        val distances = mutableListOf(0f)
        parts =
            points.zipWithNext { from, to ->
                BeltPart(from, to, walked).also {
                    walked += it.length
                    distances += walked
                }
            }
        length = walked
        stations = middles.map { distances[it] }
    }

    /** The place on the ground after [distance], [aside] to the right of the way. */
    fun at(
        distance: Float,
        aside: Float
    ): Offset {
        val found = parts.binarySearchBy(distance) { it.before }
        val part = parts[(if (found < 0) -found - 2 else found).coerceIn(parts.indices)]
        val across = Offset(-part.direction.y, part.direction.x) * aside
        return part.from + part.direction * (distance - part.before) + across
    }

    private fun bend(
        before: Offset,
        corner: Offset,
        after: Offset,
        curve: Float
    ): List<Offset> {
        val back = before - corner
        val ahead = after - corner
        val toBack = back / back.getDistance()
        val toAhead = ahead / ahead.getDistance()
        val half = acos(toBack.dot(toAhead).coerceIn(-1f, 1f)) / 2f
        val turn = HALF_TURN - half * 2f
        if (turn < STRAIGHT) return listOf(corner)
        // A curve uses at most half of the way to the next corner, which may need the other half.
        val reach = minOf(curve / tan(half), back.getDistance() / 2f, ahead.getDistance() / 2f)
        val radius = reach * tan(half)
        val inwards = toBack + toAhead
        val center = corner + inwards / inwards.getDistance() * (radius / sin(half))
        val start = (corner + toBack * reach - center).angle()
        var sweep = (corner + toAhead * reach - center).angle() - start
        if (sweep > HALF_TURN) sweep -= HALF_TURN * 2f
        if (sweep < -HALF_TURN) sweep += HALF_TURN * 2f
        val steps = ceil(abs(sweep) / HALF_TURN * 2f * PARTS_PER_QUARTER).toInt().coerceAtLeast(2)
        return List(steps + 1) { step ->
            val angle = start + sweep * step / steps
            center + Offset(cos(angle), sin(angle)) * radius
        }
    }
}
