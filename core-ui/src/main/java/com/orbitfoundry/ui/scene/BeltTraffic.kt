package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import com.orbitfoundry.sim.GoodsRoute
import com.orbitfoundry.sim.ResourceType
import kotlin.math.abs

/** One picture on a belt. */
class BeltItem internal constructor(
    val resource: ResourceType,
    val way: BeltWay
) {
    var travelled = 0f
        internal set

    /** Where it was drawn last, so that nearer goods can be put in front of those behind them. */
    internal var spot = Offset.Zero
}

/**
 * Sends goods over the belts as often as they are really made and used. In a big factory one picture stands for many
 * units, or the belts would be packed. Two pictures never ride on top of each other.
 */
class BeltTraffic(private val plan: BeltPlan) {
    private class Sender(
        val route: GoodsRoute,
        val way: BeltWay
    ) {
        var perSec = 0f

        /** Units that are ready to go, in pictures. */
        var waiting = 0f
    }

    private val senders = mutableListOf<Sender>()
    private val bookings = mutableMapOf<Int, MutableList<Float>>()
    private val moved = mutableMapOf<Int, Float>()
    private val onTheWay = mutableListOf<BeltItem>()
    private var now = 0f

    val items: List<BeltItem>
        get() = onTheWay

    /** How many units one picture stands for. */
    var unitsPerItem = 1.0
        private set

    private val speed = SPEED * plan.radius
    private val gap = SPACING / SPEED

    /** How far a district's belts have moved. They stand still while there is nothing to carry. */
    fun moved(line: Int): Float = moved[line] ?: 0f

    /** Called once per game step. Goods that are already on their way finish it. */
    fun show(routes: List<GoodsRoute>) {
        val isNew = now == 0f
        val known = senders.associateBy { it.route.copy(perSec = 0.0) }
        senders.clear()
        for (route in routes) {
            val key = route.copy(perSec = 0.0)
            val sender = known[key] ?: plan.way(route.from, route.to)?.let { Sender(key, it) } ?: continue
            sender.perSec = route.perSec.toFloat()
            senders += sender
        }
        unitsPerItem = scaleFor(busiestLane())
        if (isNew) startFull()
    }

    fun advance(seconds: Float) {
        now += seconds
        val busy = (senders.map { it.way.line } + onTheWay.map { it.way.line }).distinct()
        for (line in busy) moved[line] = (moved(line) + seconds * speed) % WRAP
        for (item in onTheWay) item.travelled += seconds * speed
        onTheWay.removeAll { it.travelled >= it.way.path.length }
        for (sender in senders) {
            val pictures = (sender.perSec / unitsPerItem).toFloat().coerceAtLeast(LEAST_PER_SEC)
            sender.waiting = (sender.waiting + pictures * seconds).coerceAtMost(LONGEST_QUEUE)
        }
        for (sender in senders.sortedByDescending { it.waiting }) {
            if (sender.waiting >= 1f && book(sender.way)) {
                sender.waiting -= 1f
                onTheWay += BeltItem(sender.route.resource, sender.way)
            }
        }
        for (times in bookings.values) times.removeAll { it < now - gap }
    }

    /** Everyone moves equally fast, so whoever gets onto a lane at another time never meets the others there. */
    private fun book(way: BeltWay): Boolean {
        val arrivals = way.lanes.mapIndexed { nth, lane -> lane to now + way.path.stations[nth] / speed }
        val isFree = arrivals.all { (lane, time) -> bookings[lane].orEmpty().none { abs(it - time) < gap } }
        if (isFree) for ((lane, time) in arrivals) bookings.getOrPut(lane) { mutableListOf() } += time
        return isFree
    }

    private fun busiestLane(): Double {
        val load = mutableMapOf<Int, Double>()
        for (sender in senders) {
            for (lane in sender.way.lanes) load[lane] = (load[lane] ?: 0.0) + sender.perSec
        }
        return load.values.maxOrNull() ?: 0.0
    }

    private fun scaleFor(unitsPerSec: Double): Double {
        val most = FULLEST / gap
        var step = 1.0
        while (unitsPerSec / step > most && step < LARGEST_STEP) {
            step = scaleSteps.map { it * step }.first { unitsPerSec / it <= most || it >= step * TEN }
        }
        return step
    }

    /** The belts have been running before the player looks. */
    private fun startFull() {
        senders.forEachIndexed { nth, sender -> sender.waiting = (nth * UNEVEN) % 1f }
        repeat((WARM_UP_SEC / WARM_UP_STEP).toInt()) { advance(WARM_UP_STEP) }
    }

    private companion object {
        /** In pad radii, per second. */
        const val SPEED = 0.8f
        const val SPACING = 0.5f
        const val FULLEST = 0.7f
        const val LEAST_PER_SEC = 0.08f
        const val LONGEST_QUEUE = 2f
        const val WRAP = 100_000f
        const val WARM_UP_SEC = 30f
        const val WARM_UP_STEP = 0.1f
        const val UNEVEN = 0.37f
        const val TEN = 10.0
        const val LARGEST_STEP = 1e12
        val scaleSteps = listOf(2.0, 5.0, TEN)
    }
}
