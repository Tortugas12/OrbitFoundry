package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.GoodsFlow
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
    val type: ModuleType,
    val level: Int,
    val milestones: Int,
    /** The next level can be paid right now. */
    val affordable: Boolean,
    /** 1 at full speed, 0 while it stands still. */
    val activity: Float,
    val sprite: ImageBitmap?,
    /** Whether the moving parts are drawn. They fit the pictures of Earth only. */
    val isAnimated: Boolean = true,
    val version: EvolutionOption? = null,
    /** Waits for the player to pick a version or a specialty. */
    val hasOpenChoice: Boolean = false,
    val isRefitting: Boolean = false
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
    /** Null marks an empty pad. */
    val buildings: List<BuildingView?>,
    val districts: List<DistrictView>,
    val selectedPad: Int? = null,
    val selectedDistrict: DistrictId? = null,
    val flows: List<GoodsFlow> = emptyList(),
    /** While a building is being moved, every pad it can go to is lit. */
    val isMoving: Boolean = false,
    val site: ProjectSite? = null
)

/** Values that change from frame to frame. */
data class SceneMotion(
    val clock: SceneClock,
    val burstPad: Int?,
    val burst: Float,
    val launch: LaunchMoment? = null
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

fun DrawScope.drawSceneLife(
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    text: SceneText,
    tokens: OrbitColorTokens
) {
    if (motion.launch != null) {
        drawLaunch(motion.launch, layout, motion.clock.seconds, tokens)
    } else if (view.site != null) {
        drawSite(view.site, layout, tokens)
    }
    for (plot in layout.plots) {
        val district = view.districts.first { it.id == plot.id }
        drawDistrictFrame(plot, district, view.selectedDistrict == plot.id, tokens)
        if (district.isOpen) {
            for (pad in plot.padIndices) drawPad(pad, layout, view, motion, text, tokens)
        }
    }
    drawGoods(layout, view, motion.clock, tokens)
    // Last, so that nothing flies in front of a name.
    for (plot in layout.plots) drawSign(plot, view.districts.first { it.id == plot.id }, text, tokens)
}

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
    val origin = Offset(plot.sign.x, plot.sign.y - height / 2f)
    val board = Size(label.size.width + padding * 2f + markSpace + gauge, height)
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
    if (degrees != null && district.temperature != null) {
        val left = name.x + label.size.width + gap
        val inset = height * 0.32f
        val bar = Rect(left, origin.y + inset, left + barWidth, origin.y + height - inset)
        drawSignGauge(bar, district.temperature.reading, tokens)
        drawText(degrees, color, Offset(bar.right + gap, name.y))
    }
}

private fun DrawScope.drawSignGauge(
    bar: Rect,
    reading: ThermometerReading,
    tokens: OrbitColorTokens
) {
    drawThermalBar(bar, reading.zoneEnd, tokens)
    val x = bar.left + bar.width * reading.now
    val over = 2.5f
    val needle = 2.6f
    val from = Offset(x, bar.top - over)
    val to = Offset(x, bar.bottom + over)
    drawLine(tokens.surface, from, to, needle * 2f, StrokeCap.Round)
    drawLine(tokens.onSurface, from, to, needle, StrokeCap.Round)
}

private fun DrawScope.drawPadlock(
    center: Offset,
    color: Color
) {
    val body = Size(9f, 7f)
    drawRoundRect(color, center - Offset(body.width / 2f, 1f), body, CornerRadius(LINE))
    val shackle = Size(5.6f, 7f)
    val top = center - Offset(shackle.width / 2f, 5f)
    val half = 180f
    drawArc(color, half, half, useCenter = false, topLeft = top, size = shackle, style = Stroke(LINE))
}

private fun DrawScope.drawPad(
    index: Int,
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    text: SceneText,
    tokens: OrbitColorTokens
) {
    val center = layout.padCenters[index]
    val radius = layout.padRadius
    val building = view.buildings.getOrNull(index)
    val selected = view.selectedPad == index
    if (building == null) {
        drawEmptyPad(center, radius, selected || view.isMoving, motion.clock.seconds, tokens)
        return
    }
    val base = Size(radius * 1.9f, radius * 0.95f)
    val shadowAlpha = 0.28f
    val ground = center + Offset(-base.width / 2f, radius * 0.02f)
    drawOval(Color.Black.copy(alpha = shadowAlpha), ground, base)
    val burst = if (motion.burstPad == index) motion.burst else 0f
    // Three clear steps in size on the way to the top.
    val growth = 0.88f + 0.04f * building.milestones + 0.12f * sin(burst * PI).toFloat()
    // Under the building, so it stands inside the ring.
    if (selected) drawSelection(center, radius, tokens)
    val side = radius * SPRITE_SIDE * growth
    val frame = Rect(Offset(center.x - side / 2f, center.y + radius * SceneGeometry.DROP - side), Size(side, side))
    val flash = if (burst > 0f) 0.65f * (1f - burst) else 0f
    val strength = if (building.isRefitting) 0.45f else 1f
    building.sprite?.let { drawSprite(it, frame, flash, strength) }
    if (building.isAnimated && motion.clock.isMoving) drawWork(building, WorkMoment(index, motion.clock), frame)
    if (burst > 0f && burst < 1f) drawSparks(center, radius, burst, tokens)
    drawLevelPlate(center, radius, building, text, tokens)
    drawVersionBadge(center, radius, building, motion.clock.seconds, tokens)
}

private fun DrawScope.drawEmptyPad(
    center: Offset,
    radius: Float,
    lit: Boolean,
    seconds: Float,
    tokens: OrbitColorTokens
) {
    val slab = Size(radius * 1.6f, radius * 0.95f)
    val topLeft = center - Offset(slab.width / 2f, slab.height / 2f - radius * 0.1f)
    val pulsesPerSec = 0.33f
    val pulse = 0.65f + 0.35f * sin(seconds * FULL_TURN * pulsesPerSec)
    val fill = tokens.surface.copy(alpha = 0.42f)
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
    sprite: ImageBitmap,
    frame: Rect,
    flash: Float,
    strength: Float
) {
    val fit = frame.width / maxOf(sprite.width, sprite.height)
    withTransform({
        translate(frame.left, frame.top)
        scale(fit, fit, Offset.Zero)
    }) {
        drawImage(sprite, alpha = strength)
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
    center: Offset,
    radius: Float,
    building: BuildingView,
    text: SceneText,
    tokens: OrbitColorTokens
) {
    val label = text.measure(building.level.toString())
    val dot = 2.4f
    val sidePadding = 6f
    val dots = building.milestones * dot * 3f
    val plate = Size(label.size.width + dots + 12f, label.size.height + 1f)
    val origin = Offset(center.x - plate.width / 2f, center.y + radius * SceneGeometry.DROP - plate.height)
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
