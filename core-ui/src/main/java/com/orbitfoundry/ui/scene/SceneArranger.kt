package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Finds a place for every district around the common silo. It tries a few arrangements and takes the one with the largest
 * buildings. All measures ending in "in radii" grow with the buildings.
 */
internal object SceneArranger {
    /** How flat the ground looks: a square on it is this much lower than it is wide. */
    const val GROUND_SLOPE = 0.62f

    /** The side of the silo's picture in radii, and the strip above it for the Landing Pad. */
    private const val SILO = 3.2f
    private const val LANDING = 1.6f
    private const val SILO_AIR = 0.2f

    /** The strip for a main belt in radii. */
    private const val BAND = 0.75f

    /** The top of a building's picture is mostly air, so this much of it in radii may lie beside the district's sign. */
    private const val AIR_ABOVE = 0.22f

    /** The part of a district's spare height that goes from above the buildings to below them. */
    private const val LIFTED_SPARE = 0.35f

    /** The column that the silo and the belts beside it need in radii. */
    private const val SILO_COLUMN = 3.8f

    /** Two main belts have to be this far apart for the silo's openings to lie between them, in radii. */
    private const val BELT_DISTANCE = 1.6f

    /** The way out of an opening before a belt turns, in radii. */
    private const val SHORT_WAY = 0.32f

    /** The farthest a belt runs slantwise from an opening, in radii. */
    private const val LONGEST_SLANT = 2.4f

    private const val WIDE_ASPECT = 1.15f
    private const val SKY_TALL = 0.19f
    private const val SKY_WIDE = 0.23f
    private const val MARGIN = 10f
    private const val GAP = 8f
    private const val SIGN_HEIGHT = 22f
    private const val SIGN_INSET = 12f
    private const val PAD_SPACING = 2.2f
    private const val MAX_PAD_RADIUS = 74f
    private const val ROW_HEIGHT = SceneGeometry.RISE + SceneGeometry.DROP

    /** Just inside the silo's openings, in shares of its picture. Those on the right mirror these. */
    private val backOpening = Offset(0.200f, 0.539f)
    private val frontOpening = Offset(0.235f, 0.823f)

    /** From left to right. */
    private class Neighbors(
        val behind: List<DistrictId>,
        val inFront: List<DistrictId>
    )

    private val neighbors: Map<BodyId, Neighbors> =
        mapOf(
            BodyId.EARTH to
                Neighbors(
                    listOf(DistrictId.EARTH_POWER_RIDGE, DistrictId.EARTH_SPACEPORT),
                    listOf(DistrictId.EARTH_QUARRY, DistrictId.EARTH_FOUNDRY_ROW)
                ),
            BodyId.MOON to
                Neighbors(
                    listOf(DistrictId.MOON_BRIGHT_RIDGE, DistrictId.MOON_WORKS),
                    listOf(DistrictId.MOON_MARE)
                ),
            BodyId.MARS to
                Neighbors(
                    listOf(DistrictId.MARS_WINDY_RIM, DistrictId.MARS_PORT),
                    listOf(DistrictId.MARS_DUNES, DistrictId.MARS_CANYON)
                ),
            BodyId.BELT to
                Neighbors(
                    listOf(DistrictId.BELT_DOCK, DistrictId.BELT_FAR_ROCKS),
                    listOf(DistrictId.BELT_NEAR_ROCKS, DistrictId.BELT_WORKS)
                ),
            BodyId.EUROPA to
                Neighbors(
                    listOf(DistrictId.EUROPA_RIFT, DistrictId.EUROPA_HARBOR),
                    listOf(DistrictId.EUROPA_ICE_FIELD, DistrictId.EUROPA_RIDGE)
                )
        )

    /** A district's land before its pads are placed. */
    private class Site(
        val id: DistrictId,
        val bounds: Rect,
        val isBehind: Boolean,
        val isRight: Boolean,
        /** For a district behind another one: the lane at the edge that leads past it. */
        val lane: Float? = null,
        val padRows: Int = 1,
        val signEndsHere: Boolean = isRight
    )

    private class Arrangement(
        val radius: Float,
        val place: (Float) -> Pair<Rect, List<Site>>
    )

    fun arrange(
        bodyId: BodyId,
        size: Size
    ): SceneLayout {
        val horizon = size.height * if (size.width > size.height * WIDE_ASPECT) SKY_WIDE else SKY_TALL
        val land = Rect(MARGIN, horizon + GAP, size.width - MARGIN, size.height - MARGIN)
        val around = neighbors.getValue(bodyId)
        val options = mutableListOf(stacked(around, land), acrossRows(around, land))
        if (around.behind.size == around.inFront.size) {
            options += besideSilo(around, land, padRows = 1)
            options += besideSilo(around, land, padRows = 2)
        }
        val best = options.maxBy { it.radius }
        val radius = best.radius.coerceIn(1f, MAX_PAD_RADIUS)
        val (silo, sites) = best.place(radius)
        val centers = arrayOfNulls<Offset>(Districts.padCount(bodyId))
        val plots =
            sites.map { site ->
                val pads = Districts.padIndices(site.id)
                val (spots, beltY) = placePads(site, pads.size, radius)
                spots.forEachIndexed { nth, center -> centers[pads[nth]] = center }
                val area = site.bounds
                val signX = if (site.signEndsHere) area.right - SIGN_INSET else area.left + SIGN_INSET
                DistrictPlot(
                    id = site.id,
                    bounds = area,
                    padIndices = pads,
                    sign = Offset(signX, area.top + SIGN_HEIGHT / 2f),
                    signEndsHere = site.signEndsHere,
                    connector = connector(site, silo, beltY, radius)
                )
            }
        return SceneLayout(size, horizon, plots, centers.map { checkNotNull(it) }, radius, silo)
    }

    private fun padsOf(id: DistrictId): Int = Districts.def(id).padCount

    private fun columns(
        id: DistrictId,
        padRows: Int
    ): Int = (padsOf(id) + padRows - 1) / padRows

    private fun siloAt(
        x: Float,
        top: Float,
        radius: Float
    ): Rect {
        val side = SILO * radius
        return Rect(Offset(x - side / 2f, top - SILO_AIR * radius), Size(side, side))
    }

    /** One below the other, for tall windows. The belts of the outer districts run past the inner ones at the edge. */
    private fun stacked(
        around: Neighbors,
        land: Rect
    ): Arrangement {
        val behind = around.behind
        val inFront = around.inFront.reversed()
        val count = behind.size + inFront.size
        val most = (behind + inFront).maxOf { padsOf(it) }
        val byWidth = land.width / (most * PAD_SPACING + BAND)
        val byHeight =
            (land.height - count * (SIGN_HEIGHT + GAP)) / (count * (ROW_HEIGHT + BAND) + SILO - SILO_AIR + LANDING)
        return Arrangement(min(byWidth, byHeight)) { radius ->
            val siloHeight = (SILO - SILO_AIR + LANDING) * radius
            val height = (land.height - siloHeight - count * GAP) / count
            val lane = BAND * radius
            var top = land.top
            val sites = mutableListOf<Site>()
            behind.forEachIndexed { nth, id ->
                val isOuter = nth < behind.lastIndex
                val left = if (isOuter) land.left else land.left + lane
                val edge = (land.left + lane / 2f).takeIf { isOuter }
                val area = Rect(left, top, land.right, top + height)
                sites += Site(id, area, isBehind = true, isRight = !isOuter, lane = edge, signEndsHere = false)
                top += height + GAP
            }
            val silo = siloAt(land.center.x, top + LANDING * radius, radius)
            top += siloHeight
            inFront.forEachIndexed { nth, id ->
                val isOuter = nth > 0
                val right = if (isOuter || inFront.size == 1) land.right else land.right - lane
                val edge = (land.right - lane / 2f).takeIf { isOuter }
                val area = Rect(land.left, top, right, top + height)
                sites += Site(id, area, isBehind = false, isRight = isOuter, lane = edge, signEndsHere = !isOuter)
                top += height + GAP
            }
            silo to sites
        }
    }

    /** Side by side in two rows with the silo between them, for wide windows. */
    private fun acrossRows(
        around: Neighbors,
        land: Rect
    ): Arrangement {
        val rows = listOf(around.behind, around.inFront)
        val byWidth =
            rows.minOf { row -> (land.width - GAP * (row.size - 1)) / (row.sumOf { padsOf(it) } * PAD_SPACING) }
        val byHeight =
            (land.height - 2f * (SIGN_HEIGHT + GAP)) / (2f * (ROW_HEIGHT + BAND) + SILO - SILO_AIR + LANDING)
        return Arrangement(min(byWidth, byHeight)) { radius ->
            val siloHeight = (SILO - SILO_AIR + LANDING) * radius
            val needed = SIGN_HEIGHT + (ROW_HEIGHT + BAND) * radius
            val spare = (land.height - 2f * (needed + GAP) - siloHeight).coerceAtLeast(0f)
            // What is left over goes to the rows and to the silo.
            val quarter = spare * 0.25f
            val height = needed + quarter
            val sites =
                rowOf(around.behind, land.copy(bottom = land.top + height), isBehind = true) +
                    rowOf(around.inFront, land.copy(top = land.bottom - height), isBehind = false)
            siloAt(land.center.x, land.top + height + GAP + quarter + LANDING * radius, radius) to sites
        }
    }

    private fun rowOf(
        row: List<DistrictId>,
        area: Rect,
        isBehind: Boolean
    ): List<Site> {
        val usable = area.width - GAP * (row.size - 1)
        val pads = row.sumOf { padsOf(it) }
        var left = area.left
        return row.mapIndexed { nth, id ->
            val width = usable * padsOf(id) / pads
            val bounds = Rect(left, area.top, left + width, area.bottom)
            left += width + GAP
            Site(id, bounds, isBehind, isRight = nth > 0)
        }
    }

    /** Two districts on each side of the silo, for low windows and for those that are nearly square. */
    private fun besideSilo(
        around: Neighbors,
        land: Rect,
        padRows: Int
    ): Arrangement {
        fun widest(side: Int) = max(columns(around.behind[side], padRows), columns(around.inFront[side], padRows))
        val left = widest(0)
        val right = widest(1)
        val byWidth = (land.width - 2f * GAP) / ((left + right) * PAD_SPACING + SILO_COLUMN)
        val rows = 2f * ROW_HEIGHT * padRows
        val byHeight = (land.height - GAP - 2f * SIGN_HEIGHT) / (rows + 2f * BAND)
        val byBelts = (land.height - SIGN_HEIGHT) / (rows + BAND + BELT_DISTANCE)
        val limit = if (padRows == 1) min(byHeight, byBelts) else byHeight
        return Arrangement(min(byWidth, limit)) { radius ->
            val column = SILO_COLUMN * radius
            val sides = land.width - 2f * GAP - column
            val leftEnd = land.left + sides * left / (left + right)
            val rightStart = leftEnd + column + 2f * GAP
            val height = (land.height - GAP) / 2f
            val sites =
                listOf(around.behind, around.inFront).flatMapIndexed { row, ids ->
                    val top = land.top + row * (height + GAP)
                    ids.mapIndexed { nth, id ->
                        val from = if (nth == 0) land.left else rightStart
                        val to = if (nth == 0) leftEnd else land.right
                        Site(id, Rect(from, top, to, top + height), row == 0, nth > 0, padRows = padRows)
                    }
                }
            val middle = land.center.y + if (padRows == 1) SIGN_HEIGHT / 2f else 0f
            val openings = (backOpening.y + frontOpening.y) / 2f
            val top = middle - (openings * SILO - SILO_AIR) * radius
            siloAt(leftEnd + GAP + column / 2f, top, radius) to sites
        }
    }

    /** The middle of each pad, and the height of the main belt. */
    private fun placePads(
        site: Site,
        pads: Int,
        radius: Float
    ): Pair<List<Offset>, Float> {
        val area = site.bounds
        val perRow = (pads + site.padRows - 1) / site.padRows
        val rowHeight = radius * ROW_HEIGHT
        val band = radius * BAND
        val spare = area.height - SIGN_HEIGHT - rowHeight * site.padRows - band
        val top = area.top + SIGN_HEIGHT + spare / 2f
        // A row with its belt below it moves up, which leaves more room for the belt and its sorters.
        val lift = if (site.isBehind && site.padRows == 1) AIR_ABOVE * radius + spare * LIFTED_SPARE else 0f
        // One row stands on the far side of its belt, so the belt is next to the silo. Two rows share the one between.
        val rowsBefore = if (site.padRows > 1 || site.isBehind) 1 else 0
        // Rows share their columns, so that their belts meet the main belt at the same spots.
        val step = area.width / perRow
        val spots =
            List(pads) { nth ->
                val row = nth / perRow
                val x = area.left + step * (nth % perRow + 0.5f)
                val belt = if (row >= rowsBefore) band else 0f
                Offset(x, top + rowHeight * row + belt + radius * SceneGeometry.RISE - lift)
            }
        return spots to top + rowHeight * rowsBefore + band / 2f
    }

    private fun connector(
        site: Site,
        silo: Rect,
        beltY: Float,
        radius: Float
    ): List<Offset> {
        val share = if (site.isBehind) backOpening else frontOpening
        val side = if (site.isRight) 1f else -1f
        val opening = Offset(silo.center.x + side * (0.5f - share.x) * silo.width, silo.top + share.y * silo.height)
        val depth = beltY - opening.y
        if (site.lane == null && abs(depth) <= LONGEST_SLANT * radius && silo.isClearOf(site.bounds)) {
            return listOf(opening, Offset(opening.x + side * abs(depth) / GROUND_SLOPE, beltY))
        }
        val way = SHORT_WAY * radius
        val down = if (depth < 0f) -way else way
        val turn = opening + Offset(side * way, down * GROUND_SLOPE)
        return if (site.lane == null) {
            listOf(opening, turn, Offset(turn.x, beltY))
        } else {
            listOf(opening, turn, Offset(site.lane, turn.y), Offset(site.lane, beltY))
        }
    }

    /** Whether the silo lies wholly above or below a district, so that a belt between them meets no building. */
    private fun Rect.isClearOf(area: Rect): Boolean =
        area.bottom <= center.y || area.top >= center.y && area.left < right
}
