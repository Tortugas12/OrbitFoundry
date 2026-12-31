package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import com.orbitfoundry.sim.GoodsFlow
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.scene.SceneArranger.GROUND_SLOPE

/** A straight piece of belt. [from] is the end nearer to the silo. */
data class BeltPiece(
    val from: Offset,
    val to: Offset,
    val carriesIn: Boolean,
    val carriesOut: Boolean,
    /** Which district's machinery drives it. */
    val line: Int
) {
    val hasTwoLanes: Boolean
        get() = carriesIn && carriesOut
}

/** The way of one kind of goods between a pad and the silo. */
class BeltTrip(
    val padIndex: Int,
    val resource: ResourceType,
    val toSilo: Boolean,
    val line: Int,
    /** Goods that share a lane take turns: this one has every place whose number leaves [turn] when divided by [turns]. */
    val turn: Int,
    val turns: Int,
    val pieces: List<BeltPiece>
) {
    private val ways = pieces.map { Way(it) }

    val length: Float = ways.sumOf { it.length.toDouble() }.toFloat()

    /** How far from the silo the goods of this trip are once the belt has moved by [travelled]. */
    fun places(
        travelled: Float,
        spacing: Float
    ): List<Float> {
        val round = spacing * turns
        val moved = if (toSilo) -travelled else travelled
        val first = (turn * spacing + moved).mod(round)
        return generateSequence(first) { it + round }.takeWhile { it <= length }.toList()
    }

    /** The place on the ground [distance] away from the silo. Corners are cut a little, so nothing jumps there. */
    fun at(
        distance: Float,
        laneOffset: Float,
        smoothing: Float
    ): Offset {
        val before = sharp((distance - smoothing).coerceAtLeast(0f), laneOffset)
        val after = sharp((distance + smoothing).coerceAtMost(length), laneOffset)
        return (before + after) / 2f
    }

    private fun sharp(
        distance: Float,
        laneOffset: Float
    ): Offset {
        var rest = distance
        for (way in ways) {
            if (rest <= way.length || way === ways.last()) {
                // Everything keeps to the right of its own direction.
                val side =
                    if (!way.hasTwoLanes) {
                        0f
                    } else if (toSilo) {
                        -laneOffset
                    } else {
                        laneOffset
                    }
                val across = Offset(-way.direction.y, way.direction.x) * side
                return way.start + way.direction * rest + across
            }
            rest -= way.length
        }
        return Offset.Zero
    }

    /** A piece as it lies on the ground, before the view from above flattens it. */
    private class Way(piece: BeltPiece) {
        val start = piece.from.onGround()
        private val span = piece.to.onGround() - start
        val length = span.getDistance()
        val direction = if (length > 0f) span / length else Offset.Zero
        val hasTwoLanes = piece.hasTwoLanes
    }
}

/** Scene points seen from straight above. */
internal fun Offset.onGround() = Offset(x, y / GROUND_SLOPE)

fun Offset.onScreen() = Offset(x, y * GROUND_SLOPE)

/** All belts of a planet, worked out anew only when a building comes, goes or moves. */
class BeltPlan(
    val pieces: List<BeltPiece>,
    /** Where belts meet or turn. */
    val turntables: List<Offset>,
    val trips: List<BeltTrip>
) {
    companion object {
        fun of(
            layout: SceneLayout,
            flows: List<GoodsFlow>
        ): BeltPlan {
            val pieces = mutableListOf<BeltPiece>()
            val turntables = mutableListOf<Offset>()
            val trips = mutableListOf<BeltTrip>()
            layout.plots.forEachIndexed { line, plot ->
                val own = flows.filter { it.padIndex in plot.padIndices }
                if (own.isNotEmpty()) {
                    val network = DistrictBelts(layout, plot, own, line)
                    pieces += network.pieces
                    turntables += network.turntables
                    trips += network.trips()
                }
            }
            return BeltPlan(pieces, turntables, trips)
        }
    }
}

private class DistrictBelts(
    layout: SceneLayout,
    plot: DistrictPlot,
    private val flows: List<GoodsFlow>,
    private val line: Int
) {
    private val hub = plot.connector.last()
    private val stops = flows.map { it.padIndex }.distinct().associateWith { layout.padCenters[it] }

    private val connector =
        plot.connector.zipWithNext { from, to -> piece(from, to, flows) }

    /** The main belt, cut wherever a branch joins it. Those to the left of the connector lead left. */
    private val main: List<BeltPiece> =
        listOf(-1f, 1f).flatMap { side ->
            val xs = stops.values.map { it.x }.filter { (it - hub.x) * side > 0f }.distinct()
            val outwards = listOf(hub.x) + xs.sortedBy { it * side }
            outwards.zipWithNext { near, far ->
                val beyond = flows.filter { (stops.getValue(it.padIndex).x - far) * side >= 0f }
                piece(Offset(near, hub.y), Offset(far, hub.y), beyond)
            }
        }

    private val branches: Map<Int, BeltPiece> =
        stops.mapValues { (pad, center) ->
            piece(Offset(center.x, hub.y), center, flows.filter { it.padIndex == pad })
        }

    val pieces: List<BeltPiece> = connector + main + branches.values

    val turntables: List<Offset> =
        (plot.connector.drop(1) + stops.values.map { Offset(it.x, hub.y) }).distinct()

    fun trips(): List<BeltTrip> =
        listOf(true, false).flatMap { toSilo ->
            val sharing = flows.filter { it.toSilo == toSilo }
            sharing.mapIndexed { turn, flow ->
                val x = stops.getValue(flow.padIndex).x
                val along = main.filter { isOnTheWay(it, x) }
                val way = connector + along + branches.getValue(flow.padIndex)
                BeltTrip(flow.padIndex, flow.resource, toSilo, line, turn, sharing.size, way)
            }
        }

    private fun isOnTheWay(
        piece: BeltPiece,
        x: Float
    ): Boolean = if (piece.to.x > hub.x) piece.to.x <= x else piece.to.x >= x && x < hub.x

    private fun piece(
        from: Offset,
        to: Offset,
        users: List<GoodsFlow>
    ) = BeltPiece(from, to, users.any { it.toSilo }, users.any { !it.toSilo }, line)
}
