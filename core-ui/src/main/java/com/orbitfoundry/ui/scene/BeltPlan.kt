package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import com.orbitfoundry.ui.scene.SceneArranger.GROUND_SLOPE
import kotlin.math.abs
import kotlin.math.sign

/** All in pad radii. */
private const val CURVE = 0.62f

/** Two junctions closer than this would stand in each other's way, so they become one. */
private const val TOO_CLOSE = 1.3f
private const val LEAST_WAY_OUT = 0.35f
private const val SHORT_WAY_OUT = 0.6f

/** In dp. */
private const val SAME_HEIGHT = 0.5f

/** From the middle of a sorter to where a belt that enters it from the side has its last turn. */
private const val ROOM_BESIDE = 1.4f

/** The least way straight up or down to a sorter after a turn. */
private const val STRAIGHT_IN = 0.6f

/** The most corners, the ends included, of a belt that leads straight from the silo to its district. */
private const val LONGEST_DIRECT = 3

/** Which way goods go: over which pieces of belt, and when they get to each. */
class BeltWay(
    val path: BeltPath,
    /** For each stretch between two corners a number that is the same for everyone who uses it in that direction. */
    val lanes: List<Int>,
    val line: Int,
    private val startsInSilo: Boolean,
    private val endsInSilo: Boolean
) {
    /** The place on the ground after [distance]. The silo's openings are narrow, so the lanes come together there. */
    fun at(
        distance: Float,
        aside: Float,
        narrowing: Float
    ): Offset {
        val fromSilo = if (startsInSilo) distance else Float.MAX_VALUE
        val toSilo = if (endsInSilo) path.length - distance else Float.MAX_VALUE
        return path.at(distance, aside * (minOf(fromSilo, toSilo) / narrowing).coerceIn(0f, 1f))
    }
}

/** Stands where three or four belts meet, so that goods never cross in the open. */
data class BeltSorter(
    val center: Offset,
    /** A belt comes out of it towards the viewer. */
    val isOpenInFront: Boolean
)

/** The belts of one district. */
class BeltLine(
    val number: Int,
    /** Drawn after the silo, because the belt comes out of it towards the viewer. */
    val isInFront: Boolean,
    val belts: List<BeltPath>,
    val sorters: List<BeltSorter>,
    private val network: BeltNetwork
) {
    val pads: Set<Int>
        get() = network.pads.keys

    /** Null stands for the silo. */
    fun way(
        from: Int?,
        to: Int?
    ): BeltWay {
        val spots = network.way(from, to)
        val lanes = spots.zipWithNext { a, b -> (number * network.size + a) * network.size + b }
        // Goods turn on the spot inside a sorter, so they go straight in and straight out.
        val sharp = spots.indices.filter { network.hasSorter(spots[it]) }.toSet()
        val path = BeltPath(spots.map { network.place(it) }, network.curve, sharp)
        return BeltWay(path, lanes, number, startsInSilo = from == null, endsInSilo = to == null)
    }
}

/** All belts of a planet, worked out anew only when a building comes, goes or moves. */
class BeltPlan(
    val lines: List<BeltLine>,
    val radius: Float
) {
    /** The way between two pads of one district, or between a pad and the silo, for which null stands. */
    fun way(
        from: Int?,
        to: Int?
    ): BeltWay? {
        val ends = listOfNotNull(from, to)
        return lines.firstOrNull { it.pads.containsAll(ends) }?.takeIf { ends.isNotEmpty() }?.way(from, to)
    }

    companion object {
        /** How far goods keep to the right of the middle, in pad radii. */
        const val LANE = 0.095f

        fun of(
            layout: SceneLayout,
            connectedPads: Set<Int>
        ): BeltPlan {
            val lines =
                layout.plots.mapIndexedNotNull { number, plot ->
                    val stops = plot.padIndices.filter { it in connectedPads }
                    if (stops.isEmpty()) {
                        null
                    } else {
                        val network = BeltNetwork(layout, plot, stops)
                        val isInFront = plot !in layout.plotsBehindSilo
                        BeltLine(number, isInFront, network.belts(), network.sorters(), network)
                    }
                }
            return BeltPlan(lines, layout.padRadius)
        }
    }
}

/** A district's belts as a tree that starts at the silo. Every spot knows the one before it. */
class BeltNetwork internal constructor(
    layout: SceneLayout,
    plot: DistrictPlot,
    stops: List<Int>
) {
    private val radius = layout.padRadius
    private val spots = mutableListOf<Offset>()
    private val previous = mutableListOf<Int>()

    internal val curve = CURVE * radius
    internal val pads: Map<Int, Int>
    internal val size: Int
        get() = spots.size

    init {
        val columns = stops.map { layout.padCenters[it].x }.distinct()
        val rows = minOf(plot.beltY, plot.connector.first().y)..maxOf(plot.beltY, plot.connector.first().y)
        val hasRowBefore = plot.padIndices.any { layout.padCenters[it].y in rows }
        val connector = connector(plot.connector, columns, hasRowBefore)
        for (spot in connector) add(spot, spots.lastIndex)
        val hub = spots.lastIndex
        val hubX = connector.last().x
        val joints = mutableMapOf(hubX to hub)
        for (side in listOf(-1f, 1f)) {
            var last = hub
            for (x in columns.filter { (it - hubX) * side > 0f }.sortedBy { it * side }) {
                last = add(Offset(x, plot.beltY), last)
                joints[x] = last
            }
        }
        pads =
            stops.associateWith { pad ->
                val center = layout.padCenters[pad]
                add(center, joints.getValue(center.x))
            }
    }

    internal fun place(spot: Int): Offset = spots[spot].onGround()

    private fun add(
        spot: Offset,
        after: Int
    ): Int {
        spots += spot
        previous += after
        return spots.lastIndex
    }

    /**
     * A belt that slants out of the silo meets the main belt where a branch leaves it, if there is one nearby. It keeps
     * its slant for as long as it can and then has one curve.
     */
    private fun connector(
        drawn: List<Offset>,
        columns: List<Float>,
        hasRowBefore: Boolean
    ): List<Offset> {
        // One that goes around another district has to stay where it is.
        if (drawn.size > LONGEST_DIRECT) return drawn
        val start = drawn.first()
        val end = drawn.last()
        val side = sign(end.x - start.x)
        // A second row between the silo and the main belt would be in the way.
        if (!hasRowBefore) intoTheSide(start, end, columns)?.let { return it }
        val isStraight = drawn.size == LONGEST_DIRECT
        val near =
            columns.filter { abs(it - end.x) < TOO_CLOSE * radius && (isStraight || (it - start.x) * side > 0f) }
        val x = near.minByOrNull { abs(it - end.x) } ?: if (drawn.size == LONGEST_DIRECT) return drawn else end.x
        val hub = Offset(x, end.y)
        val sideways = abs(x - start.x)
        val down = sign(end.y - start.y) * GROUND_SLOPE
        val wayOut =
            if (sideways <= abs(end.y - start.y) / GROUND_SLOPE) {
                maxOf(sideways, LEAST_WAY_OUT * radius)
            } else {
                SHORT_WAY_OUT * radius
            }
        val turn = start + Offset(side, down) * wayOut
        val straightIn = minOf(STRAIGHT_IN * radius, abs(end.y - start.y) / 2f)
        val isTooLate = abs(turn.y - hub.y) < straightIn
        return when {
            // The front of a sorter can be seen into, so the belt has to come straight out of it.
            hub.y < start.y && (isTooLate || turn.x != hub.x) -> listOf(start, hub + Offset(0f, straightIn), hub)
            // From behind it may slant in, under the roof.
            isTooLate -> listOf(start, hub)
            else -> listOf(start, turn, hub)
        }
    }

    /**
     * If all buildings are on one side of the silo, its belt joins the main belt before the first sorter and enters that
     * from the side. Null if there is no room for that.
     */
    private fun intoTheSide(
        start: Offset,
        end: Offset,
        columns: List<Float>
    ): List<Offset>? {
        val side = sign(end.x - start.x)
        val first = columns.minBy { it * side }
        val room = (first - start.x) * side - ROOM_BESIDE * radius
        if (columns.size == 1 || room < LEAST_WAY_OUT * radius) return null
        val slanted = abs(end.y - start.y) / GROUND_SLOPE
        return listOf(start, Offset(start.x + side * minOf(slanted, room), end.y), Offset(first, end.y))
    }

    /** How many belts end at each spot. */
    private fun meeting(spot: Int): Int = previous.count { it == spot } + if (previous[spot] >= 0) 1 else 0

    internal fun hasSorter(spot: Int): Boolean = meeting(spot) > 2

    internal fun sorters(): List<BeltSorter> =
        spots.indices.filter(::hasSorter).map { spot ->
            val around = spots.indices.filter { previous[it] == spot } + previous[spot]
            val lowest = around.filter { it >= 0 }.maxOf { spots[it].y }
            BeltSorter(spots[spot], isOpenInFront = lowest > spots[spot].y + SAME_HEIGHT)
        }

    /** One belt runs from end to end or from sorter to sorter, through all the turns between them. */
    internal fun belts(): List<BeltPath> {
        val ends = spots.indices.filter { it != 0 && meeting(it) != 2 }
        return ends.map { end ->
            val way = mutableListOf(end)
            do way += previous[way.last()] while (way.last() != 0 && meeting(way.last()) == 2)
            BeltPath(way.reversed().map { place(it) }, curve)
        }
    }

    internal fun way(
        from: Int?,
        to: Int?
    ): List<Int> {
        val up = toSilo(from)
        val down = toSilo(to)
        val meet = up.first { it in down }
        return up.takeWhile { it != meet } + meet + down.takeWhile { it != meet }.reversed()
    }

    private fun toSilo(pad: Int?): List<Int> =
        generateSequence(pad?.let { pads.getValue(it) } ?: 0) { spot -> previous[spot].takeIf { it >= 0 } }.toList()
}
