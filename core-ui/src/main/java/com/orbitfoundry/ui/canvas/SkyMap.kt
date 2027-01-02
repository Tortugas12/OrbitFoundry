package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import com.orbitfoundry.sim.BodyId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal const val FULL_TURN = (2.0 * PI).toFloat()

/** [turnSec] is a whole year there, and [start] the angle at the very beginning of the game. */
private class Orbit(
    val reach: Float,
    val turnSec: Double,
    val start: Float
) {
    fun angle(sec: Double): Float = start + ((sec % turnSec) / turnSec).toFloat() * FULL_TURN

    fun place(sec: Double): Offset = polar(reach, angle(sec))
}

internal fun polar(
    reach: Float,
    angle: Float
) = Offset(cos(angle), sin(angle)) * reach

private fun Offset.angle(): Float = atan2(y, x)

/**
 * Where every world is at any time. The Sun is in the middle, and one unit is the way from there to Earth. Nothing is to
 * scale: real worlds would be too small to see and too slow to watch.
 */
object SkyMap {
    private val home = Orbit(reach = 1f, turnSec = 3_600.0, start = 0.35f)
    private val planets =
        mapOf(
            BodyId.EARTH to home,
            BodyId.MOON to home,
            BodyId.MARS to Orbit(reach = 1.70f, turnSec = 5_400.0, start = 5.40f),
            BodyId.BELT to Orbit(reach = 2.34f, turnSec = 7_800.0, start = 2.50f),
            BodyId.EUROPA to Orbit(reach = 3.35f, turnSec = 11_000.0, start = 0.90f)
        )

    /** Worlds that go around another one. */
    private val moons =
        mapOf(
            BodyId.MOON to Orbit(reach = 0.50f, turnSec = 840.0, start = 3.90f),
            BodyId.EUROPA to Orbit(reach = 0.88f, turnSec = 1_100.0, start = 2.20f)
        )

    /** From the Sun to the farthest place any world gets to. */
    val edge: Float = BodyId.entries.maxOf { reach(it) + (moonReach(it) ?: 0f) }

    /** How far from the Sun a world's path runs, or that of the planet it belongs to. */
    fun reach(world: BodyId): Float = planets.getValue(world).reach

    fun moonReach(world: BodyId): Float? = moons[world]?.reach

    /** The middle of the planet that [world] is or belongs to. */
    fun planet(
        world: BodyId,
        sec: Double
    ): Offset = planets.getValue(world).place(sec)

    fun place(
        world: BodyId,
        sec: Double
    ): Offset = planet(world, sec) + (moons[world]?.place(sec) ?: Offset.Zero)

    /** Solar Construction Station orbit right beside the Sun (well inside Earth's orbit). */
    fun stationPlace(sec: Double): Offset = polar(STATION_REACH, STATION_START + (sec * STATION_SPEED).toFloat())

    const val STATION_REACH = 0.34f
    private const val STATION_START = -0.55f
    private const val STATION_SPEED = 0.004

    internal fun areNeighbors(
        one: BodyId,
        other: BodyId
    ): Boolean = planets.getValue(one) === planets.getValue(other)

    internal fun aroundPlanet(
        world: BodyId,
        sec: Double
    ): Offset = moons[world]?.place(sec) ?: Offset.Zero
}

/**
 * The way of one cargo ship. It leaves along the path of its own world and meets the other one where that will be when
 * the ship arrives.
 */
class SkyFlight(
    val from: BodyId,
    val to: BodyId,
    private val launchSec: Double,
    private val arrivalSec: Double,
    val fromStation: Boolean = false,
    val toStation: Boolean = false
) {
    /** A short hop goes around the planet that both belong to. */
    private val isHop = !fromStation && !toStation && SkyMap.areNeighbors(from, to)
    private val startReach: Float
    private val endReach: Float
    private val startAngle: Float
    private val sweep: Float

    init {
        val start =
            when {
                fromStation -> SkyMap.stationPlace(launchSec)
                isHop -> SkyMap.aroundPlanet(from, launchSec)
                else -> SkyMap.place(from, launchSec)
            }
        val end =
            when {
                toStation -> SkyMap.stationPlace(arrivalSec)
                isHop -> SkyMap.aroundPlanet(to, arrivalSec)
                else -> SkyMap.place(to, arrivalSec)
            }
        startReach = start.getDistance()
        endReach = end.getDistance()
        when {
            // From the middle of a planet any direction is as good as another.
            startReach == 0f -> {
                sweep = HOP_SWEEP
                startAngle = end.angle() - sweep
            }
            endReach == 0f -> {
                sweep = HOP_SWEEP
                startAngle = start.angle()
            }
            else -> {
                startAngle = start.angle()
                sweep = forward(end.angle() - startAngle)
            }
        }
    }

    fun flown(sec: Double): Float = ((sec - launchSec) / (arrivalSec - launchSec)).coerceIn(0.0, 1.0).toFloat()

    /** Where the ship is after this [share] of the way. [nowSec] only matters for a hop, which moves with its planet. */
    fun at(
        share: Float,
        nowSec: Double
    ): Offset {
        val eased =
            when {
                // Quickly away from a planet, and slowly down to it.
                startReach == 0f -> sin(share * QUARTER)
                endReach == 0f -> 1f - cos(share * QUARTER)
                else -> share * share * (3f - 2f * share)
            }
        val reach = startReach + (endReach - startReach) * eased
        val spot = polar(reach, startAngle + sweep * share)
        return if (isHop) spot + SkyMap.planet(from, nowSec) else spot
    }

    /** Where both will meet. */
    fun goal(nowSec: Double): Offset = at(1f, nowSec)

    private companion object {
        const val HOP_SWEEP = 3.6f
        const val QUARTER = FULL_TURN / 4f

        /** Everything in the sky turns the same way, and so do ships unless that would be a long detour. */
        const val LONGEST_WAY_BACK = 1.4f

        fun forward(turn: Float): Float {
            var angle = turn % FULL_TURN
            if (angle < 0f) angle += FULL_TURN
            return if (FULL_TURN - angle < LONGEST_WAY_BACK) angle - FULL_TURN else angle
        }
    }
}
