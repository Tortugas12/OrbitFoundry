package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private const val ARRIVED_SEC = 0.6f
private const val LEAVE_SEC = 2.3f
private const val GONE_SEC = 3.0f
private const val FULL_TURN = (2.0 * PI).toFloat()
private const val SPARKS = 7
private const val HALF = 0.5f
private val weld = Color(0xFFFFE9A8)
private val weldGlow = Color(0xFFD9F4FF)
private val rotorBlur = Color(0xFFE8EEF8)

/** Where a drone hovers and where it comes from, in shares of the building's picture. */
private class Berth(
    val hover: Offset,
    val home: Offset
)

private val berths =
    listOf(
        Berth(Offset(0.06f, 0.26f), Offset(-1.6f, -1.3f)),
        Berth(Offset(0.96f, 0.36f), Offset(2.7f, -1.0f)),
        Berth(Offset(0.20f, 0.66f), Offset(-1.9f, 0.1f))
    )

/** The middles of the four rotors and the tip of the arm in the drone's picture. */
private val rotors = listOf(Offset(0.156f, 0.30f), Offset(0.61f, 0.18f), Offset(0.85f, 0.30f), Offset(0.227f, 0.56f))
private val armTip = Offset(0.585f, 0.845f)

/** They fly in, weld on the building for a moment and leave again. */
internal fun DrawScope.drawBuilders(
    drone: ImageBitmap,
    frame: Rect,
    size: Float,
    seconds: Float
) {
    if (seconds >= GONE_SEC) return
    berths.forEachIndexed { nth, berth ->
        val arriving = eased((seconds - nth * 0.08f) / ARRIVED_SEC)
        val leaving = eased((seconds - LEAVE_SEC - nth * 0.05f) / (GONE_SEC - LEAVE_SEC))
        val hover = frame.at(berth.hover) + Offset(sin(seconds * 3f + nth), cos(seconds * 4f + nth)) * (size * 0.05f)
        val home = frame.at(berth.home)
        val spot = lerp(lerp(home, hover, arriving), home, leaving * leaving)
        val facesLeft = berth.hover.x > HALF
        drawBuilder(drone, spot, size, facesLeft, seconds + nth)
        if (arriving >= 1f && leaving <= 0f) {
            val side = if (facesLeft) -1f else 1f
            val tip = spot + Offset((armTip.x - HALF) * side, armTip.y - HALF) * size
            val apart = 0.3f
            drawWeld(tip, size, seconds + nth * apart)
        }
    }
}

private fun Rect.at(share: Offset) = Offset(left + share.x * width, top + share.y * height)

private fun eased(share: Float): Float {
    val part = share.coerceIn(0f, 1f)
    val slope = 3f - 2f * part
    return part * part * slope
}

private fun DrawScope.drawBuilder(
    drone: ImageBitmap,
    center: Offset,
    size: Float,
    facesLeft: Boolean,
    seconds: Float
) = withTransform({
    translate(center.x, center.y)
    scale(if (facesLeft) -1f else 1f, 1f, Offset.Zero)
}) {
    drawPicture(drone, Offset.Zero, Size(size, size))
    val disc = Size(size * 0.30f, size * 0.10f)
    val flicker = 0.28f + 0.14f * sin(seconds * 60f)
    for (rotor in rotors) {
        val fromMiddle = rotor - Offset(HALF, HALF)
        val corner = fromMiddle * size - Offset(disc.width / 2f, disc.height / 2f)
        drawOval(rotorBlur.copy(alpha = flicker), corner, disc)
    }
}

private fun DrawScope.drawWeld(
    tip: Offset,
    size: Float,
    seconds: Float
) {
    // On and off, as a welder works.
    val blink = seconds * 2.6f % 1f
    val lit = 0.75f
    if (blink > lit) return
    val flash = floor(seconds * 24f)
    val flicker = 0.6f + 0.4f * noise(flash)
    val halo = size * 0.34f
    drawGlow(tip, halo, weldGlow, flicker)
    val thickness = size * 0.022f
    for (nth in 0 until SPARKS) {
        val turn = seconds * 2.8f + nth.toFloat() / SPARKS
        val progress = turn % 1f
        val angle = noise(floor(turn) * 11f + nth) * FULL_TURN
        val way = Offset(cos(angle), sin(angle))
        val spot = tip + way * (size * 0.42f * progress) + Offset(0f, size * 0.3f * progress * progress)
        val tail = way * (size * 0.06f)
        drawLine(weld.copy(alpha = 1f - progress), spot - tail, spot, thickness, StrokeCap.Round)
    }
}
