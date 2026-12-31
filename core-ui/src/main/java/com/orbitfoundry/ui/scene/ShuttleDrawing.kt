package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.orbitfoundry.sim.SupplyKind
import kotlin.math.PI
import kotlin.math.sin

private val hullWhite = Color(0xFFF4F1EA)
private val hullGold = Color(0xFFFFCF4A)
private val hullShade = Color(0xFF5E7390)
private val outline = Color(0xFF22304A)
private val glass = Color(0xFF6FE3F2)
private val flameEdge = Color(0xFFFF8A2B)
private val flameCore = Color(0xFFFFE9A8)
private val crateWood = Color(0xFFD79A4E)
private const val HALO_TURN = (2.0 * PI).toFloat()

/** How far along the shuttle is drawn from its middle, in dp. */
private const val HALF_LENGTH = 30f

/** The supply shuttle, [ShuttleFlight.REACH] dp to each side. It shows its worth by the number of crates and its color. */
fun DrawScope.drawShuttle(
    kind: SupplyKind,
    pose: ShuttlePose,
    seconds: Float
) {
    val middle = center
    val halo = 0.30f + 0.12f * sin(seconds * HALO_TURN * 0.6f)
    val light = if (kind == SupplyKind.GOLDEN) hullGold else Color.White
    val reach = size.minDimension / 2f
    drawCircle(
        Brush.radialGradient(listOf(light.copy(alpha = halo), Color.Transparent), middle, reach),
        reach,
        middle
    )
    val fit = reach / ShuttleFlight.REACH
    val mirror = if (pose.facesLeft) -1f else 1f
    val bob = sin(seconds * 2.4f) * 1.5f
    translate(middle.x, middle.y) {
        rotate(pose.tiltDegrees, Offset.Zero) {
            scale(fit * mirror, fit, Offset.Zero) {
                translate(top = bob) { drawShuttleBody(kind, seconds) }
            }
        }
    }
}

private fun DrawScope.drawShuttleBody(
    kind: SupplyKind,
    seconds: Float
) {
    val hull = if (kind == SupplyKind.GOLDEN) hullGold else hullWhite
    val rim = Stroke(1.8f)
    val flicker = 9f + 3.5f * sin(seconds * 31f)
    val tail = Offset(-HALF_LENGTH + 5f, -4f)
    val outer = flamePath(tail, flicker + 5f, 5.5f)
    val inner = flamePath(tail, flicker, 3f)
    drawPath(outer, flameEdge)
    drawPath(inner, flameCore)
    val fin =
        Path().apply {
            moveTo(-24f, -10f)
            lineTo(-32f, -24f)
            lineTo(-20f, -24f)
            lineTo(-8f, -11f)
            close()
        }
    drawPath(fin, hullShade)
    drawPath(fin, outline, style = rim)
    val body =
        Path().apply {
            moveTo(-26f, -11f)
            lineTo(6f, -12f)
            quadraticTo(24f, -11f, 31f, -1f)
            quadraticTo(22f, 5f, 4f, 5f)
            lineTo(-26f, 4f)
            close()
        }
    drawPath(body, hull)
    drawPath(body, outline, style = rim)
    val belly = Size(34f, 3.4f)
    val bellyCorner = Offset(-24f, 0.5f)
    drawRect(hullShade, bellyCorner, belly)
    val window = Offset(13f, -5f)
    val windowRadius = 4.4f
    drawCircle(glass, windowRadius, window)
    drawCircle(outline, windowRadius, window, style = rim)
    drawCrates(kind)
    if (kind == SupplyKind.GOLDEN) drawTwinkle(seconds)
}

private fun flamePath(
    root: Offset,
    length: Float,
    half: Float
) = Path().apply {
    moveTo(root.x, root.y - half)
    quadraticTo(root.x - length / 2f, root.y - half, root.x - length, root.y)
    quadraticTo(root.x - length / 2f, root.y + half, root.x, root.y + half)
    close()
}

/** One crate for a common load, two for a good one, three for the golden shuttle. */
private fun DrawScope.drawCrates(kind: SupplyKind) {
    val count = SupplyKind.entries.indexOf(kind) + 1
    val side = 10f
    val gap = 2f
    val first = -5f - (count * (side + gap) - gap) / 2f
    for (nth in 0 until count) {
        val corner = Offset(first + nth * (side + gap), 6.5f)
        drawCrate(corner, side)
    }
}

fun DrawScope.drawCrate(
    topLeft: Offset,
    side: Float
) {
    val round = CornerRadius(side * 0.14f)
    val box = Size(side, side)
    val line = side * 0.13f
    drawRoundRect(crateWood, topLeft, box, round)
    drawLine(outline, topLeft + Offset(0f, side / 2f), topLeft + Offset(side, side / 2f), line)
    drawRoundRect(outline, topLeft, box, round, Stroke(line))
}

private fun DrawScope.drawTwinkle(seconds: Float) {
    val stars = listOf(Offset(-14f, -19f), Offset(20f, -15f), Offset(4f, 16f), Offset(-34f, 8f))
    stars.forEachIndexed { nth, spot ->
        val glow = sin(seconds * 4f + nth * 1.9f).coerceAtLeast(0f)
        val arm = 5f * glow
        val thin = arm * 0.25f
        val star =
            Path().apply {
                moveTo(spot.x, spot.y - arm)
                lineTo(spot.x + thin, spot.y - thin)
                lineTo(spot.x + arm, spot.y)
                lineTo(spot.x + thin, spot.y + thin)
                lineTo(spot.x, spot.y + arm)
                lineTo(spot.x - thin, spot.y + thin)
                lineTo(spot.x - arm, spot.y)
                lineTo(spot.x - thin, spot.y - thin)
                close()
            }
        drawPath(star, Color.White)
    }
}
