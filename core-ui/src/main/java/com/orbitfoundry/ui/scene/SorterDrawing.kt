package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import com.orbitfoundry.ui.scene.SceneArranger.GROUND_SLOPE
import kotlin.math.abs

/** The size of a sorter's picture and how far its middle is above the spot where the belts meet, in pad radii. */
private const val SORTER = 2.1f
private const val SORTER_RISE = 0.276f

/** Belts lead into the dark, which hides all but this share of the light at the far end. */
private const val DARKNESS = 0.92f

/** The hoods at the sides, from the middle of the sorter, and the shadow they throw on the belt. */
private const val HOOD = 0.9f
private const val SHADOW = 0.16f
private const val SHADOW_DARKNESS = 0.6f

/** A belt runs into an opening if at least this share of its direction points there. */
private const val STRAIGHT = 0.7f

/** The opening in the front, in shares of the picture. */
private val opening =
    listOf(
        Offset(0.373f, 0.769f),
        Offset(0.373f, 0.62f),
        Offset(0.383f, 0.598f),
        Offset(0.405f, 0.592f),
        Offset(0.595f, 0.592f),
        Offset(0.617f, 0.598f),
        Offset(0.627f, 0.62f),
        Offset(0.627f, 0.769f)
    )

/** A sorter with the belt and the goods that can be seen in its front, and its shadow on the belts beside it. */
internal fun DrawScope.drawSorter(
    tools: SceneTools,
    art: SceneArt,
    lines: List<BeltLine>,
    sorter: BeltSorter
) {
    val radius = tools.plan.radius
    val side = SORTER * radius
    val middle = sorter.center - Offset(0f, SORTER_RISE * radius)
    val belts = lines.filter { sorter in it.sorters }
    for (way in listOf(-1f, 1f)) if (belts.any { it.leadsTo(sorter, way * radius) }) drawShadow(sorter, way, radius)
    drawPicture(if (sorter.isOpenInFront) art.sorter else art.closedSorter, middle, Size(side, side))
    if (!sorter.isOpenInFront) return
    val corner = middle - Offset(side / 2f, side / 2f)
    val gate = Path()
    opening.map { corner + it * side }.forEachIndexed { nth, spot ->
        if (nth == 0) gate.moveTo(spot.x, spot.y) else gate.lineTo(spot.x, spot.y)
    }
    gate.close()
    val bounds = gate.getBounds()
    clipPath(gate) { drawBeltInside(tools, art, belts) }
    val open = Path()
    open.addPath(gate)
    open.addRect(Rect(bounds.left - radius, bounds.bottom, bounds.right + radius, bounds.bottom + radius))
    clipPath(open) { drawGoodsInside(tools.traffic, sorter, art, radius) }
    val shade = listOf(Color.Black.copy(alpha = DARKNESS), Color.Transparent)
    clipPath(gate) { drawRect(Brush.verticalGradient(shade, bounds.top, bounds.bottom), bounds.topLeft, bounds.size) }
}

/** Whether the main belt goes on from the sorter as far as [away] to the side. */
private fun BeltLine.leadsTo(
    sorter: BeltSorter,
    away: Float
): Boolean {
    val x = sorter.center.x + away
    return belts.flatMap { it.parts }.any {
        abs(it.direction.x) > STRAIGHT &&
            abs(it.from.onScreen().y - sorter.center.y) < 1f &&
            x in minOf(it.from.x, it.to.x)..maxOf(it.from.x, it.to.x)
    }
}

/** Shows that the belt goes under the hood. */
private fun DrawScope.drawShadow(
    sorter: BeltSorter,
    way: Float,
    radius: Float
) {
    val near = sorter.center.x + HOOD * radius * way
    val far = near + SHADOW * radius * way
    val height = BELT_WIDTH * radius * GROUND_SLOPE
    val shade = listOf(Color.Black.copy(alpha = SHADOW_DARKNESS), Color.Transparent)
    drawRect(
        brush = Brush.horizontalGradient(shade, near, far),
        topLeft = Offset(minOf(near, far), sorter.center.y - height / 2f),
        size = Size(SHADOW * radius, height)
    )
}

/** The belt goes on through the opening. */
private fun DrawScope.drawBeltInside(
    tools: SceneTools,
    art: SceneArt,
    lines: List<BeltLine>
) = withTransform({ scale(1f, GROUND_SLOPE, Offset.Zero) }) {
    for (line in lines) {
        for (part in line.belts.flatMap { it.parts }.filter { abs(it.direction.y) > STRAIGHT }) {
            drawPart(part, art, tools.traffic.moved(line.number), BELT_WIDTH * tools.plan.radius)
        }
    }
}

/** Goods on their way in or out. The dark at the far end hides where they turn. */
private fun DrawScope.drawGoodsInside(
    traffic: BeltTraffic,
    sorter: BeltSorter,
    art: SceneArt,
    radius: Float
) {
    // Goods on the main belt never get further down than this, and those on the branch never further to the side.
    val aside = BeltPlan.LANE * radius + 1f
    val near =
        traffic.items.filter {
            val away = it.spot - sorter.center
            abs(away.x) < aside && away.y > aside && away.y < radius
        }
    for (item in near.sortedBy { it.spot.y }) drawItem(item, art, radius, alpha = 1f)
}
