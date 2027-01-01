package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.BodyId
import kotlin.math.min
import kotlin.math.sqrt

/** What part of the Solar System is on screen. [window] is in dp, and so is everything on screen. */
data class SkyCamera(
    val window: Size,
    /** The length of one unit of the map. */
    val unit: Float,
    /** The view keeps up with this world. Null stands for the Sun. */
    val anchor: BodyId? = null,
    /** From the anchor to the middle of the view, in units of the map. */
    val shift: Offset = Offset.Zero
) {
    /** The map is seen at a slant, so that it fills a wide window as well. */
    val tilt: Float = (window.height / window.width.coerceAtLeast(1f)).coerceIn(FLATTEST, 1f)

    private val whole = wholeUnit(window, tilt)

    /** Worlds grow more slowly than the room between them, so zooming in spreads them out. */
    val growth: Float = sqrt(unit / whole)

    val isWhole: Boolean = unit <= whole * ALMOST && shift.getDistance() < 0.01f

    fun middle(sec: Double): Offset = shift + (anchor?.let { SkyMap.place(it, sec) } ?: Offset.Zero)

    fun toScreen(
        place: Offset,
        sec: Double
    ): Offset {
        val way = (place - middle(sec)) * unit
        return Offset(window.width / 2f + way.x, window.height / 2f + way.y * tilt)
    }

    private fun toMap(
        point: Offset,
        sec: Double
    ): Offset {
        val x = (point.x - window.width / 2f) / unit
        val y = (point.y - window.height / 2f) / (unit * tilt)
        return middle(sec) + Offset(x, y)
    }

    fun pan(
        by: Offset,
        sec: Double
    ): SkyCamera = lookAt(middle(sec) - Offset(by.x / unit, by.y / (unit * tilt)), sec)

    /** Whatever is under [pivot] stays there. */
    fun zoom(
        factor: Float,
        pivot: Offset,
        sec: Double
    ): SkyCamera {
        val closer = copy(unit = (unit * factor).coerceIn(whole, whole * CLOSEST))
        return closer.lookAt(middle(sec) + toMap(pivot, sec) - closer.toMap(pivot, sec), sec)
    }

    /** Close up the view follows the nearest world, or that would soon be gone. */
    private fun lookAt(
        middle: Offset,
        sec: Double
    ): SkyCamera {
        val room = (SkyMap.edge * (1f - whole / unit)).coerceAtLeast(0f)
        val far = middle.getDistance()
        val target = if (far > room) middle * (room / far) else middle
        val nearest =
            BodyId.entries.minBy { (SkyMap.place(it, sec) - target).getDistance() }
                .takeIf { unit > whole * FOLLOWS_FROM }
        return copy(anchor = nearest, shift = target - (nearest?.let { SkyMap.place(it, sec) } ?: Offset.Zero))
    }

    companion object {
        private const val FLATTEST = 0.62f
        private const val CLOSEST = 14f
        private const val FOLLOWS_FROM = 1.6f
        private const val ALMOST = 1.01f
        private const val MARGIN = 1.10f

        /** A finger can tell Earth and the Moon apart from here on. */
        private const val READABLE = 150f

        private fun wholeUnit(
            window: Size,
            tilt: Float
        ): Float = (min(window.width, window.height / tilt) / 2f / (SkyMap.edge * MARGIN)).coerceAtLeast(1f)

        fun whole(window: Size): SkyCamera {
            val flat = SkyCamera(window, 1f)
            return flat.copy(unit = wholeUnit(window, flat.tilt))
        }

        /** The first look at the map. In a small window it starts near [here] instead of showing everything tiny. */
        fun startingAt(
            here: BodyId,
            window: Size,
            sec: Double
        ): SkyCamera {
            val all = whole(window)
            if (all.unit >= READABLE) return all
            val closer = all.copy(unit = READABLE)
            return closer.lookAt(SkyMap.place(here, sec), sec)
        }
    }
}
