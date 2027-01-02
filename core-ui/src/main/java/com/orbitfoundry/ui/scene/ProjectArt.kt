package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.Projects

/** One picture of something that is put together from several. Places are in shares of the frame's sides. */
internal class ArtPiece(
    val picture: JourneyPicture,
    val height: Float,
    val bottom: Float = 1f,
    val x: Float = 0.5f,
    /** Turned around, like the booster on the other side. */
    val isMirrored: Boolean = false
) {
    /** Stays behind when the rest flies off. */
    val staysOnGround: Boolean
        get() = picture == JourneyPicture.LAUNCH_TABLE

    val isBooster: Boolean
        get() = picture == JourneyPicture.BOOSTER

    fun place(
        art: JourneyArt,
        frame: Rect
    ): Rect {
        val bitmap = art.of(picture)
        val tall = height * frame.height
        val wide = tall * bitmap.width / bitmap.height
        val foot = frame.spot(x, bottom)
        return Rect(Offset(foot.x - wide / 2f, foot.y - tall), Size(wide, tall))
    }
}

/** Every project needs one, for its card. */
val projectsWithPicture: Set<ProjectId>
    get() = ProjectArt.withPicture

/** What each project looks like, on its card and on the horizon. */
internal object ProjectArt {
    /** The part of the launch table's picture that is below its top. */
    private const val TABLE_TOP = 0.60f

    private fun table(height: Float) = ArtPiece(JourneyPicture.LAUNCH_TABLE, height)

    private fun onTable(height: Float) = 1f - height * TABLE_TOP

    private val testRocket =
        listOf(table(0.26f), ArtPiece(JourneyPicture.TEST_ROCKET, height = 0.95f, bottom = onTable(0.26f)))

    private val carrier =
        listOf(table(0.26f), ArtPiece(JourneyPicture.MOON_ROCKET, height = 1.10f, bottom = onTable(0.26f)))

    private val moonLander = listOf(ArtPiece(JourneyPicture.LANDER, height = 0.93f))
    private val marsLander = listOf(ArtPiece(JourneyPicture.MARS_LANDER, height = 0.68f))
    private val beltLander = listOf(ArtPiece(JourneyPicture.BELT_LANDER, height = 0.62f))
    private val europaLander = listOf(ArtPiece(JourneyPicture.EUROPA_LANDER, height = 0.60f))
    private val mast = listOf(ArtPiece(JourneyPicture.WEATHER_MAST, height = 1f))
    private val prospector = listOf(ArtPiece(JourneyPicture.PROSPECTOR, height = 0.76f, bottom = 0.90f))

    private val moonRocket =
        listOf(
            table(0.30f),
            ArtPiece(JourneyPicture.MOON_ROCKET, height = 1.30f, bottom = onTable(0.30f)),
            ArtPiece(JourneyPicture.BOOSTER, height = 0.62f, bottom = onTable(0.30f), x = 0.345f),
            ArtPiece(JourneyPicture.BOOSTER, height = 0.62f, bottom = onTable(0.30f), x = 0.655f, isMirrored = true)
        )

    private val marsRocket =
        listOf(table(0.30f), ArtPiece(JourneyPicture.MARS_ROCKET, height = 1.50f, bottom = onTable(0.30f)))

    private val beltRocket =
        listOf(table(0.30f), ArtPiece(JourneyPicture.BELT_ROCKET, height = 1.55f, bottom = onTable(0.30f)))

    private val europaRocket =
        listOf(table(0.30f), ArtPiece(JourneyPicture.EUROPA_ROCKET, height = 1.55f, bottom = onTable(0.30f)))

    /** It takes a rocket to leave Earth. Everywhere else the lander is strong enough. */
    fun craft(
        from: BodyId,
        newest: BodyId
    ): List<ArtPiece> =
        when {
            from != BodyId.EARTH -> lander(newest)
            newest == BodyId.EUROPA -> europaRocket
            newest == BodyId.BELT -> beltRocket
            newest == BodyId.MARS -> marsRocket
            else -> moonRocket
        }

    /** The crew flies the best lander it has, wherever it goes. [newest] is the farthest world it has reached. */
    fun lander(newest: BodyId): List<ArtPiece> =
        when (newest) {
            BodyId.EARTH, BodyId.MOON -> moonLander
            BodyId.MARS -> marsLander
            BodyId.BELT -> beltLander
            BodyId.EUROPA -> europaLander
        }

    /** A map and not a when, because every world adds some. `EuropaScreensTest` checks that none is missing. */
    private val pictures: Map<ProjectId, List<ArtPiece>> =
        mapOf(
            ProjectId.BETTER_DRILLING to listOf(ArtPiece(JourneyPicture.DRILL_RIG, height = 1f)),
            ProjectId.ENGINE_TEST_STAND to listOf(ArtPiece(JourneyPicture.TEST_STAND, height = 1f)),
            ProjectId.TEST_ROCKET to listOf(ArtPiece(JourneyPicture.TEST_ROCKET, height = 1f)),
            ProjectId.SATELLITE to listOf(ArtPiece(JourneyPicture.SATELLITE, height = 0.63f, bottom = 0.815f)),
            ProjectId.MOON_LANDING to moonLander,
            ProjectId.FUSION to listOf(ArtPiece(JourneyPicture.REACTOR, height = 1f)),
            ProjectId.MARS_LANDING to marsLander,
            ProjectId.WEATHER_MAST to mast,
            ProjectId.ROBOTICS to listOf(ArtPiece(JourneyPicture.ROBOTS, height = 1f)),
            ProjectId.BELT_LANDING to beltLander,
            ProjectId.PROSPECTOR to prospector,
            ProjectId.RECYCLING to listOf(ArtPiece(JourneyPicture.RECLAIMER, height = 1f)),
            ProjectId.EUROPA_LANDING to europaLander,
            ProjectId.SUBMARINE to listOf(ArtPiece(JourneyPicture.SUBMARINE, height = 0.66f, bottom = 0.90f)),
            ProjectId.SUPERCONDUCTION to listOf(ArtPiece(JourneyPicture.SUPERCONDUCTOR, height = 1f)),
            ProjectId.DYSON_STATION_DEPLOY to listOf(ArtPiece(JourneyPicture.CONSTRUCTION_STATION, height = 0.94f)),
            ProjectId.DYSON_RING to listOf(ArtPiece(JourneyPicture.FOUNDATION_RING, height = 0.77f, bottom = 0.88f)),
            ProjectId.DYSON_COLLECTOR to listOf(ArtPiece(JourneyPicture.COLLECTOR, height = 0.96f)),
            ProjectId.DYSON_SAIL to listOf(ArtPiece(JourneyPicture.SAIL, height = 0.96f)),
            ProjectId.DYSON_COOLING to listOf(ArtPiece(JourneyPicture.COOLING_RING, height = 0.88f, bottom = 0.94f)),
            ProjectId.DYSON_STATION to listOf(ArtPiece(JourneyPicture.STATION, height = 0.98f)),
            ProjectId.DYSON_CORE to listOf(ArtPiece(JourneyPicture.CORE, height = 1f))
        )

    val withPicture: Set<ProjectId>
        get() = pictures.keys

    /** What the project is about, for its card. */
    fun picture(id: ProjectId): List<ArtPiece> = pictures.getValue(id)

    /** What stands on the horizon meanwhile. A satellite and a lander travel inside a rocket. */
    fun onSite(id: ProjectId): List<ArtPiece> =
        when (id) {
            ProjectId.TEST_ROCKET -> testRocket
            ProjectId.SATELLITE -> carrier
            ProjectId.MOON_LANDING -> moonRocket
            ProjectId.MARS_LANDING -> marsRocket
            ProjectId.BELT_LANDING -> beltRocket
            ProjectId.EUROPA_LANDING -> europaRocket
            else -> picture(id)
        }
}

private const val GHOST_ALPHA = 0.28f

internal fun DrawScope.drawPiece(
    art: JourneyArt,
    piece: ArtPiece,
    frame: Rect,
    alpha: Float = 1f,
    filter: ColorFilter? = null
) {
    val place = piece.place(art, frame)
    val picture = art.of(piece.picture)
    val turn = if (piece.isMirrored) -1f else 1f
    scale(turn, 1f, place.center) { drawPicture(picture, place, alpha, filter) }
}

/** The flames under everything in [pieces] that has an engine. [strength] goes from 0 to 1. */
internal fun DrawScope.drawJets(
    art: JourneyArt,
    pieces: List<ArtPiece>,
    frame: Rect,
    strength: Float,
    seconds: Float
) {
    val reach = 0.45f
    val middle = 0.5f
    for (piece in pieces) {
        val nozzle = piece.picture.nozzle ?: continue
        val place = piece.place(art, frame)
        drawJet(place.spot(middle, nozzle.y), place.width * nozzle.width, frame.height * reach * strength, seconds)
    }
}

/** It is finished from the ground up. What hasn't been delivered yet is only a faint shape. */
internal fun DrawScope.drawUnfinished(
    art: JourneyArt,
    pieces: List<ArtPiece>,
    frame: Rect,
    finished: Float,
    ghost: Color
) {
    if (finished < 1f) {
        val faint = ColorFilter.tint(ghost)
        for (piece in pieces) drawPiece(art, piece, frame, GHOST_ALPHA, faint)
    }
    if (finished <= 0f) return
    val places = pieces.map { it.place(art, frame) }
    val bottom = places.maxOf { it.bottom }
    val top = bottom - (bottom - places.minOf { it.top }) * finished
    clipRect(places.minOf { it.left }, top, places.maxOf { it.right }, bottom) {
        for (piece in pieces) drawPiece(art, piece, frame)
    }
}

/** The share of all deliveries that have arrived. */
internal fun finished(
    id: ProjectId,
    delivered: Int
): Float = delivered.toFloat() / Projects.def(id).deliveries.size

fun DrawScope.drawProjectPicture(
    art: JourneyArt,
    id: ProjectId,
    delivered: Int,
    frame: Rect,
    ghost: Color
) = drawUnfinished(art, ProjectArt.picture(id), frame, finished(id, delivered), ghost)

/** An idea nobody has had yet: its shape and nothing else. */
fun DrawScope.drawProjectSilhouette(
    art: JourneyArt,
    id: ProjectId,
    frame: Rect,
    color: Color
) {
    val filter = ColorFilter.tint(color)
    for (piece in ProjectArt.picture(id)) drawPiece(art, piece, frame, filter = filter)
}
