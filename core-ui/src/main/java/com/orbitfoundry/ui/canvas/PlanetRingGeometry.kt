package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

data class PlanetRingLayout(
    val center: Offset,
    val planetRadius: Float,
    val ringRadius: Float,
    val slotRadius: Float,
    val slotCenters: List<Offset>
)

object PlanetRingGeometry {
    private const val FULL_TURN = 2.0 * PI
    private const val START_ANGLE = -PI / 2.0
    private const val RING_RATIO = 0.36f
    private const val PLANET_RATIO = 0.16f
    private const val SLOT_RATIO = 0.068f
    private const val MIN_SLOT_RADIUS = 16f
    private const val MAX_SLOT_RADIUS = 38f
    private const val HIT_PADDING = 1.45f

    fun computeLayout(
        size: Size,
        slotCount: Int
    ): PlanetRingLayout {
        val minDim = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        val ringRadius = minDim * RING_RATIO
        val planetRadius = minDim * PLANET_RATIO
        val slotRadius = (minDim * SLOT_RATIO).coerceIn(MIN_SLOT_RADIUS, MAX_SLOT_RADIUS)
        val safeCount = slotCount.coerceAtLeast(1)
        val slotCenters =
            List(safeCount) { idx ->
                val angle = START_ANGLE + (FULL_TURN * idx / safeCount)
                Offset(
                    x = center.x + (cos(angle) * ringRadius).toFloat(),
                    y = center.y + (sin(angle) * ringRadius).toFloat()
                )
            }
        return PlanetRingLayout(
            center = center,
            planetRadius = planetRadius,
            ringRadius = ringRadius,
            slotRadius = slotRadius,
            slotCenters = slotCenters
        )
    }

    fun hitTestSlot(
        layout: PlanetRingLayout,
        pointer: Offset
    ): Int? {
        val hitThreshold = layout.slotRadius * HIT_PADDING
        var closestIndex: Int? = null
        var closestDistance = hitThreshold
        for (idx in layout.slotCenters.indices) {
            val slotCenter = layout.slotCenters[idx]
            val dist = hypot(pointer.x - slotCenter.x, pointer.y - slotCenter.y)
            if (dist <= closestDistance) {
                closestDistance = dist
                closestIndex = idx
            }
        }
        return closestIndex
    }
}
