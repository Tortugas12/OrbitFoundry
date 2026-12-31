package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import kotlin.math.min

/** One district's piece of land. */
data class DistrictPlot(
    val id: DistrictId,
    val bounds: Rect,
    val padIndices: List<Int>,
    /** Where the district's name and warning go, above the buildings. */
    val sign: Offset
)

/** Where everything stands, in dp. The scene is exactly as large as the window, so there is never a gap beside it. */
data class SceneLayout(
    val size: Size,
    val horizonY: Float,
    /** From back to front, which is also the order to draw them in. */
    val plots: List<DistrictPlot>,
    val padCenters: List<Offset>,
    val padRadius: Float
) {
    /** Where projects take shape: on the horizon, beside the goal at the top. */
    val site: Rect
        get() {
            val height = horizonY * SITE_HEIGHT
            val left = (size.width * SITE_X - height / 2f).coerceAtLeast(0f)
            return Rect(left, horizonY - height, left + height, horizonY)
        }

    fun plot(id: DistrictId): DistrictPlot = plots.first { it.id == id }
}

private const val SITE_HEIGHT = 0.52f
private const val SITE_X = 0.18f

object SceneGeometry {
    /** A building's picture reaches this many pad radii above and below the middle of its pad. */
    const val RISE = 1.30f
    const val DROP = 0.80f

    /** The smallest thing a finger can hit reliably. */
    const val MIN_TOUCH_RADIUS = 24f

    private const val WIDE_ASPECT = 1.15f
    private const val SKY_TALL = 0.19f
    private const val SKY_WIDE = 0.23f
    private const val MARGIN = 10f
    private const val GAP = 8f
    private const val SIGN_HEIGHT = 22f
    private const val SIGN_INSET = 12f
    private const val PAD_SPACING = 2.2f
    private const val MAX_PAD_RADIUS = 74f
    private const val MAX_PAD_ROWS = 2

    private val tallRows: Map<BodyId, List<List<DistrictId>>> =
        mapOf(
            BodyId.EARTH to
                listOf(
                    listOf(DistrictId.EARTH_POWER_RIDGE),
                    listOf(DistrictId.EARTH_SPACEPORT),
                    listOf(DistrictId.EARTH_FOUNDRY_ROW),
                    listOf(DistrictId.EARTH_QUARRY)
                ),
            BodyId.MOON to
                listOf(
                    listOf(DistrictId.MOON_BRIGHT_RIDGE),
                    listOf(DistrictId.MOON_WORKS),
                    listOf(DistrictId.MOON_MARE)
                )
        )

    private val wideRows: Map<BodyId, List<List<DistrictId>>> =
        mapOf(
            BodyId.EARTH to
                listOf(
                    listOf(DistrictId.EARTH_POWER_RIDGE, DistrictId.EARTH_SPACEPORT),
                    listOf(DistrictId.EARTH_QUARRY, DistrictId.EARTH_FOUNDRY_ROW)
                ),
            BodyId.MOON to
                listOf(
                    listOf(DistrictId.MOON_BRIGHT_RIDGE, DistrictId.MOON_WORKS),
                    listOf(DistrictId.MOON_MARE)
                )
        )

    fun layout(
        bodyId: BodyId,
        size: Size
    ): SceneLayout {
        val wide = size.width > size.height * WIDE_ASPECT
        val rows = (if (wide) wideRows else tallRows).getValue(bodyId)
        val horizon = size.height * if (wide) SKY_WIDE else SKY_TALL
        val land = Rect(MARGIN, horizon + GAP, size.width - MARGIN, size.height - MARGIN)
        val bounds = rows.flatMapIndexed { index, row -> rowBounds(row, index, rows.size, land) }
        // One size for all pads, so a building looks the same wherever it stands.
        val radius = bounds.minOf { (id, area) -> bestRadius(Districts.def(id).padCount, area) }
        val centers = arrayOfNulls<Offset>(Districts.padCount(bodyId))
        val plots =
            bounds.map { (id, area) ->
                val pads = Districts.padIndices(id)
                placePads(pads.size, area, radius).forEachIndexed { nth, center -> centers[pads[nth]] = center }
                DistrictPlot(id, area, pads, Offset(area.left + SIGN_INSET, area.top + SIGN_HEIGHT / 2f))
            }
        return SceneLayout(size, horizon, plots, centers.map { checkNotNull(it) }, radius)
    }

    private fun rowBounds(
        row: List<DistrictId>,
        index: Int,
        rowCount: Int,
        land: Rect
    ): List<Pair<DistrictId, Rect>> {
        val height = (land.height - GAP * (rowCount - 1)) / rowCount
        val top = land.top + index * (height + GAP)
        val usable = land.width - GAP * (row.size - 1)
        val pads = row.sumOf { Districts.def(it).padCount }
        var left = land.left
        return row.map { id ->
            val width = usable * Districts.def(id).padCount / pads
            val area = Rect(left, top, left + width, top + height)
            left += width + GAP
            id to area
        }
    }

    private fun radiusFor(
        pads: Int,
        rows: Int,
        area: Rect
    ): Float {
        val perRow = (pads + rows - 1) / rows
        val byWidth = area.width / (perRow * PAD_SPACING)
        val byHeight = (area.height - SIGN_HEIGHT) / (rows * (RISE + DROP))
        return min(min(byWidth, byHeight), MAX_PAD_RADIUS).coerceAtLeast(1f)
    }

    private fun bestRadius(
        pads: Int,
        area: Rect
    ): Float = (1..MAX_PAD_ROWS).maxOf { radiusFor(pads, it, area) }

    private fun placePads(
        pads: Int,
        area: Rect,
        radius: Float
    ): List<Offset> {
        val rows = (1..MAX_PAD_ROWS).first { radiusFor(pads, it, area) >= radius }
        val perRow = (pads + rows - 1) / rows
        val rowHeight = radius * (RISE + DROP)
        val spare = area.height - SIGN_HEIGHT - rowHeight * rows
        val firstTop = area.top + SIGN_HEIGHT + spare / 2f
        return List(pads) { nth ->
            val row = nth / perRow
            val inThisRow = min(perRow, pads - row * perRow)
            val step = area.width / inThisRow
            val x = area.left + step * (nth % perRow + 0.5f)
            // Every other pad sits a little lower where there is room, so a row doesn't look like a shelf.
            val stagger = if (rows == 1 && nth % 2 == 1) spare / 4f else 0f
            Offset(x, firstTop + rowHeight * row + radius * RISE + stagger)
        }
    }

    /** The pad under [point], both in scene dp. [scale] keeps small pads easy to hit while zoomed out. */
    fun padAt(
        layout: SceneLayout,
        point: Offset,
        scale: Float
    ): Int? {
        val reach = maxOf(layout.padRadius, MIN_TOUCH_RADIUS / scale)
        return layout.padCenters.indices
            .filter { (layout.padCenters[it] - point).getDistance() <= reach }
            .minByOrNull { (layout.padCenters[it] - point).getDistance() }
    }

    fun districtAt(
        layout: SceneLayout,
        point: Offset
    ): DistrictId? = layout.plots.lastOrNull { it.bounds.contains(point) }?.id
}

/** What part of the scene is on screen. A scene point p is drawn at `p * scale + offset`, all in dp. */
data class SceneCamera(
    val scale: Float = 1f,
    val offset: Offset = Offset.Zero
) {
    fun toScene(screen: Offset): Offset = (screen - offset) / scale

    fun toScreen(scene: Offset): Offset = scene * scale + offset

    val isZoomedIn: Boolean
        get() = scale > ZOOMED_IN

    companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 4f
        private const val ZOOMED_IN = 1.05f
        private const val FOCUS_FILL = 0.94f
        private const val MAX_FOCUS_SCALE = 2.6f

        /**
         * Keeps the scene over the whole [visible] part of the window, so its edge never shows. The rest of the window
         * is covered by a panel.
         */
        fun clamp(
            camera: SceneCamera,
            scene: Size,
            visible: Size
        ): SceneCamera {
            val scale = camera.scale.coerceIn(MIN_SCALE, MAX_SCALE)
            val minX = min(visible.width - scene.width * scale, 0f)
            val minY = min(visible.height - scene.height * scale, 0f)
            return SceneCamera(
                scale,
                Offset(camera.offset.x.coerceIn(minX, 0f), camera.offset.y.coerceIn(minY, 0f))
            )
        }

        /**
         * Fills the visible part of the window with [target]. The strip of [topInset] at the top stays free for the goal
         * and the way back, so that they don't cover the district's sign.
         */
        fun focusOn(
            target: Rect,
            scene: Size,
            visible: Size,
            topInset: Float = 0f
        ): SceneCamera {
            val room = visible.height - topInset
            val fit = min(visible.width / target.width, room / target.height) * FOCUS_FILL
            val scale = fit.coerceIn(MIN_SCALE, MAX_FOCUS_SCALE)
            val middle = Offset(visible.width / 2f, topInset + room / 2f)
            return clamp(SceneCamera(scale, middle - target.center * scale), scene, visible)
        }

        /** Zooms while whatever is under [pivot] stays there. */
        fun zoom(
            camera: SceneCamera,
            factor: Float,
            pivot: Offset,
            scene: Size,
            visible: Size
        ): SceneCamera {
            val scale = (camera.scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
            return clamp(SceneCamera(scale, pivot - camera.toScene(pivot) * scale), scene, visible)
        }
    }
}
