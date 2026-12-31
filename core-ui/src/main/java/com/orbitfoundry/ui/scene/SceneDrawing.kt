package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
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
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.SupplyLink
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.components.colorForStatus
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
    val sprite: ImageBitmap?
)

data class DistrictView(
    val id: DistrictId,
    val name: String,
    val isOpen: Boolean,
    val status: StatusHealth
)

/** Worked out once per game step instead of once per frame. */
data class SceneView(
    /** Null marks an empty pad. */
    val buildings: List<BuildingView?>,
    val districts: List<DistrictView>,
    val selectedPad: Int? = null,
    val selectedDistrict: DistrictId? = null,
    /** Only those of the selected building. */
    val links: List<SupplyLink> = emptyList(),
    /** While a building is being moved, every pad it can go to is lit. */
    val isMoving: Boolean = false
)

/** Values that change from frame to frame. */
data class SceneMotion(
    val phase: Float,
    val burstPad: Int?,
    val burst: Float
)

class SceneText(
    private val measurer: TextMeasurer,
    private val style: TextStyle,
    fontScale: Float
) {
    /** The scene is already drawn in dp. */
    private val density = Density(1f, fontScale)

    fun measure(text: String) = measurer.measure(text = text, style = style, density = density, maxLines = 1)
}

private const val SPRITE_SIDE = 2.1f
private const val FULL_TURN = (2.0 * PI).toFloat()
private const val SPARKS = 8
private const val PUFFS = 3
private const val LINE = 1.5f
private const val STRONG_LINE = 3f
private const val HALO_LINE = 6f
private const val HALO_ALPHA = 0.5f
private val smoking = setOf(ModuleType.ALLOY_SMELTER, ModuleType.FUEL_REFINERY, ModuleType.HULL_SHIPYARD)
private val roverBody = Color(0xFFF1F5F9)
private val roverWheel = Color(0xFF1E293B)
private val roverCrate = Color(0xFFFBBF24)

fun DrawScope.drawSceneLife(
    layout: SceneLayout,
    view: SceneView,
    motion: SceneMotion,
    text: SceneText,
    tokens: OrbitColorTokens
) {
    for (plot in layout.plots) {
        val district = view.districts.first { it.id == plot.id }
        drawDistrictFrame(plot, district, view.selectedDistrict == plot.id, tokens)
        if (district.isOpen) {
            drawRover(plot, layout, view, motion.phase)
            for (pad in plot.padIndices) drawPad(pad, layout, view, motion, text, tokens)
        }
        drawSign(plot, district, text, tokens)
    }
    for (link in view.links) drawLink(layout, link, motion.phase, tokens)
}

private fun DrawScope.drawDistrictFrame(
    plot: DistrictPlot,
    district: DistrictView,
    selected: Boolean,
    tokens: OrbitColorTokens
) {
    if (district.isOpen && !selected) return
    val corner = CornerRadius(26f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)).takeIf { !district.isOpen }
    val color = if (selected) tokens.primaryAccent else tokens.onSurface.copy(alpha = 0.55f)
    val width = if (selected) 3f else 1.5f
    drawRoundRect(color, plot.bounds.topLeft, plot.bounds.size, corner, Stroke(width, pathEffect = dash))
}

/** The district's name. A district that is too hot says so here once, instead of on each of its buildings. */
private fun DrawScope.drawSign(
    plot: DistrictPlot,
    district: DistrictView,
    text: SceneText,
    tokens: OrbitColorTokens
) {
    val label = text.measure(district.name)
    val hasMark = !district.isOpen || district.status != StatusHealth.BALANCED
    val markSpace = if (hasMark) 18f else 0f
    val padding = 7f
    val height = label.size.height + 4f
    val origin = Offset(plot.sign.x, plot.sign.y - height / 2f)
    val board = Size(label.size.width + padding * 2f + markSpace, height)
    val alert = district.isOpen && hasMark
    val rim = if (alert) colorForStatus(district.status, tokens) else tokens.border
    val corner = CornerRadius(height / 2f)
    val boardAlpha = 0.90f
    drawRoundRect(tokens.surface.copy(alpha = boardAlpha), origin, board, corner)
    drawRoundRect(rim, origin, board, corner, Stroke(if (alert) 2f else 1f))
    val mark = Offset(origin.x + padding + 6f, origin.y + height / 2f)
    if (alert) {
        drawStatusShapeOnCanvas(district.status, mark, radius = 5.5f, color = rim)
    } else if (hasMark) {
        drawPadlock(mark, tokens.onSurfaceMuted)
    }
    val color = if (district.isOpen) tokens.onSurface else tokens.onSurfaceMuted
    drawText(label, color, Offset(origin.x + padding + markSpace, origin.y + 2f))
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
        drawEmptyPad(center, radius, selected || view.isMoving, motion.phase, tokens)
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
    building.sprite?.let { drawSprite(it, center, radius, growth) }
    if (building.type in smoking) drawSmoke(center, radius, index, motion.phase)
    if (burst > 0f && burst < 1f) drawSparks(center, radius, burst, tokens)
    drawLevelPlate(center, radius, building, text, tokens)
}

private fun DrawScope.drawEmptyPad(
    center: Offset,
    radius: Float,
    lit: Boolean,
    phase: Float,
    tokens: OrbitColorTokens
) {
    val slab = Size(radius * 1.6f, radius * 0.95f)
    val topLeft = center - Offset(slab.width / 2f, slab.height / 2f - radius * 0.1f)
    val pulses = 6f
    val pulse = 0.65f + 0.35f * sin(phase * FULL_TURN * pulses)
    val fill = tokens.surface.copy(alpha = 0.42f)
    val rim = if (lit) tokens.primaryAccent.copy(alpha = pulse) else tokens.onSurface.copy(alpha = 0.6f)
    val middle = topLeft + Offset(slab.width / 2f, slab.height / 2f)
    val arm = radius * 0.2f
    drawOval(fill, topLeft, slab)
    drawOval(rim, topLeft, slab, style = Stroke(if (lit) STRONG_LINE else LINE))
    drawLine(rim, middle - Offset(arm, 0f), middle + Offset(arm, 0f), STRONG_LINE, StrokeCap.Round)
    drawLine(rim, middle - Offset(0f, arm), middle + Offset(0f, arm), STRONG_LINE, StrokeCap.Round)
}

private fun DrawScope.drawSprite(
    sprite: ImageBitmap,
    center: Offset,
    radius: Float,
    growth: Float
) {
    val side = radius * SPRITE_SIDE * growth
    val fit = side / maxOf(sprite.width, sprite.height)
    val foot = center.y + radius * SceneGeometry.DROP
    withTransform({
        translate(center.x - side / 2f, foot - side)
        scale(fit, fit, Offset.Zero)
    }) {
        drawImage(sprite)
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

private fun DrawScope.drawSmoke(
    center: Offset,
    radius: Float,
    seed: Int,
    phase: Float
) {
    val rises = 5f
    for (puff in 0 until PUFFS) {
        val progress = (phase * rises + puff.toFloat() / PUFFS + seed * 0.37f) % 1f
        val alpha = 0.26f * (1f - progress)
        val drift = radius * 0.35f * progress
        val spot = center + Offset(drift - radius * 0.12f, -radius * (1.0f + 0.7f * progress))
        val size = radius * 0.08f + radius * 0.16f * progress
        drawCircle(Color.White.copy(alpha = alpha), size, spot)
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

/** A little truck that goes back and forth in front of any district with something to carry. */
private fun DrawScope.drawRover(
    plot: DistrictPlot,
    layout: SceneLayout,
    view: SceneView,
    phase: Float
) {
    if (plot.padIndices.count { view.buildings.getOrNull(it) != null } < 2) return
    val size = layout.padRadius * 0.16f
    val margin = 24f
    val trips = 2f
    val shift = 0.31f
    val along = (phase * trips + plot.id.ordinal * shift) % 1f * 2f
    val there = if (along <= 1f) along else 2f - along
    val x = plot.bounds.left + margin + there * (plot.bounds.width - margin * 2f)
    val y = plot.bounds.bottom - size * 1.6f
    val deck = Offset(x - size, y - size * 0.6f)
    val round = CornerRadius(size * 0.3f)
    val crate = Offset(x - size * 0.6f, y - size * 1.3f)
    val crateSize = Size(size, size * 0.8f)
    val wheel = size * 0.34f
    val axle = Offset(size * 0.55f, 0f)
    val axleMiddle = Offset(x, y + size * 0.45f)
    drawRoundRect(roverBody, deck, Size(size * 2f, size), round)
    drawRect(roverCrate, crate, crateSize)
    drawCircle(roverWheel, wheel, axleMiddle - axle)
    drawCircle(roverWheel, wheel, axleMiddle + axle)
}

/** A curve from the supplier to the building it feeds. Arrows run along it, so its direction doesn't need color. */
private fun DrawScope.drawLink(
    layout: SceneLayout,
    link: SupplyLink,
    phase: Float,
    tokens: OrbitColorTokens
) {
    val from = layout.padCenters[link.supplierIndex]
    val to = layout.padCenters[link.padIndex]
    val lift = layout.padRadius * 1.3f
    val control = (from + to) / 2f - Offset(0f, lift)
    val curve =
        Path().apply {
            moveTo(from.x, from.y)
            quadraticTo(control.x, control.y, to.x, to.y)
        }
    drawPath(curve, tokens.background.copy(alpha = HALO_ALPHA), style = Stroke(HALO_LINE, cap = StrokeCap.Round))
    drawPath(curve, tokens.primaryAccent, style = Stroke(STRONG_LINE, cap = StrokeCap.Round))
    val runs = 8f
    val progress = (0.5f + phase * runs) % 1f
    val rest = 1f - progress
    val spot = from * (rest * rest) + control * (2f * rest * progress) + to * (progress * progress)
    val heading = (control - from) * rest + (to - control) * progress
    val direction = heading / heading.getDistance().coerceAtLeast(1f)
    val side = Offset(-direction.y, direction.x)
    val size = 7f
    val arrow =
        Path().apply {
            val tip = spot + direction * size
            val left = spot - direction * size + side * size
            val right = spot - direction * size - side * size
            moveTo(tip.x, tip.y)
            lineTo(left.x, left.y)
            lineTo(right.x, right.y)
            close()
        }
    drawPath(arrow, tokens.primaryAccent)
}
