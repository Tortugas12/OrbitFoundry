package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import kotlin.math.abs
import kotlin.math.min

/** One district's piece of land. */
data class DistrictPlot(
    val id: DistrictId,
    val bounds: Rect,
    val padIndices: List<Int>,
    /** Where the district's name and warning go, above the buildings. */
    val sign: Offset,
    /** The sign ends at [sign] instead of starting there. */
    val signEndsHere: Boolean,
    /** From one of the silo's openings to the district's main belt. */
    val connector: List<Offset>
) {
    /** The height at which the main belt runs from side to side. */
    val beltY: Float
        get() = connector.last().y
}

/** Where everything stands, in dp. The scene is exactly as large as the window, so there is never a gap beside it. */
data class SceneLayout(
    val size: Size,
    val horizonY: Float,
    /** From back to front, which is also the order to draw them in. */
    val plots: List<DistrictPlot>,
    val padCenters: List<Offset>,
    val padRadius: Float,
    /** The whole picture of the common silo. */
    val silo: Rect
) {
    /** The plots behind the silo, which have to be drawn before it. */
    val plotsBehindSilo: List<DistrictPlot>
        get() = plots.filter { it.bounds.center.y < silo.center.y }

    /** Where projects take shape: on the horizon, beside the goal at the top. */
    val site: Rect
        get() {
            val height = horizonY * SITE_HEIGHT
            val left = (size.width * SITE_X - height / 2f).coerceAtLeast(0f)
            return Rect(left, horizonY - height, left + height, horizonY)
        }

    /** Where cargo ships land while there is no Launch Pad. The crew's lander keeps its own spot. */
    val cargoSite: Rect
        get() {
            val side = horizonY * CARGO_SITE_HEIGHT
            val middle = size.width * CARGO_SITE_X
            return Rect(middle - side / 2f, horizonY - side, middle + side / 2f, horizonY)
        }

    /** Built-in Landing Pad beside the Common Silo for incoming cargo ships. */
    val landingPad: Rect
        get() {
            val side = padRadius * LANDING_PAD_SIZE
            val hasSidePlots = plots.any { it.bounds.right < silo.left }
            val center =
                if (hasSidePlots) {
                    val belowY = silo.bottom + padRadius * LANDING_PAD_BELOW
                    val y =
                        if (belowY + side / 2f <= size.height) {
                            belowY
                        } else {
                            (silo.top - padRadius * LANDING_PAD_ABOVE).coerceAtLeast(horizonY + side / 2f)
                        }
                    Offset(silo.center.x, y)
                } else {
                    val x = (silo.right + padRadius * LANDING_PAD_SIDE).coerceAtMost(size.width - side / 2f)
                    Offset(x, silo.center.y + silo.height * LANDING_PAD_DROP)
                }
            return Rect(center - Offset(side / 2f, side / 2f), Size(side, side))
        }

    fun plot(id: DistrictId): DistrictPlot = plots.first { it.id == id }
}

private const val SITE_HEIGHT = 0.52f
private const val SITE_X = 0.18f
private const val CARGO_SITE_HEIGHT = 0.46f
private const val CARGO_SITE_X = 0.72f
private const val LANDING_PAD_SIZE = 2.0f
private const val LANDING_PAD_SIDE = 1.25f
private const val LANDING_PAD_DROP = 0.08f
private const val LANDING_PAD_BELOW = 1.05f
private const val LANDING_PAD_ABOVE = 0.95f

object SceneGeometry {
    /** A building's picture reaches this many pad radii above and below the middle of its pad. */
    const val RISE = 1.30f
    const val DROP = 0.80f

    /** The smallest thing a finger can hit reliably. */
    const val MIN_TOUCH_RADIUS = 24f
    private const val SILO_INSET = 0.08f
    private const val SIGN_LENGTH = 200f
    private const val SIGN_REACH = 18f

    fun layout(
        bodyId: BodyId,
        size: Size
    ): SceneLayout = SceneArranger.arrange(bodyId, size)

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

    /** The part of the silo's picture that isn't empty air. */
    fun isSiloAt(
        layout: SceneLayout,
        point: Offset
    ): Boolean {
        val inset = layout.silo.width * SILO_INSET
        return layout.silo.deflate(inset).contains(point)
    }

    /** Whether [point] hits the built-in Landing Pad beside the Common Silo. */
    fun isLandingPadAt(
        layout: SceneLayout,
        point: Offset,
        scale: Float
    ): Boolean {
        val reach = maxOf(layout.padRadius, MIN_TOUCH_RADIUS / scale)
        return (layout.landingPad.center - point).getDistance() <= reach
    }

    fun districtAt(
        layout: SceneLayout,
        point: Offset
    ): DistrictId? = layout.plots.lastOrNull { it.bounds.contains(point) }?.id

    /** How long a sign is depends on its text, so this is about where it is. */
    fun isSignAt(
        plot: DistrictPlot,
        point: Offset
    ): Boolean {
        val along = if (plot.signEndsHere) plot.sign.x - point.x else point.x - plot.sign.x
        return along in 0f..SIGN_LENGTH && abs(point.y - plot.sign.y) <= SIGN_REACH
    }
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
