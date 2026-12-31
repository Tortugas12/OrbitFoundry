package com.orbitfoundry.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GoodsFlow
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.scene.BeltPlan
import com.orbitfoundry.ui.scene.SceneCamera
import com.orbitfoundry.ui.scene.SceneGeometry
import com.orbitfoundry.ui.scene.SceneLayout
import com.orbitfoundry.ui.scene.onScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneGeometryTest {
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

    private fun forEachLayout(check: (String, SceneLayout) -> Unit) {
        for ((name, size) in windows) {
            for (body in BodyId.entries) check("$name, $body", SceneGeometry.layout(body, size))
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
    fun buildingsNeverOverlapAndStayInsideTheirDistrict() =
        forEachLayout { name, layout ->
            assertTrue("$name: pads are too small", layout.padRadius >= 14f)
            for (plot in layout.plots) {
                val inside = plot.bounds.inflate(0.5f)
                for (pad in plot.padIndices) {
                    val print = footprint(layout, pad)
                    assertTrue(
                        "$name: pad $pad leaves ${plot.id}",
                        inside.contains(print.topLeft) && inside.contains(print.bottomRight - Offset(0.1f, 0.1f))
                    )
                }
            }
            val prints = layout.padCenters.indices.map { footprint(layout, it).deflate(0.05f) }
            for (a in prints.indices) {
                for (b in a + 1 until prints.size) {
                    assertTrue("$name: pads $a and $b overlap", !prints[a].overlaps(prints[b]))
                }
            }
        }

    @Test
    fun districtsFillTheLandWithoutOverlapping() =
        forEachLayout { name, layout ->
            val window = Rect(Offset.Zero, layout.size)
            assertEquals(name, Districts.forBody(layout.plots.first().id.bodyId).size, layout.plots.size)
            for (plot in layout.plots) {
                assertTrue("$name: ${plot.id} is under the horizon", plot.bounds.top >= layout.horizonY)
                assertTrue("$name: ${plot.id} is on screen", window.contains(plot.bounds.topLeft))
                assertTrue("$name: ${plot.id} is on screen", window.contains(plot.bounds.bottomRight))
            }
            for ((nth, plot) in layout.plots.withIndex()) {
                assertTrue(name, layout.plots.drop(nth + 1).none { it.bounds.overlaps(plot.bounds) })
            }
        }

    @Test
    fun everyPadCanBeHitWhereItIsDrawn() =
        forEachLayout { name, layout ->
            for ((pad, center) in layout.padCenters.withIndex()) {
                assertEquals("$name: pad $pad", pad, SceneGeometry.padAt(layout, center, scale = 1f))
                assertEquals(
                    "$name: pad $pad",
                    Districts.districtOf(layout.plots.first().id.bodyId, pad),
                    SceneGeometry.districtAt(layout, center)
                )
            }
        }

    @Test
    fun theSiloStandsClearOfTheBuildingsAndCanBeHit() =
        forEachLayout { name, layout ->
            assertTrue("$name: on screen", Rect(Offset.Zero, layout.size).contains(layout.silo.center))
            assertTrue("$name: ends inside", layout.silo.bottom <= layout.size.height && layout.silo.left >= 0f)
            assertTrue("$name: bigger than any building", layout.silo.width > layout.padRadius * 2f)
            for (pad in layout.padCenters.indices) {
                assertTrue("$name: pad $pad", !footprint(layout, pad).deflate(0.05f).overlaps(layout.silo))
            }
            val middle = layout.silo.center
            assertTrue("$name: hit", SceneGeometry.isSiloAt(layout, middle))
            assertEquals("$name: no pad there", null, SceneGeometry.padAt(layout, middle, scale = 1f))
        }

    /** What every pad could need at most: one lane in and one lane out. */
    private fun flowsEverywhere(layout: SceneLayout) =
        layout.padCenters.indices.flatMap { pad ->
            listOf(
                GoodsFlow(pad, ResourceType.ALLOYS, toSilo = true),
                GoodsFlow(pad, ResourceType.ORE, toSilo = false)
            )
        }

    @Test
    fun beltsLeadFromTheSiloToEveryBuildingWithoutAGap() =
        forEachLayout { name, layout ->
            val plan = BeltPlan.of(layout, flowsEverywhere(layout))
            assertEquals(name, layout.padCenters.size * 2, plan.trips.size)
            for (trip in plan.trips) {
                for ((near, far) in trip.pieces.zipWithNext()) {
                    assertTrue("$name: gap on the way to ${trip.padIndex}", (near.to - far.from).getDistance() < 0.01f)
                }
                val end = trip.pieces.last().to
                assertTrue(
                    "$name: ends at ${trip.padIndex}",
                    (end - layout.padCenters[trip.padIndex]).getDistance() < 0.01f
                )
                assertTrue("$name: starts at the silo", layout.silo.inflate(1f).contains(trip.pieces.first().from))
            }
        }

    @Test
    fun beltsStayOnScreenAndPassUnderNoOtherBuilding() =
        forEachLayout { name, layout ->
            val plan = BeltPlan.of(layout, flowsEverywhere(layout))
            val window = Rect(Offset.Zero, layout.size)
            for (trip in plan.trips) {
                val others = layout.padCenters.indices.filter { it != trip.padIndex }
                val hidden = others.map { footprint(layout, it).deflate(layout.padRadius * 0.1f) }
                for (step in 0..100) {
                    val spot = trip.at(trip.length * step / 100f, laneOffset = 0f, smoothing = 0f).onScreen()
                    assertTrue("$name: the belt to ${trip.padIndex} leaves the screen at $spot", window.contains(spot))
                    val blocked = hidden.indexOfFirst { it.contains(spot) }
                    assertTrue(
                        "$name: the belt to ${trip.padIndex} runs under ${others.getOrNull(blocked)}",
                        blocked < 0
                    )
                }
            }
        }

    @Test
    fun goodsThatShareALaneNeverRideOnTopOfEachOther() {
        val layout = SceneGeometry.layout(BodyId.EARTH, windows.getValue("tablet"))
        val plan = BeltPlan.of(layout, flowsEverywhere(layout))
        val spacing = 20f
        for (lane in plan.trips.groupBy { it.line to it.toSilo }.values) {
            for (travelled in listOf(0f, 7f, 133f, 10_001f)) {
                val places = lane.flatMap { it.places(travelled, spacing) }.sorted()
                assertTrue(places.zipWithNext().all { (near, far) -> far - near > spacing * 0.99f })
            }
        }
    }

    @Test
    fun buildingsWithoutGoodsGetNoBelt() {
        val layout = SceneGeometry.layout(BodyId.EARTH, windows.getValue("tablet"))
        assertTrue(BeltPlan.of(layout, emptyList()).pieces.isEmpty())
        val one = BeltPlan.of(layout, listOf(GoodsFlow(1, ResourceType.ORE, toSilo = true)))
        assertEquals(listOf(1), one.trips.map { it.padIndex })
        assertTrue(one.pieces.none { it.hasTwoLanes })
    }

    /** The void beside the planet on tablets came from a picture that ended before the window did. */
    private fun assertCovers(
        message: String,
        camera: SceneCamera,
        scene: Size,
        visible: Size
    ) {
        val slack = 0.01f
        val end = camera.toScreen(Offset(scene.width, scene.height))
        assertTrue("$message: left ${camera.offset}", camera.offset.x <= slack && camera.offset.y <= slack)
        assertTrue("$message: right $end", end.x >= visible.width - slack && end.y >= visible.height - slack)
    }

    @Test
    fun theCameraNeverShowsPastTheEdgeOfTheScene() =
        forEachLayout { name, layout ->
            val scene = layout.size
            val panels =
                listOf(scene, scene.copy(width = scene.width - 340f), scene.copy(height = scene.height * 0.44f))
            for (visible in panels.filter { it.width > 0f }) {
                for (plot in layout.plots) {
                    val focused = SceneCamera.focusOn(plot.bounds, scene, visible)
                    assertCovers("$name focus", focused, scene, visible)
                    for (push in listOf(Offset(9_999f, 9_999f), Offset(-9_999f, -9_999f))) {
                        val pushed = SceneCamera.clamp(focused.copy(offset = focused.offset + push), scene, visible)
                        assertCovers("$name pan", pushed, scene, visible)
                    }
                    for (factor in listOf(0.01f, 0.8f, 1.3f, 100f)) {
                        val pivot = Offset(visible.width * 0.9f, visible.height * 0.1f)
                        assertCovers(
                            "$name zoom",
                            SceneCamera.zoom(focused, factor, pivot, scene, visible),
                            scene,
                            visible
                        )
                    }
                }
            }
        }

    @Test
    fun focusBringsTheWholeDistrictIntoView() {
        val layout = SceneGeometry.layout(BodyId.EARTH, Size(1280f, 750f))
        val visible = Size(940f, 750f)
        for (plot in layout.plots) {
            val camera = SceneCamera.focusOn(plot.bounds, layout.size, visible)
            val topLeft = camera.toScreen(plot.bounds.topLeft)
            val bottomRight = camera.toScreen(plot.bounds.bottomRight)
            assertTrue("${plot.id} $topLeft", topLeft.x >= 0f && topLeft.y >= 0f)
            assertTrue("${plot.id} $bottomRight", bottomRight.x <= visible.width && bottomRight.y <= visible.height)
        }
    }

    @Test
    fun zoomingKeepsThePointUnderTheFingerInPlace() {
        val scene = Size(1280f, 750f)
        val pivot = Offset(600f, 400f)
        val before = SceneCamera(2f, Offset(-500f, -300f))
        val after = SceneCamera.zoom(before, 1.2f, pivot, scene, scene)
        val was = before.toScene(pivot)
        val now = after.toScene(pivot)
        assertEquals(was.x, now.x, 0.01f)
        assertEquals(was.y, now.y, 0.01f)
    }
}
