package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.GoodsRoute
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.canvas.SceneClock
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.components.ThermometerReading
import com.orbitfoundry.ui.components.colorForStatus
import com.orbitfoundry.ui.components.drawThermalBar
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One building as it has to be drawn. */
data class BuildingView(
    /** Null for the common silo. */
    val type: ModuleType?,
    val level: Int,
    val milestones: Int,
    /** The next level can be paid right now. */
    val affordable: Boolean,
    /** 1 at full speed, 0 while it stands still. */
    val activity: Float,
    val sprite: ImageBitmap?,
    val version: EvolutionOption? = null,
    /** Waits for the player to pick a version or a specialty. */
    val hasOpenChoice: Boolean = false,
    val isRefitting: Boolean = false,
    /** The world it looks like. Material from a newer world changes that. */
    val look: BodyId = BodyId.EARTH
)

data class DistrictView(
    val id: DistrictId,
    val name: String,
    val isOpen: Boolean,
    val status: StatusHealth,
    /** Null for a closed district. */
    val temperature: SignTemperature?,
    val isPushed: Boolean = false
)

data class SignTemperature(
    val text: String,
    val reading: ThermometerReading
)

/** Worked out once per game step instead of once per frame. */
data class SceneView(
    val world: BodyId,
    val light: SceneLight,
    /** Null marks an empty pad. */
    val buildings: List<BuildingView?>,
    val silo: BuildingView,
    val isSiloSelected: Boolean = false,
    val districts: List<DistrictView>,
    val selectedPad: Int? = null,
    val selectedDistrict: DistrictId? = null,
    /** What goes where, and how much of it. */
    val routes: List<GoodsRoute> = emptyList(),
    /** The buildings that belts lead to. */
    val connectedPads: Set<Int> = emptySet(),
    /** While a building is being moved, every pad it can go to is lit. */
    val isMoving: Boolean = false,
    val site: ProjectSite? = null,
    /** The day and the time, for the sign in the sky. */
    val dateText: String? = null,
    /** Cargo ships close enough to be seen. */
    val ships: List<ShipView> = emptyList(),
    /** What the crew came with stays where it touched down. */
    val camp: Camp? = null,
    /** By pad. Only the Belt has them. */
    val rocks: Map<Int, RockView> = emptyMap(),
    /** Off while the scene is only something to look at. */
    val showsMarks: Boolean = true
) {
    /** The pads that the dark falls on. */
    internal val shadyPads: Set<Int> by lazy {
        val sunny = districts.filter { Districts.def(it.id).isAlwaysSunny }.flatMap { Districts.padIndices(it.id) }
        buildings.indices.toSet() - sunny.toSet()
    }
}

/** Values that change from frame to frame. */
data class SceneMotion(
    val clock: SceneClock,
    val growth: GrowthMoment? = null,
    val launch: LaunchMoment? = null
)

/** What the scene is drawn with, apart from what is in it. */
class SceneTools(
    /** Null until the pictures are ready. */
    val art: SceneArt?,
    val journey: JourneyArt?,
    val plan: BeltPlan,
    val traffic: BeltTraffic,
    val ships: ShipTraffic,
    val text: SceneText,
    val tokens: OrbitColorTokens
)

class SceneText(
    private val measurer: TextMeasurer,
    private val style: TextStyle,
    fontScale: Float,
    /** Bigger on tablets, like everything else that is there to be read. */
    val scale: Float
) {
    /** The scene is already drawn in dp. */
    private val density = Density(1f, fontScale * scale)

    fun measure(text: String) = measurer.measure(text = text, style = style, density = density, maxLines = 1)
}

private const val SPRITE_SIDE = 2.1f
private const val FULL_TURN = (2.0 * PI).toFloat()
private const val SPARKS = 8
private const val LINE = 1.5f
private const val STRONG_LINE = 3f
private const val HALO_LINE = 6f
private const val HALO_ALPHA = 0.5f
private const val REFIT_ALPHA = 0.45f
private const val BRIGHTEST = 0.65f
private const val EMPTY_PAD_DIM = 0.42f

/** The rock on the pad has to stay visible. */
private const val ROCK_PAD_DIM = 0.12f

/** In shares of the silo's picture: where its ring starts, and how far the ring and the badge reach. */
private const val SILO_FOOT = 0.50f
private const val SILO_RING = 0.47f
private const val SILO_BADGE = 0.46f

/** The outline of the arch around the left front opening, in shares of the silo's picture. */
private val siloArch =
    listOf(
        Offset(0.1492f, 0.8248f),
        Offset(0.1492f, 0.7379f),
        Offset(0.1590f, 0.7281f),
        Offset(0.2066f, 0.7001f),
        Offset(0.2850f, 0.7407f),
        Offset(0.2990f, 0.7673f),
        Offset(0.2990f, 0.8542f),
        Offset(0.2500f, 0.8808f),
        Offset(0.2332f, 0.8724f),
        Offset(0.2388f, 0.8682f),
        Offset(0.2388f, 0.7855f),
        Offset(0.2248f, 0.7659f),
        Offset(0.1758f, 0.7444f),
        Offset(0.1618f, 0.7483f),
        Offset(0.1618f, 0.8295f)
    )
private const val DRONE_SIZE = 0.72f
private const val SMALLEST_DRONE = 26f

fun DrawScope.drawSceneLife(
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    tools: SceneTools
) {
    val tokens = tools.tokens
    val journey = tools.journey
    if (view.light.isInSpace && journey != null) drawPassingRocks(layout, journey, motion.clock.seconds)
    if (motion.launch != null && journey != null) drawLaunch(journey, motion.launch, layout, motion.clock.seconds)
    if (view.camp != null && journey != null) drawCamp(journey, view.camp, layout.site, view.light.tint)
    drawFactory(layout, view, motion, tools)
    drawCargoShips(layout, view.world, tools, motion.clock.seconds)
    drawBuildersAtWork(layout, motion.growth, tools.art)
    if (view.light.haze > 0f) drawStorm(layout, view.light, motion.clock.seconds)
    if (!view.showsMarks) return
    // Last and in full light, so that they can always be read.
    drawMarks(layout, view, motion, tools)
    for (plot in layout.plots) drawSign(plot, view.districts.first { it.id == plot.id }, tools.text, tokens)
    if (view.dateText != null) drawDateSign(view.dateText, layout, tools.text, tokens)
}

/** Everything on the ground. It lies in the light of the hour, and the buildings also in that of their own lamps. */
private fun DrawScope.drawFactory(
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    tools: SceneTools
) {
    val behind = layout.plotsBehindSilo
    drawLightOnGround(layout, view)
    inLight(layout, view.light) {
        drawGround(layout, view, motion, tools)
        drawBelts(tools, isInFront = false)
    }
    drawPadsAndSorters(behind, isInFront = false, layout, view, motion, tools)
    drawSilo(layout, view, motion, tools)
    inLight(layout, view.light) { drawBelts(tools, isInFront = true) }
    drawSiloGates(layout, view, motion, tools)
    drawPadsAndSorters(layout.plots - behind.toSet(), isInFront = true, layout, view, motion, tools)
}

private fun DrawScope.drawGround(
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    tools: SceneTools
) {
    val tokens = marksOnGround(view.light, tools.tokens)
    val journey = tools.journey
    if (motion.launch == null && view.site != null && journey != null) {
        drawSite(journey, view.site, layout, tokens, motion.clock.seconds)
    }
    for (plot in layout.plots) {
        drawDistrictFrame(plot, view.districts.first { it.id == plot.id }, view.selectedDistrict == plot.id, tokens)
    }
}

/** The levels, and what can be done with a building. */
private fun DrawScope.drawMarks(
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    tools: SceneTools
) {
    val seconds = motion.clock.seconds
    val radius = layout.padRadius
    view.buildings.forEachIndexed { pad, building ->
        if (building != null) {
            val center = layout.padCenters[pad]
            drawLevelPlate(center + Offset(0f, radius * SceneGeometry.DROP), building, tools.text, tools.tokens)
            drawVersionBadge(center, radius, building, seconds, tools.tokens)
            view.rocks[pad]?.takeIf { it.isDug }?.let { drawRockGauge(it, center, radius, tools.tokens) }
        }
    }
    val area = layout.silo
    val foot = Offset(area.center.x, area.bottom - area.height * SILO_FOOT)
    drawLevelPlate(area.bottomCenter, view.silo, tools.text, tools.tokens)
    drawVersionBadge(foot, area.width * SILO_BADGE, view.silo, seconds, tools.tokens)
}

/** Draws buildings and belt sorters from back to front by Y so upper buildings never cover sorters below them. */
private fun DrawScope.drawPadsAndSorters(
    plots: List<DistrictPlot>,
    isInFront: Boolean,
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    tools: SceneTools
) {
    val padItems =
        plots
            .filter { plot -> view.districts.first { it.id == plot.id }.isOpen }
            .flatMap { it.padIndices }
            .map { pad -> layout.padCenters[pad].y to pad }
    val sorterItems =
        tools.plan.lines
            .filter { it.isInFront == isInFront }
            .flatMap { it.sorters }
            .map { sorter -> sorter.center.y to sorter }
    for ((_, item) in (padItems + sorterItems).sortedBy { it.first }) {
        when (item) {
            is Int -> drawPad(item, layout, view, motion, tools)
            is BeltSorter -> inLight(layout, view.light) { drawBeltSorter(tools, isInFront, item) }
        }
    }
}

private fun DrawScope.drawSilo(
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    tools: SceneTools
) {
    val growth = motion.growth?.takeIf { it.pad == null }
    val area = layout.silo
    val frame = siloFrame(area, growth)
    val foot = Offset(area.center.x, area.bottom - area.height * SILO_FOOT)
    if (view.isSiloSelected) drawSelection(foot, area.width * SILO_RING, marksOnGround(view.light, tools.tokens))
    drawSprite(tools.art?.silo, frame, growth.flash(), view.silo.strength, view.lightOnSilo())
}

/** It swells a little for a moment after it has grown. */
private fun siloFrame(
    area: Rect,
    growth: GrowthMoment?
): Rect {
    val swelling = 1f + 0.08f * sin((growth?.burst ?: 0f) * PI).toFloat()
    val side = area.width * swelling
    return Rect(Offset(area.center.x - side / 2f, area.bottom - side), Size(side, side))
}

/** The arches of the front openings once more, over the belts and the goods that come out from under them. */
private fun DrawScope.drawSiloGates(
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    tools: SceneTools
) {
    if (view.silo.isRefitting) return
    val growth = motion.growth?.takeIf { it.pad == null }
    val frame = siloFrame(layout.silo, growth)
    val arches = Path()
    for (isRight in listOf(false, true)) {
        siloArch.forEachIndexed { nth, point ->
            val x = frame.left + frame.width * if (isRight) 1f - point.x else point.x
            val y = frame.top + frame.height * point.y
            if (nth == 0) arches.moveTo(x, y) else arches.lineTo(x, y)
        }
        arches.close()
    }
    clipPath(arches) { drawSprite(tools.art?.silo, frame, growth.flash(), strength = 1f, view.lightOnSilo()) }
}

private fun DrawScope.drawBuildersAtWork(
    layout: SceneLayout,
    growth: GrowthMoment?,
    art: SceneArt?
) {
    if (growth == null || art == null) return
    val radius = layout.padRadius
    val frame =
        if (growth.pad == null) {
            layout.silo
        } else {
            val side = radius * SPRITE_SIDE
            val center = layout.padCenters[growth.pad]
            Rect(Offset(center.x - side / 2f, center.y + radius * SceneGeometry.DROP - side), Size(side, side))
        }
    drawBuilders(art.drone, frame, maxOf(radius * DRONE_SIZE, SMALLEST_DRONE), growth.seconds)
}

/** One that is being changed is only half there. */
private val BuildingView.strength: Float
    get() = if (isRefitting) REFIT_ALPHA else 1f

/** Lights a building up for a moment after it has grown. */
private fun GrowthMoment?.flash(): Float = if (this == null) 0f else BRIGHTEST * (1f - burst)

private fun DrawScope.drawDistrictFrame(
    plot: DistrictPlot,
    district: DistrictView,
    selected: Boolean,
    tokens: OrbitColorTokens
) {
    if (district.isOpen && !selected && !district.isPushed) return
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)).takeIf { !district.isOpen }
    val color =
        when {
            district.isPushed -> tokens.warningAmber
            selected -> tokens.primaryAccent
            else -> tokens.onSurface.copy(alpha = 0.55f)
        }
    val width = if (selected || district.isPushed) 3f else 1.5f
    drawPath(plotOutline(plot), color, style = Stroke(width, pathEffect = dash))
}

/** The district's name and temperature. One that is too hot says so here once, instead of on each building. */
private fun DrawScope.drawSign(
    plot: DistrictPlot,
    district: DistrictView,
    text: SceneText,
    tokens: OrbitColorTokens
) {
    val label = text.measure(district.name)
    val degrees = district.temperature?.let { text.measure(it.text) }
    val hasMark = !district.isOpen || district.status != StatusHealth.BALANCED
    val markSpace = if (hasMark) 18f else 0f
    val padding = 7f
    val barWidth = 34f * text.scale
    val gap = 6f
    val gauge = if (degrees == null) 0f else barWidth + degrees.size.width + gap * 2f
    val height = label.size.height + 4f
    val board = Size(label.size.width + padding * 2f + markSpace + gauge, height)
    val left = if (plot.signEndsHere) plot.sign.x - board.width else plot.sign.x
    val origin = Offset(left, plot.sign.y - height / 2f)
    val alert = district.isOpen && hasMark
    val rim = if (alert) colorForStatus(district.status, tokens) else tokens.border
    val corner = CornerRadius(height / 2f)
    val boardAlpha = 0.92f
    drawRoundRect(tokens.surface.copy(alpha = boardAlpha), origin, board, corner)
    drawRoundRect(rim, origin, board, corner, Stroke(if (alert) 2f else 1f))
    val mark = Offset(origin.x + padding + 6f, origin.y + height / 2f)
    if (alert) {
        drawStatusShapeOnCanvas(district.status, mark, radius = 5.5f, color = rim)
    } else if (hasMark) {
        drawPadlock(mark, tokens.onSurfaceMuted)
    }
    val color = if (district.isOpen) tokens.onSurface else tokens.onSurfaceMuted
    val name = Offset(origin.x + padding + markSpace, origin.y + 2f)
    drawText(label, color, name)
    if (degrees != null) {
        val start = name.x + label.size.width + gap
        val inset = height * 0.32f
        val bar = Rect(start, origin.y + inset, start + barWidth, origin.y + height - inset)
        drawSignGauge(bar, district.temperature.reading, tokens)
        drawText(degrees, color, Offset(bar.right + gap, name.y))
    }
}

private fun DrawScope.drawSignGauge(
    bar: Rect,
    reading: ThermometerReading,
    tokens: OrbitColorTokens
) {
    drawThermalBar(bar, reading.zone, tokens)
    val x = bar.left + bar.width * reading.now
    val over = 2.5f
    val needle = 2.6f
    val from = Offset(x, bar.top - over)
    val to = Offset(x, bar.bottom + over)
    drawLine(tokens.surface, from, to, needle * 2f, StrokeCap.Round)
    drawLine(tokens.onSurface, from, to, needle, StrokeCap.Round)
}

private fun DrawScope.drawPad(
    index: Int,
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    tools: SceneTools
) {
    val tokens = marksOnGround(view.light, tools.tokens)
    val center = layout.padCenters[index]
    val radius = layout.padRadius
    val building = view.buildings.getOrNull(index)
    val selected = view.selectedPad == index
    val rock = view.rocks[index]
    if (building == null) {
        if (rock != null) tools.journey?.let { drawRockOnPad(it, rock, center, radius, motion.clock.seconds) }
        val dim = if (rock == null) EMPTY_PAD_DIM else ROCK_PAD_DIM
        drawEmptyPad(
            center,
            radius,
            selected || view.isMoving,
            motion.clock.seconds,
            tokens.surface.copy(alpha = dim),
            tokens
        )
        return
    }
    val base = Size(radius * 1.9f, radius * 0.95f)
    val shadowAlpha = 0.28f
    val ground = center + Offset(-base.width / 2f, radius * 0.02f)
    drawOval(Color.Black.copy(alpha = shadowAlpha), ground, base)
    val growing = motion.growth?.takeIf { it.pad == index }
    val burst = growing?.burst ?: 0f
    // Three clear steps in size on the way to the top.
    val growth = 0.88f + 0.04f * building.milestones + 0.12f * sin(burst * PI).toFloat()
    // Under the building, so it stands inside the ring.
    if (selected) drawSelection(center, radius, tokens)
    val side = radius * SPRITE_SIDE * growth
    val frame = Rect(Offset(center.x - side / 2f, center.y + radius * SceneGeometry.DROP - side), Size(side, side))
    drawSprite(building.sprite, frame, growing.flash(), building.strength, view.lightOn(index))
    if (motion.clock.isMoving) {
        val moment = WorkMoment(index, motion.clock)
        if (building.look == BodyId.EARTH) drawWork(building, moment, frame) else drawLitWork(building, moment, frame)
    }
    if (rock?.isDug == true) tools.journey?.let { drawRockBesideMiner(it, rock, center, radius) }
    if (burst > 0f && burst < 1f) drawSparks(center, radius, burst, tokens)
}

private fun DrawScope.drawEmptyPad(
    center: Offset,
    radius: Float,
    lit: Boolean,
    seconds: Float,
    fill: Color,
    tokens: OrbitColorTokens
) {
    val slab = Size(radius * 1.6f, radius * 0.95f)
    val topLeft = center - Offset(slab.width / 2f, slab.height / 2f - radius * 0.1f)
    val pulsesPerSec = 0.33f
    val pulse = 0.65f + 0.35f * sin(seconds * FULL_TURN * pulsesPerSec)
    val rim = if (lit) tokens.primaryAccent.copy(alpha = pulse) else tokens.onSurface.copy(alpha = 0.6f)
    val middle = topLeft + Offset(slab.width / 2f, slab.height / 2f)
    val arm = radius * 0.2f
    drawOval(fill, topLeft, slab)
    drawOval(rim, topLeft, slab, style = Stroke(if (lit) STRONG_LINE else LINE))
    drawLine(rim, middle - Offset(arm, 0f), middle + Offset(arm, 0f), STRONG_LINE, StrokeCap.Round)
    drawLine(rim, middle - Offset(0f, arm), middle + Offset(0f, arm), STRONG_LINE, StrokeCap.Round)
}

/** [flash] lights the building up for a moment after it has grown. */
private fun DrawScope.drawSprite(
    sprite: ImageBitmap?,
    frame: Rect,
    flash: Float,
    strength: Float,
    light: Color
) {
    if (sprite == null) return
    val fit = frame.width / maxOf(sprite.width, sprite.height)
    withTransform({
        translate(frame.left, frame.top)
        scale(fit, fit, Offset.Zero)
    }) {
        val filter = if (light == Color.White) null else ColorFilter.lighting(light, Color.Black)
        drawImage(sprite, alpha = strength, colorFilter = filter)
        if (flash > 0f) drawImage(sprite, alpha = flash, colorFilter = ColorFilter.tint(Color.White))
    }
}

private fun DrawScope.drawSelection(
    center: Offset,
    radius: Float,
    tokens: OrbitColorTokens
) {
    val ring = Size(radius * 2.15f, radius * 1.25f)
    val topLeft = center + Offset(-ring.width / 2f, -radius * 0.25f)
    drawOval(tokens.background.copy(alpha = HALO_ALPHA), topLeft, ring, style = Stroke(HALO_LINE))
    drawOval(tokens.primaryAccent, topLeft, ring, style = Stroke(STRONG_LINE))
}

/** The level, with one dot for each milestone passed. The plate lights up when the next level can be paid. */
private fun DrawScope.drawLevelPlate(
    foot: Offset,
    building: BuildingView,
    text: SceneText,
    tokens: OrbitColorTokens
) {
    val label = text.measure(building.level.toString())
    val dot = 2.4f
    val sidePadding = 6f
    val dots = building.milestones * dot * 3f
    val plate = Size(label.size.width + dots + 12f, label.size.height + 1f)
    val origin = Offset(foot.x - plate.width / 2f, foot.y - plate.height)
    val corner = CornerRadius(plate.height / 2f)
    val rim = if (building.affordable) tokens.primaryAccent else tokens.border
    drawRoundRect(tokens.surface.copy(alpha = 0.92f), origin, plate, corner)
    drawRoundRect(rim, origin, plate, corner, Stroke(if (building.affordable) 2f else 1f))
    drawText(label, tokens.onSurface, origin + Offset(sidePadding, 0f))
    repeat(building.milestones) { nth ->
        val x = origin.x + label.size.width + 9f + nth * dot * 3f
        drawCircle(tokens.warningAmber, dot, Offset(x, origin.y + plate.height / 2f))
    }
}

private fun DrawScope.drawSparks(
    center: Offset,
    radius: Float,
    burst: Float,
    tokens: OrbitColorTokens
) {
    val color = tokens.warningAmber.copy(alpha = 1f - burst)
    val inner = radius * (0.5f + 0.7f * burst)
    val outer = radius * (0.8f + 0.9f * burst)
    for (spark in 0 until SPARKS) {
        val angle = spark * FULL_TURN / SPARKS
        val direction = Offset(cos(angle), sin(angle))
        drawLine(color, center + direction * inner, center + direction * outer, STRONG_LINE, StrokeCap.Round)
    }
}
