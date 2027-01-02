package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import com.orbitfoundry.sim.ProjectId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One concentric layer of the Dyson Sphere aligned directly to the Sun's center. */
internal class SphereLayer(
    val picture: JourneyPicture,
    val width: Float,
    val tiltDeg: Float = 0f,
    val splitBehindSun: Boolean = true,
    val spinDegPerSec: Float = 0f
)

internal val sphereLayers: Map<ProjectId, SphereLayer> =
    mapOf(
        ProjectId.DYSON_COOLING to
            SphereLayer(JourneyPicture.COOLING_RING, 5.15f, tiltDeg = 22f, splitBehindSun = true, -2.2f),
        ProjectId.DYSON_RING to
            SphereLayer(JourneyPicture.FOUNDATION_RING, 4.65f, tiltDeg = -8f, splitBehindSun = true, 1.6f),
        ProjectId.DYSON_COLLECTOR to
            SphereLayer(JourneyPicture.COLLECTOR, 3.55f, tiltDeg = 0f, splitBehindSun = true, spinDegPerSec = 1.2f),
        ProjectId.DYSON_SAIL to
            SphereLayer(JourneyPicture.SAIL, 3.65f, tiltDeg = 0f, splitBehindSun = false, spinDegPerSec = 0.8f),
        ProjectId.DYSON_STATION to
            SphereLayer(JourneyPicture.STATION, 4.35f, tiltDeg = 0f, splitBehindSun = false, spinDegPerSec = 0f),
        ProjectId.DYSON_CORE to
            SphereLayer(JourneyPicture.CORE, 2.65f, tiltDeg = 0f, splitBehindSun = false, spinDegPerSec = 4.0f)
    )

private val layerDrawOrder =
    listOf(
        ProjectId.DYSON_COOLING,
        ProjectId.DYSON_RING,
        ProjectId.DYSON_COLLECTOR,
        ProjectId.DYSON_SAIL,
        ProjectId.DYSON_STATION,
        ProjectId.DYSON_CORE
    )

private const val SPHERE_IGNITED_WIDTH = 4.85f
private const val WELD_ARCS = 4

/** How far the Dyson Sphere reaches from the middle of the Sun, in radii of the Sun. */
const val SPHERE_REACH = 2.85f

/** What is currently assembled around the Sun. */
class SphereState(
    val parts: Set<ProjectId>,
    /** From 0 to 1, how tightly the assembled layers have locked in. */
    val gathered: Float = 0f,
    /** From 0 to 1, how strongly the finished sphere's ignited glow is active. */
    val closed: Float = if (ProjectId.DYSON_CORE in parts) 1f else 0f,
    /** 0..1 overload surge intensity (speeds up spin and shifts glow to electric violet). */
    val surge: Float = 0f,
    /** True while the Solar Construction Station is actively fabricating a part. */
    val isConstructing: Boolean = false
)

/** Public wrapper so Solar Station and other screens can render the layered dark-metal Dyson Sphere directly. */
fun DrawScope.drawDysonSphere(
    art: JourneyArt,
    sphere: SphereState,
    sun: Offset,
    radius: Float,
    seconds: Float,
    drawStar: DrawScope.() -> Unit
) = drawSphere(art, sphere, sun, radius, seconds, drawStar)

/** Draws all installed Dyson Sphere layers seamlessly around the Sun (back halves -> Sun -> front halves -> glow). */
internal fun DrawScope.drawSphere(
    art: JourneyArt,
    sphere: SphereState,
    sun: Offset,
    radius: Float,
    seconds: Float,
    drawStar: DrawScope.() -> Unit
) {
    val active = layerDrawOrder.filter { it in sphere.parts }
    val spinBoost = 1f + sphere.surge * 8f
    val layerAlpha = (1f - sphere.closed * 0.72f).coerceIn(0.28f, 1f)

    // 1. Back halves of rings & ribs behind the Sun.
    for (id in active) {
        val layer = sphereLayers[id] ?: continue
        if (layer.splitBehindSun) {
            drawLayerHalf(art, layer, sun, radius, seconds * spinBoost, isBehind = true, layerAlpha)
        }
    }

    // 2. The Sun itself.
    drawStar()

    // 3. Front halves and concentric shell/hub/core layers in front of the Sun.
    for (id in active) {
        val layer = sphereLayers[id] ?: continue
        if (layer.splitBehindSun) {
            drawLayerHalf(art, layer, sun, radius, seconds * spinBoost, isBehind = false, layerAlpha)
        } else {
            drawWholeLayer(art, layer, sun, radius, seconds * spinBoost, layerAlpha)
        }
    }

    // 4. Ignited full-sphere radiance overlay (matches the exact same dark-metal + gold + cyan silhouette).
    if (sphere.closed > 0f) {
        val picture = art.of(JourneyPicture.SPHERE)
        val wide = radius * SPHERE_IGNITED_WIDTH * (1.04f - 0.04f * sphere.closed)
        val tintGlow = if (sphere.surge > 0f) Color(0xFFB366FF) else Color(0xFFFFCA68)
        val glowAlpha = CLOSED_GLOW_ALPHA * sphere.closed + SURGE_GLOW_ALPHA * sphere.surge
        drawGlow(sun, wide * CLOSED_GLOW_MULT, tintGlow, glowAlpha)
        drawPicture(picture, sun, Size(wide, wide * picture.height / picture.width), sphere.closed)
    }

    // 5. Animated welding / construction arcs while a part is being built at the Solar Station.
    if (sphere.isConstructing) {
        drawConstructionArcs(sun, radius, seconds)
    }
}

private fun SphereLayer.rectAt(
    art: JourneyArt,
    sun: Offset,
    radius: Float
): Rect {
    val bitmap = art.of(picture)
    val wide = radius * width
    val tall = wide * bitmap.height / bitmap.width
    return Rect(sun - Offset(wide * HALF, tall * HALF), Size(wide, tall))
}

private fun DrawScope.drawLayerHalf(
    art: JourneyArt,
    layer: SphereLayer,
    sun: Offset,
    radius: Float,
    seconds: Float,
    isBehind: Boolean,
    alpha: Float
) {
    val rect = layer.rectAt(art, sun, radius)
    val angle = layer.tiltDeg + sin(seconds * 0.35f) * 2.5f
    rotate(angle, sun) {
        val top = if (isBehind) rect.top else sun.y
        val bottom = if (isBehind) sun.y else rect.bottom
        clipRect(rect.left, top, rect.right, bottom) {
            drawPicture(art.of(layer.picture), rect, alpha)
        }
    }
}

private fun DrawScope.drawWholeLayer(
    art: JourneyArt,
    layer: SphereLayer,
    sun: Offset,
    radius: Float,
    seconds: Float,
    alpha: Float
) {
    val rect = layer.rectAt(art, sun, radius)
    val angle = layer.tiltDeg + layer.spinDegPerSec * seconds
    rotate(angle, sun) {
        drawPicture(art.of(layer.picture), rect, alpha)
    }
}

private fun DrawScope.drawConstructionArcs(
    sun: Offset,
    radius: Float,
    seconds: Float
) {
    val cyan = Color(0xFF4BE2FF)
    val gold = Color(0xFFFFCF6E)
    val arcR = radius * ARC_GLOW_SHARE
    for (i in 0 until WELD_ARCS) {
        val a = seconds * 0.7f + i * (PI.toFloat() * 2f / WELD_ARCS)
        val r = radius * (1.85f + 0.25f * sin(seconds * 2.2f + i))
        val p = sun + Offset(cos(a), sin(a) * 0.65f) * r
        val pulse = (0.4f + 0.6f * sin(seconds * 5.0f + i * 1.7f)).coerceIn(0f, 1f)
        val arcBrush = Brush.radialGradient(listOf(cyan.copy(alpha = 0.7f * pulse), Color.Transparent), p, arcR)
        drawCircle(arcBrush, arcR, p)
        drawCircle(gold, radius * SPARK_SHARE, p, alpha = pulse)
    }
    drawCircle(cyan.copy(alpha = 0.25f), radius * RING_GUIDE_SHARE, sun, style = Stroke(width = RING_GUIDE_STROKE))
}

private const val HALF = 0.5f
private const val CLOSED_GLOW_MULT = 0.62f
private const val CLOSED_GLOW_ALPHA = 0.25f
private const val SURGE_GLOW_ALPHA = 0.35f
private const val ARC_GLOW_SHARE = 0.35f
private const val SPARK_SHARE = 0.06f
private const val RING_GUIDE_SHARE = 2.15f
private const val RING_GUIDE_STROKE = 1.6f
