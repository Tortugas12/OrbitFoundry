package com.orbitfoundry.ui.scene

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.imageResource
import com.orbitfoundry.sim.SupplyKind
import com.orbitfoundry.ui.R
import kotlin.math.PI
import kotlin.math.sin

private val shine = Color(0xFFFFCF4A)
private val outline = Color(0xFF22304A)
private val flameEdge = Color(0xFFFF8A2B)
private val flameCore = Color(0xFFFFE9A8)
private val crateWood = Color(0xFFD79A4E)
private const val HALO_TURN = (2.0 * PI).toFloat()

/** A ship's picture: how long it is drawn, and where its engines are in shares of the picture. */
private class ShipLook(
    @DrawableRes val picture: Int,
    val length: Float,
    val engines: List<Offset>
)

private val looks: Map<SupplyKind, ShipLook> =
    mapOf(
        SupplyKind.COMMON to ShipLook(R.drawable.ship_supply_common, 74f, listOf(Offset(0.025f, 0.57f))),
        SupplyKind.LOADED to
            ShipLook(R.drawable.ship_supply_loaded, 92f, listOf(Offset(0.03f, 0.505f), Offset(0.055f, 0.65f))),
        SupplyKind.GOLDEN to ShipLook(R.drawable.ship_supply_golden, 74f, listOf(Offset(0.025f, 0.57f)))
    )
private const val SHIP_FORMAT = 2f / 3f

@Composable
fun shuttlePicture(kind: SupplyKind): ImageBitmap = ImageBitmap.imageResource(looks.getValue(kind).picture)

/** The supply shuttle, [ShuttleFlight.REACH] dp to each side. The loaded one is larger, the golden one shines. */
fun DrawScope.drawShuttle(
    kind: SupplyKind,
    picture: ImageBitmap,
    pose: ShuttlePose,
    seconds: Float
) {
    val middle = center
    val halo = 0.30f + 0.12f * sin(seconds * HALO_TURN * 0.6f)
    val light = if (kind == SupplyKind.GOLDEN) shine else Color.White
    val reach = size.minDimension / 2f
    drawCircle(
        Brush.radialGradient(listOf(light.copy(alpha = halo), Color.Transparent), middle, reach),
        reach,
        middle
    )
    val fit = reach / ShuttleFlight.REACH
    val mirror = if (pose.facesLeft) -1f else 1f
    val bob = sin(seconds * 2.4f) * 1.5f
    val look = looks.getValue(kind)
    val frame = Size(look.length, look.length * SHIP_FORMAT)
    translate(middle.x, middle.y) {
        rotate(pose.tiltDegrees, Offset.Zero) {
            scale(fit * mirror, fit, Offset.Zero) {
                translate(top = bob) {
                    val corner = Offset(-frame.width / 2f, -frame.height / 2f)
                    look.engines.forEachIndexed { nth, engine ->
                        val root = corner + Offset(engine.x * frame.width, engine.y * frame.height)
                        val apart = 0.13f
                        drawEngineFlame(root, frame.height / look.engines.size, seconds + nth * apart)
                    }
                    drawPicture(picture, Offset.Zero, frame)
                    if (kind == SupplyKind.GOLDEN) drawTwinkle(seconds)
                }
            }
        }
    }
}

/** Starts a little inside the engine, so there is no gap. */
private fun DrawScope.drawEngineFlame(
    mouth: Offset,
    size: Float,
    seconds: Float
) {
    val flicker = 1f + 0.30f * sin(seconds * 31f) + 0.12f * sin(seconds * 53f)
    val root = mouth + Offset(size * 0.06f, 0f)
    val length = size * 0.34f * flicker
    val half = size * 0.10f
    drawPath(flamePath(root, length, half), flameEdge)
    val core = 0.6f
    drawPath(flamePath(root, length * core, half * core), flameCore)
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
    val stars = listOf(Offset(-14f, -20f), Offset(22f, -13f), Offset(6f, 17f), Offset(-30f, 13f))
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
