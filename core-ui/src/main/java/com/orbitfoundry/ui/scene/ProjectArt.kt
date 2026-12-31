package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import com.orbitfoundry.sim.ProjectId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A piece of a project's picture, with its corners in shares of the picture's sides. */
internal class ArtPart(
    /** The delivery that brings this piece, counted from 1. */
    val stage: Int,
    val color: Color,
    val corners: List<Offset>,
    /** Stays behind when the rest flies off. */
    val staysOnGround: Boolean = false
)

private val steel = Color(0xFF8D99AB)
private val darkSteel = Color(0xFF566176)
private val concrete = Color(0xFFB9BDC4)
private val white = Color(0xFFF1F4F8)
private val orange = Color(0xFFF08A3C)
private val gold = Color(0xFFE9B949)
private val glass = Color(0xFF58C7E8)
private val panelBlue = Color(0xFF3E6FD0)
private val violet = Color(0xFF9B7BFF)

private const val DISC_CORNERS = 24

private fun box(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float
) = listOf(Offset(left, top), Offset(right, top), Offset(right, bottom), Offset(left, bottom))

private fun disc(
    x: Float,
    y: Float,
    radius: Float
) = List(DISC_CORNERS) { nth ->
    val angle = 2.0 * PI * nth / DISC_CORNERS
    Offset(x + radius * cos(angle).toFloat(), y + radius * sin(angle).toFloat())
}

private fun corners(vararg numbers: Float) = numbers.toList().chunked(2) { (x, y) -> Offset(x, y) }

/** Pictures drawn in code. They take shape piece by piece, one group of pieces for each delivery. */
object ProjectArt {
    private val drill =
        listOf(
            ArtPart(1, concrete, box(0.18f, 0.92f, 0.82f, 1f)),
            ArtPart(1, steel, corners(0.24f, 0.92f, 0.31f, 0.92f, 0.49f, 0.12f, 0.44f, 0.12f)),
            ArtPart(1, steel, corners(0.76f, 0.92f, 0.69f, 0.92f, 0.51f, 0.12f, 0.56f, 0.12f)),
            ArtPart(1, darkSteel, box(0.33f, 0.60f, 0.67f, 0.64f)),
            ArtPart(1, darkSteel, box(0.39f, 0.36f, 0.61f, 0.40f)),
            ArtPart(2, orange, box(0.40f, 0.06f, 0.60f, 0.20f)),
            ArtPart(2, darkSteel, box(0.47f, 0.20f, 0.53f, 0.74f)),
            ArtPart(2, gold, corners(0.42f, 0.72f, 0.58f, 0.72f, 0.50f, 0.92f))
        )

    private val testStand =
        listOf(
            ArtPart(1, concrete, corners(0.06f, 1f, 0.14f, 0.80f, 0.38f, 0.80f, 0.44f, 1f)),
            ArtPart(1, concrete, corners(0.94f, 1f, 0.86f, 0.80f, 0.62f, 0.80f, 0.56f, 1f)),
            ArtPart(2, steel, box(0.17f, 0.14f, 0.24f, 0.80f)),
            ArtPart(2, steel, box(0.76f, 0.14f, 0.83f, 0.80f)),
            ArtPart(2, darkSteel, box(0.14f, 0.10f, 0.86f, 0.20f)),
            ArtPart(2, darkSteel, box(0.17f, 0.48f, 0.38f, 0.52f)),
            ArtPart(2, darkSteel, box(0.62f, 0.48f, 0.83f, 0.52f)),
            ArtPart(3, orange, box(0.38f, 0.20f, 0.62f, 0.50f)),
            ArtPart(3, white, box(0.38f, 0.30f, 0.62f, 0.36f)),
            ArtPart(3, darkSteel, corners(0.45f, 0.50f, 0.55f, 0.50f, 0.64f, 0.74f, 0.36f, 0.74f))
        )

    private val table = ArtPart(1, darkSteel, box(0.26f, 0.95f, 0.74f, 1f), staysOnGround = true)

    private val testRocket =
        listOf(
            table,
            ArtPart(1, orange, corners(0.40f, 0.70f, 0.40f, 0.92f, 0.26f, 0.95f)),
            ArtPart(1, orange, corners(0.60f, 0.70f, 0.60f, 0.92f, 0.74f, 0.95f)),
            ArtPart(1, white, box(0.39f, 0.62f, 0.61f, 0.92f)),
            ArtPart(2, white, box(0.39f, 0.36f, 0.61f, 0.62f)),
            ArtPart(2, orange, box(0.39f, 0.56f, 0.61f, 0.61f)),
            ArtPart(2, glass, disc(0.50f, 0.46f, 0.055f)),
            ArtPart(3, orange, corners(0.39f, 0.36f, 0.42f, 0.25f, 0.50f, 0.15f, 0.58f, 0.25f, 0.61f, 0.36f))
        )

    private val carrier =
        listOf(
            table,
            ArtPart(1, white, box(0.42f, 0.52f, 0.58f, 0.93f)),
            ArtPart(1, darkSteel, box(0.42f, 0.70f, 0.58f, 0.74f)),
            ArtPart(2, orange, corners(0.32f, 0.93f, 0.32f, 0.62f, 0.365f, 0.54f, 0.41f, 0.62f, 0.41f, 0.93f)),
            ArtPart(2, orange, corners(0.68f, 0.93f, 0.68f, 0.62f, 0.635f, 0.54f, 0.59f, 0.62f, 0.59f, 0.93f)),
            ArtPart(2, white, box(0.42f, 0.30f, 0.58f, 0.52f)),
            ArtPart(2, darkSteel, box(0.42f, 0.49f, 0.58f, 0.52f)),
            ArtPart(3, gold, corners(0.40f, 0.30f, 0.40f, 0.14f, 0.50f, 0.02f, 0.60f, 0.14f, 0.60f, 0.30f))
        )

    internal val moonRocket =
        listOf(
            table,
            ArtPart(1, white, box(0.37f, 0.60f, 0.63f, 0.93f)),
            ArtPart(1, darkSteel, box(0.37f, 0.72f, 0.63f, 0.76f)),
            ArtPart(2, orange, corners(0.27f, 0.94f, 0.27f, 0.70f, 0.315f, 0.62f, 0.36f, 0.70f, 0.36f, 0.94f)),
            ArtPart(2, orange, corners(0.73f, 0.94f, 0.73f, 0.70f, 0.685f, 0.62f, 0.64f, 0.70f, 0.64f, 0.94f)),
            ArtPart(
                3,
                white,
                corners(0.37f, 0.60f, 0.42f, 0.54f, 0.42f, 0.32f, 0.58f, 0.32f, 0.58f, 0.54f, 0.63f, 0.60f)
            ),
            ArtPart(3, darkSteel, box(0.42f, 0.44f, 0.58f, 0.47f)),
            ArtPart(4, gold, corners(0.42f, 0.32f, 0.45f, 0.18f, 0.55f, 0.18f, 0.58f, 0.32f)),
            ArtPart(4, white, corners(0.45f, 0.18f, 0.50f, 0.09f, 0.55f, 0.18f)),
            ArtPart(4, orange, box(0.49f, 0f, 0.51f, 0.10f))
        )

    private val satellite =
        listOf(
            ArtPart(1, gold, box(0.38f, 0.34f, 0.62f, 0.66f)),
            ArtPart(1, darkSteel, box(0.38f, 0.48f, 0.62f, 0.52f)),
            ArtPart(2, steel, box(0.28f, 0.485f, 0.38f, 0.515f)),
            ArtPart(2, steel, box(0.62f, 0.485f, 0.72f, 0.515f)),
            ArtPart(2, panelBlue, box(0.02f, 0.38f, 0.15f, 0.62f)),
            ArtPart(2, panelBlue, box(0.17f, 0.38f, 0.30f, 0.62f)),
            ArtPart(2, panelBlue, box(0.70f, 0.38f, 0.83f, 0.62f)),
            ArtPart(2, panelBlue, box(0.85f, 0.38f, 0.98f, 0.62f)),
            ArtPart(3, steel, box(0.49f, 0.22f, 0.51f, 0.34f)),
            ArtPart(3, white, corners(0.36f, 0.12f, 0.64f, 0.12f, 0.58f, 0.22f, 0.42f, 0.22f)),
            ArtPart(3, glass, disc(0.50f, 0.41f, 0.045f))
        )

    internal val lander =
        listOf(
            ArtPart(1, steel, corners(0.26f, 0.62f, 0.32f, 0.62f, 0.14f, 0.96f, 0.08f, 0.96f)),
            ArtPart(1, steel, corners(0.74f, 0.62f, 0.68f, 0.62f, 0.86f, 0.96f, 0.92f, 0.96f)),
            ArtPart(1, darkSteel, box(0.02f, 0.95f, 0.20f, 1f)),
            ArtPart(1, darkSteel, box(0.80f, 0.95f, 0.98f, 1f)),
            ArtPart(
                2,
                gold,
                corners(0.24f, 0.52f, 0.76f, 0.52f, 0.80f, 0.60f, 0.76f, 0.74f, 0.24f, 0.74f, 0.20f, 0.60f)
            ),
            ArtPart(
                3,
                white,
                corners(0.30f, 0.50f, 0.27f, 0.32f, 0.38f, 0.18f, 0.62f, 0.18f, 0.73f, 0.32f, 0.70f, 0.50f)
            ),
            ArtPart(3, glass, corners(0.36f, 0.36f, 0.42f, 0.26f, 0.48f, 0.26f, 0.48f, 0.36f)),
            ArtPart(3, glass, corners(0.64f, 0.36f, 0.58f, 0.26f, 0.52f, 0.26f, 0.52f, 0.36f)),
            ArtPart(4, darkSteel, corners(0.44f, 0.74f, 0.56f, 0.74f, 0.62f, 0.86f, 0.38f, 0.86f)),
            ArtPart(4, orange, box(0.49f, 0.04f, 0.51f, 0.18f)),
            ArtPart(4, orange, disc(0.50f, 0.05f, 0.03f))
        )

    private val reactor =
        listOf(
            ArtPart(1, concrete, corners(0.10f, 1f, 0.20f, 0.84f, 0.80f, 0.84f, 0.90f, 1f)),
            ArtPart(1, darkSteel, box(0.26f, 0.74f, 0.74f, 0.84f)),
            ArtPart(2, steel, disc(0.50f, 0.45f, 0.36f)),
            ArtPart(2, darkSteel, disc(0.50f, 0.45f, 0.27f)),
            ArtPart(2, orange, box(0.455f, 0.04f, 0.545f, 0.17f)),
            ArtPart(2, orange, box(0.455f, 0.73f, 0.545f, 0.86f)),
            ArtPart(2, orange, box(0.09f, 0.405f, 0.22f, 0.495f)),
            ArtPart(2, orange, box(0.78f, 0.405f, 0.91f, 0.495f)),
            ArtPart(3, violet, disc(0.50f, 0.45f, 0.19f)),
            ArtPart(3, white, disc(0.50f, 0.45f, 0.09f))
        )

    /** A plain ship for goods. Its container has no color yet. */
    private val freighter: List<ArtPart> =
        listOf(
            ArtPart(1, darkSteel, corners(0.30f, 0.80f, 0.36f, 0.80f, 0.22f, 1f, 0.14f, 1f)),
            ArtPart(1, darkSteel, corners(0.70f, 0.80f, 0.64f, 0.80f, 0.78f, 1f, 0.86f, 1f)),
            ArtPart(1, darkSteel, corners(0.43f, 0.84f, 0.57f, 0.84f, 0.62f, 0.95f, 0.38f, 0.95f)),
            ArtPart(1, white, box(0.30f, 0.76f, 0.70f, 0.85f)),
            ArtPart(1, Color.Unspecified, box(0.27f, 0.36f, 0.73f, 0.76f)),
            ArtPart(1, white, box(0.27f, 0.54f, 0.73f, 0.58f)),
            ArtPart(1, darkSteel, box(0.47f, 0.36f, 0.53f, 0.76f)),
            ArtPart(
                1,
                white,
                corners(0.30f, 0.36f, 0.33f, 0.20f, 0.44f, 0.06f, 0.56f, 0.06f, 0.67f, 0.20f, 0.70f, 0.36f)
            ),
            ArtPart(1, glass, corners(0.40f, 0.24f, 0.45f, 0.13f, 0.55f, 0.13f, 0.60f, 0.24f))
        )

    /** The ship with a container in the color of what is in it. */
    internal fun freighter(cargo: Color): List<ArtPart> =
        freighter.map { if (it.color.isSpecified) it else ArtPart(it.stage, cargo, it.corners) }

    /** What the project is about, for its card. */
    internal fun picture(id: ProjectId): List<ArtPart> =
        when (id) {
            ProjectId.BETTER_DRILLING -> drill
            ProjectId.ENGINE_TEST_STAND -> testStand
            ProjectId.TEST_ROCKET -> testRocket
            ProjectId.SATELLITE -> satellite
            ProjectId.MOON_LANDING -> lander
            ProjectId.FUSION -> reactor
        }

    /** What stands on the horizon meanwhile. A satellite and a lander travel inside a rocket. */
    internal fun onSite(id: ProjectId): List<ArtPart> =
        when (id) {
            ProjectId.SATELLITE -> carrier
            ProjectId.MOON_LANDING -> moonRocket
            else -> picture(id)
        }
}

private const val GHOST_FILL = 0.16f
private const val GHOST_LINE = 0.55f

internal fun DrawScope.drawPart(
    part: ArtPart,
    frame: Rect,
    color: Color,
    isBuilt: Boolean,
    ghost: Color
) {
    val outline =
        Path().apply {
            part.corners.forEachIndexed { nth, corner ->
                val x = frame.left + corner.x * frame.width
                val y = frame.top + corner.y * frame.height
                if (nth == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    if (isBuilt) {
        drawPath(outline, color)
    } else {
        val thin = frame.width * 0.008f
        drawPath(outline, ghost.copy(alpha = GHOST_FILL))
        drawPath(outline, ghost.copy(alpha = GHOST_LINE), style = Stroke(thin))
    }
}

/** Pieces that haven't been delivered yet are only outlined. */
fun DrawScope.drawProjectPicture(
    id: ProjectId,
    delivered: Int,
    frame: Rect,
    ghost: Color
) {
    for (part in ProjectArt.picture(id)) drawPart(part, frame, part.color, part.stage <= delivered, ghost)
}

/** An idea nobody has had yet: its shape and nothing else. */
fun DrawScope.drawProjectSilhouette(
    id: ProjectId,
    frame: Rect,
    color: Color
) {
    for (part in ProjectArt.picture(id)) drawPart(part, frame, color, isBuilt = true, ghost = color)
}
