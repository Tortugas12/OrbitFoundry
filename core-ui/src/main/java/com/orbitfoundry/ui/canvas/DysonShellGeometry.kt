package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** One plate of the Dyson Sphere: four corners on a sphere of radius 1, seen from the front. */
data class DysonPanel(val corners: List<Offset>)

object DysonShellGeometry {
    private const val BANDS = 10
    private const val HALF_TURN = PI

    /** Exactly [total] plates, ordered from the equator outwards, so the shell closes over the poles last. */
    fun panels(total: Int): List<DysonPanel> {
        if (total <= 0) return emptyList()
        val bandOrder = (0 until BANDS).sortedBy { kotlin.math.abs(it - (BANDS - 1) / 2.0) }
        val counts = panelsPerBand(total)
        return bandOrder.flatMap { band -> bandPanels(band, counts[band]) }
    }

    /** Wide bands get more plates than polar ones; the remainder goes to the middle so the sum is exact. */
    private fun panelsPerBand(total: Int): IntArray {
        val weights = DoubleArray(BANDS) { band -> cos(latitude(band + 0.5)) }
        val sum = weights.sum()
        val counts = IntArray(BANDS) { band -> (total * weights[band] / sum).roundToInt() }
        var difference = total - counts.sum()
        var band = BANDS / 2
        while (difference != 0) {
            val step = if (difference > 0) 1 else -1
            if (counts[band] + step >= 0) {
                counts[band] = max(0, counts[band] + step)
                difference -= step
            }
            band = (band + 1) % BANDS
        }
        return counts
    }

    private fun bandPanels(
        band: Int,
        count: Int
    ): List<DysonPanel> {
        val low = latitude(band.toDouble())
        val high = latitude(band + 1.0)
        return List(count) { idx ->
            val west = HALF_TURN * idx / count - HALF_TURN / 2.0
            val east = HALF_TURN * (idx + 1) / count - HALF_TURN / 2.0
            DysonPanel(listOf(project(low, west), project(low, east), project(high, east), project(high, west)))
        }
    }

    private fun latitude(band: Double): Double = HALF_TURN * band / BANDS - HALF_TURN / 2.0

    private fun project(
        latitude: Double,
        longitude: Double
    ): Offset = Offset((cos(latitude) * sin(longitude)).toFloat(), -sin(latitude).toFloat())
}
