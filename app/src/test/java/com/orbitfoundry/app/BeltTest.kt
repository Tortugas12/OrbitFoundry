package com.orbitfoundry.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GoodsRoute
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.scene.BeltPlan
import com.orbitfoundry.ui.scene.BeltTraffic
import com.orbitfoundry.ui.scene.SceneGeometry
import com.orbitfoundry.ui.scene.SceneLayout
import com.orbitfoundry.ui.scene.onGround
import com.orbitfoundry.ui.scene.onScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BeltTest {
    private val windows =
        mapOf(
            "small phone" to Size(360f, 540f),
            "phone" to Size(411f, 800f),
            "phone on its side" to Size(800f, 312f),
            "foldable" to Size(673f, 760f),
            "tablet" to Size(1280f, 750f),
            "tablet upright" to Size(800f, 1230f),
            "desktop" to Size(1920f, 1030f),
            "narrow desktop window" to Size(500f, 900f),
            "ultrawide" to Size(2560f, 700f)
        )
    private val tablet = SceneGeometry.layout(BodyId.EARTH, windows.getValue("tablet"))

    /** Every window with all pads in use, with every other one and with a single one. */
    private fun forEachPlan(check: (String, SceneLayout, BeltPlan) -> Unit) {
        for ((name, size) in windows) {
            for (body in BodyId.entries) {
                val layout = SceneGeometry.layout(body, size)
                val all = layout.padCenters.indices.toSet()
                val some = listOf(all, all.filter { it % 2 == 0 }.toSet(), all.filter { it % 3 != 1 }.toSet())
                for (pads in some + all.map { setOf(it) }) {
                    check("$name, $body, $pads", layout, BeltPlan.of(layout, pads))
                }
            }
        }
    }

    private fun footprint(
        layout: SceneLayout,
        pad: Int
    ): Rect {
        val center = layout.padCenters[pad]
        val radius = layout.padRadius
        return Rect(
            center.x - radius,
            center.y - radius * SceneGeometry.RISE,
            center.x + radius,
            center.y + radius * SceneGeometry.DROP
        )
    }

    @Test
    fun beltsLeadFromTheSiloToEveryBuilding() =
        forEachPlan { name, layout, plan ->
            for (line in plan.lines) {
                for (pad in line.pads) {
                    val path = checkNotNull(plan.way(null, pad)).path
                    val end = path.at(path.length, aside = 0f).onScreen()
                    assertTrue("$name: ends at $pad", (end - layout.padCenters[pad]).getDistance() < 0.1f)
                    assertTrue("$name: starts in the silo", layout.silo.contains(path.at(0f, 0f).onScreen()))
                }
            }
        }

    @Test
    fun beltsStayOnScreenAndPassUnderNoOtherBuilding() =
        forEachPlan { name, layout, plan ->
            val window = Rect(Offset.Zero, layout.size)
            for (line in plan.lines) {
                for (pad in line.pads) {
                    val path = checkNotNull(plan.way(null, pad)).path
                    val others = layout.padCenters.indices.filter { it != pad }
                    val hidden = others.map { footprint(layout, it).deflate(layout.padRadius * 0.1f) }
                    for (step in 0..100) {
                        val spot = path.at(path.length * step / 100f, aside = 0f).onScreen()
                        assertTrue("$name: the belt to $pad leaves the screen at $spot", window.contains(spot))
                        val blocked = hidden.indexOfFirst { it.contains(spot) }
                        assertTrue("$name: the belt to $pad runs under ${others.getOrNull(blocked)}", blocked < 0)
                    }
                }
            }
        }

    @Test
    fun sortersStandOnlyWhereBeltsMeetAndKeepTheirDistance() =
        forEachPlan { name, layout, plan ->
            for (line in plan.lines) {
                if (line.pads.size == 1) assertTrue("$name: a turn is only a curve", line.sorters.isEmpty())
                assertTrue("$name: too many", line.sorters.size <= line.pads.size)
                val spots = line.sorters.map { it.center }
                for ((nth, spot) in spots.withIndex()) {
                    val nearest = spots.drop(nth + 1).minOfOrNull { (it - spot).getDistance() } ?: continue
                    assertTrue("$name: two sorters on one spot", nearest > layout.padRadius * 1.2f)
                }
            }
        }

    /** Otherwise they would cut the corner and slide through the wall. */
    @Test
    fun goodsGoStraightIntoASorterAndStraightOut() =
        forEachPlan { name, layout, plan ->
            for (line in plan.lines) {
                val ways = line.pads.flatMap { a -> (line.pads - a).map { b -> line.way(a, b) } + line.way(a, null) }
                for (sorter in line.sorters.map { it.center.onGround() }) {
                    val near = ways.flatMap { it.path.parts }.filter { (it.from - sorter).getDistance() < 1f }
                    assertTrue("$name: nothing passes the sorter at $sorter", near.isNotEmpty())
                    for (part in near) {
                        val far = part.length / layout.padRadius
                        assertTrue("$name: goods turn $far from a sorter", far > 0.25f)
                        val isUpright = abs(part.direction.x) < 0.01f || abs(part.direction.y) < 0.01f
                        // Only from behind, where the roof hides it, may a belt come in at a slant.
                        assertTrue("$name: goods come out sideways", isUpright || part.direction.y < 0f)
                    }
                }
            }
        }

    @Test
    fun theSiloIsConnectedToTheSideOfTheFirstSorterIfAllBuildingsAreOnOneSide() {
        val spaceport = checkNotNull(tablet.plots.first { 13 in it.padIndices }).padIndices.take(2)
        val line = BeltPlan.of(tablet, spaceport.toSet()).lines.single()
        assertFalse("nothing is left to come out of its front", line.sorters.single().isOpenInFront)
    }

    @Test
    fun buildingsWithoutGoodsGetNoBelt() {
        assertTrue(BeltPlan.of(tablet, emptySet()).lines.isEmpty())
        val one = BeltPlan.of(tablet, setOf(1))
        assertEquals(setOf(1), one.lines.single().pads)
        assertEquals("a single belt from the silo", 1, one.lines.single().belts.size)
        assertNull("other districts have no belt of their own between them", one.way(1, 9))
    }

    private val direct = GoodsRoute(from = 1, to = 2, resource = ResourceType.ORE, perSec = 0.5)
    private val surplus = GoodsRoute(from = 1, to = null, resource = ResourceType.ORE, perSec = 0.5)

    private fun traffic(vararg routes: GoodsRoute): BeltTraffic {
        val pads = routes.flatMap { listOfNotNull(it.from, it.to) }.toSet()
        return BeltTraffic(BeltPlan.of(tablet, pads)).apply { show(routes.toList()) }
    }

    private fun arrivals(
        traffic: BeltTraffic,
        seconds: Int,
        counts: (GoodsRoute) -> Boolean,
        routes: List<GoodsRoute>
    ): Int {
        val lengths = routes.filter(counts).map { route -> route.from to route.to }
        var before = traffic.items.toSet()
        var arrived = 0
        repeat(seconds * 20) {
            traffic.advance(0.05f)
            val now = traffic.items.toSet()
            arrived += (before - now).count { item -> lengths.any { it.second == endOf(item.way.path.length, routes) } }
            before = now
        }
        return arrived
    }

    private fun endOf(
        length: Float,
        routes: List<GoodsRoute>
    ): Int? {
        val plan = BeltPlan.of(tablet, routes.flatMap { listOfNotNull(it.from, it.to) }.toSet())
        return routes.first { checkNotNull(plan.way(it.from, it.to)).path.length == length }.to
    }

    @Test
    fun oneOrePerSecondSplitsIntoOneEveryTwoSecondsEachWay() {
        val routes = listOf(direct, surplus)
        for (wanted in routes) {
            val traffic = traffic(direct, surplus)
            assertEquals(1.0, traffic.unitsPerItem, 0.0)
            assertEquals(50.0, arrivals(traffic, 100, { it == wanted }, routes).toDouble(), 2.0)
        }
    }

    @Test
    fun inABigFactoryOnePictureStandsForMany() {
        val big = traffic(direct.copy(perSec = 400.0), surplus.copy(perSec = 100.0))
        assertTrue("${big.unitsPerItem}", big.unitsPerItem in 200.0..1_000.0)
        assertTrue("not packed: ${big.items.size}", big.items.size < 30)
        assertTrue(traffic(direct.copy(perSec = 1e9)).unitsPerItem > 1e6)
    }

    @Test
    fun goodsNeverRideOnTopOfEachOther() {
        val pads = tablet.plots.first { 0 in it.padIndices }.padIndices
        val routes =
            pads.flatMap { pad ->
                listOf(GoodsRoute(pad, null, ResourceType.ALLOYS, 0.3), GoodsRoute(null, pad, ResourceType.ORE, 0.4))
            } + direct
        val traffic = traffic(*routes.toTypedArray())
        assertTrue(traffic.items.size > 5)
        repeat(600) {
            traffic.advance(0.05f)
            val places = traffic.items.map { it.way.path.at(it.travelled, tablet.padRadius * BeltPlan.LANE) to it }
            for ((nth, one) in places.withIndex()) {
                for (other in places.drop(nth + 1)) {
                    val isSameLane = one.second.way.lanes.any { it in other.second.way.lanes }
                    val away = (one.first - other.first).getDistance()
                    // Turning goods come a little closer for a moment, under the roof of a sorter.
                    assertTrue("$away apart", !isSameLane || away > tablet.padRadius * 0.2f)
                }
            }
        }
    }

    @Test
    fun goodsOnTheirWayArriveEvenIfNoMoreFollow() {
        val traffic = traffic(direct, surplus)
        traffic.show(emptyList())
        assertTrue(traffic.items.isNotEmpty())
        repeat(1_000) { traffic.advance(0.05f) }
        assertTrue(traffic.items.isEmpty())
        val stopped = traffic.moved(0)
        traffic.advance(1f)
        assertEquals("the belt rests", stopped, traffic.moved(0), 0f)
    }
}
