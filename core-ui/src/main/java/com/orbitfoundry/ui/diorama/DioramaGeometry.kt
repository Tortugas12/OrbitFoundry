package com.orbitfoundry.ui.diorama

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.hypot
import kotlin.math.min

enum class BuildingTier(val tierNumber: Int) {
    TIER_1(1),
    TIER_2(2),
    TIER_3(3);

    companion object {
        private const val TIER_1_MAX_LEVEL = 3
        private const val TIER_2_MAX_LEVEL = 7

        fun forLevel(level: Int): BuildingTier =
            when {
                level <= TIER_1_MAX_LEVEL -> TIER_1
                level <= TIER_2_MAX_LEVEL -> TIER_2
                else -> TIER_3
            }
    }
}

data class DioramaAnchor(
    val u: Float,
    val v: Float
)

data class DioramaLayout(
    val size: Size,
    val horizonTopY: Float,
    val planetArcCenter: Offset,
    val planetArcRadius: Float,
    val slotCenters: List<Offset>,
    val slotRadius: Float,
    val roadSegments: List<Pair<Offset, Offset>>
)

/** Runs [block] with one unit equal to one dp, so fixed sizes look the same on every screen density. */
fun DrawScope.drawInDp(block: DrawScope.() -> Unit) {
    val pixelSize = size
    scale(scale = density, pivot = Offset.Zero) {
        drawContext.size = pixelSize / density
        block()
        drawContext.size = pixelSize
    }
}

fun Offset.toDp(density: Float): Offset = this / density

/**
 * Single source of truth for curved planetary surface diorama coordinates and building hitboxes.
 * Keeps touch, mouse hover, and right-click pixel-accurate across Compact, Medium, and Expanded viewports.
 * Sizes are in dp, so buildings and touch targets are equally large on every screen density. Draw with [drawInDp]
 * and convert pointer positions with [toDp].
 */
object DioramaGeometry {
    private const val HORIZON_TOP_FRACTION = 0.36f
    private const val PLANET_RADIUS_WIDTH_SCALE = 1.45f
    private const val PLANET_RADIUS_MIN_SCALE = 1.15f
    private const val SLOT_RADIUS_RATIO = 0.072f
    private const val MIN_SLOT_RADIUS = 14f
    private const val MAX_SLOT_RADIUS = 44f
    private const val MIN_CENTER_SPACING_MULTIPLIER = 2.15f
    private const val HIT_SLOP_MULTIPLIER = 1.22f

    /**
     * Normalized (u, v) anchors distributed across the curved planetary surface campus. Consecutive slots stand near
     * each other and the last ones lead back to the first, because neighbors in the ring can share a link.
     * Supports up to 18 slots (Earth max with Orbital Head Start + Expanded Ring Frames).
     */
    private val campusAnchors: List<DioramaAnchor> =
        listOf(
            // Core 8 campus pads matching reference renders (extractor, smelter, fabricator, power, pad, silos, etc.)
            DioramaAnchor(0.24f, 0.78f),
            DioramaAnchor(0.20f, 0.56f),
            DioramaAnchor(0.42f, 0.50f),
            DioramaAnchor(0.50f, 0.67f),
            DioramaAnchor(0.76f, 0.52f),
            DioramaAnchor(0.78f, 0.73f),
            DioramaAnchor(0.62f, 0.84f),
            DioramaAnchor(0.36f, 0.86f),
            // Expanded slots 9..18 along outer campus terraces
            DioramaAnchor(0.18f, 0.88f),
            DioramaAnchor(0.14f, 0.69f),
            DioramaAnchor(0.30f, 0.66f),
            DioramaAnchor(0.33f, 0.44f),
            DioramaAnchor(0.58f, 0.53f),
            DioramaAnchor(0.66f, 0.44f),
            DioramaAnchor(0.86f, 0.63f),
            DioramaAnchor(0.84f, 0.84f),
            DioramaAnchor(0.66f, 0.66f),
            DioramaAnchor(0.48f, 0.81f)
        )

    private val roadPairs: List<Pair<Int, Int>> =
        listOf(
            0 to 1,
            1 to 2,
            2 to 4,
            4 to 5,
            5 to 6,
            6 to 7,
            7 to 0
        )

    fun computeLayout(
        size: Size,
        slotCount: Int
    ): DioramaLayout {
        val safeCount = slotCount.coerceIn(0, campusAnchors.size)
        val width = size.width.coerceAtLeast(1f)
        val height = size.height.coerceAtLeast(1f)
        val horizonTopY = height * HORIZON_TOP_FRACTION
        val arcRadius = maxOf(width * PLANET_RADIUS_WIDTH_SCALE, min(width, height) * PLANET_RADIUS_MIN_SCALE)
        val arcCenter = Offset(width * 0.5f, horizonTopY + arcRadius)
        val minDim = min(width, height)

        val centers =
            List(safeCount) { idx ->
                val anchor = campusAnchors[idx]
                Offset(anchor.u * width, anchor.v * height)
            }
        val baseRadius = (minDim * SLOT_RADIUS_RATIO).coerceIn(MIN_SLOT_RADIUS, MAX_SLOT_RADIUS)
        val slotRadius = clampRadiusForSpacing(baseRadius, centers)
        val roads =
            roadPairs.mapNotNull { (a, b) ->
                if (a < centers.size && b < centers.size) centers[a] to centers[b] else null
            }

        return DioramaLayout(
            size = size,
            horizonTopY = horizonTopY,
            planetArcCenter = arcCenter,
            planetArcRadius = arcRadius,
            slotCenters = centers,
            slotRadius = slotRadius,
            roadSegments = roads
        )
    }

    private fun clampRadiusForSpacing(
        baseRadius: Float,
        centers: List<Offset>
    ): Float {
        if (centers.size < 2) return baseRadius
        var minDist = Float.MAX_VALUE
        for (i in centers.indices) {
            for (j in i + 1 until centers.size) {
                val dist = hypot(centers[j].x - centers[i].x, centers[j].y - centers[i].y)
                if (dist > 0f && dist < minDist) {
                    minDist = dist
                }
            }
        }
        val maxNonOverlapping = minDist / MIN_CENTER_SPACING_MULTIPLIER
        return min(baseRadius, maxNonOverlapping).coerceAtLeast(MIN_SLOT_RADIUS)
    }

    fun hitTestSlot(
        layout: DioramaLayout,
        pointer: Offset
    ): Int? {
        val hitRadius = layout.slotRadius * HIT_SLOP_MULTIPLIER
        var bestIdx: Int? = null
        var bestDist = Float.MAX_VALUE
        for (idx in layout.slotCenters.indices) {
            val center = layout.slotCenters[idx]
            val dist = hypot(pointer.x - center.x, pointer.y - center.y)
            if (dist <= hitRadius && dist < bestDist) {
                bestDist = dist
                bestIdx = idx
            }
        }
        return bestIdx
    }
}
