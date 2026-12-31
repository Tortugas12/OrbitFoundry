package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbitfoundry.sim.GoodsFlow
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.canvas.SceneClock
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.sin

private const val DRONE_SHARE = 0.13f
private const val SELECTED_GROWTH = 1.35f
private const val ROTOR_SPEED = 38f

private val droneBody = Color(0xFFF1F5F9)
private val droneArm = Color(0xFF334155)

private val oreColor = Color(0xFFC98A4B)
private val alloyColor = Color(0xFF9FC1E3)
private val componentColor = Color(0xFFF4C152)
private val hullColor = Color(0xFFE2E8F0)
private val fuelColor = Color(0xFFFF8A5B)
private val heliumColor = Color(0xFFB79CFF)

/** Every cargo has its own shape as well as its own color. */
internal fun cargoColor(resource: ResourceType): Color =
    when (resource) {
        ResourceType.ORE -> oreColor
        ResourceType.ALLOYS -> alloyColor
        ResourceType.COMPONENTS -> componentColor
        ResourceType.HULLS -> hullColor
        ResourceType.FUEL -> fuelColor
        ResourceType.HELIUM3 -> heliumColor
    }

/**
 * Little drones that carry goods from the building that makes them to the one that uses them. They keep the pace of the
 * building they supply, and there are more of them at higher levels. Those of the selected building stand out.
 */
internal fun DrawScope.drawGoods(
    layout: SceneLayout,
    view: SceneView,
    clock: SceneClock,
    tokens: OrbitColorTokens
) {
    val selected = view.selectedPad
    for (flow in view.flows) {
        val isSelected = selected == flow.fromPad || selected == flow.toPad
        if (isSelected || clock.isMoving) drawFlow(layout, flow, clock, isSelected, selected != null, tokens)
    }
}

private fun DrawScope.drawFlow(
    layout: SceneLayout,
    flow: GoodsFlow,
    clock: SceneClock,
    isSelected: Boolean,
    somethingSelected: Boolean,
    tokens: OrbitColorTokens
) {
    val radius = layout.padRadius
    val roof = Offset(0f, radius * 0.45f)
    val from = layout.padCenters[flow.fromPad] - roof
    val to = layout.padCenters[flow.toPad] - roof
    val distance = (to - from).getDistance()
    val lift = radius * 0.7f + distance * 0.10f
    val control = (from + to) / 2f - Offset(0f, lift)
    if (isSelected) {
        val way =
            Path().apply {
                moveTo(from.x, from.y)
                quadraticTo(control.x, control.y, to.x, to.y)
            }
        val faint = 0.55f
        drawPath(way, tokens.primaryAccent.copy(alpha = faint), style = Stroke(2f, cap = StrokeCap.Round))
    }
    // A stopped building gets no deliveries. With animations off, the drones of the selected one just hang there.
    val shown = if (clock.isMoving) (clock.pace(flow.toPad) * 4f).coerceIn(0f, 1f) else 1f
    val rest = if (somethingSelected && !isSelected) 0.55f else 1f
    val speed = radius * 0.75f / distance.coerceAtLeast(1f)
    val size = radius * DRONE_SHARE * if (isSelected) SELECTED_GROWTH else 1f
    for (nth in 0 until flow.volume) {
        val offset = nth.toFloat() / flow.volume + flow.toPad * 0.29f + flow.fromPad * 0.13f
        val along = (clock.worked(flow.toPad) * speed + offset) % 1f
        val left = 1f - along
        val spot = from * (left * left) + control * (2f * left * along) + to * (along * along)
        val fade = (minOf(along, left) * 9f).coerceAtMost(1f)
        val alpha = shown * rest * fade
        if (alpha > 0f) drawDrone(spot, size, flow.resource, clock.seconds + offset, alpha)
    }
}

private fun DrawScope.drawDrone(
    center: Offset,
    size: Float,
    resource: ResourceType,
    seconds: Float,
    alpha: Float
) {
    val bob = Offset(0f, sin(seconds * 3f) * size * 0.12f)
    val spot = center + bob
    val arm = size * 0.95f
    val spin = 0.45f + 0.55f * kotlin.math.abs(sin(seconds * ROTOR_SPEED))
    val rotor = size * 0.62f * spin
    val up = size * 0.35f
    val line = size * 0.2f
    val arms = droneArm.copy(alpha = alpha)
    val blade = line * 0.7f
    drawLine(arms, spot + Offset(-arm, -up), spot + Offset(arm, -up), line)
    for (side in listOf(-arm, arm)) {
        val hub = spot + Offset(side, -up * 1.7f)
        drawLine(arms, hub - Offset(rotor, 0f), hub + Offset(rotor, 0f), blade, StrokeCap.Round)
    }
    val hull = Size(size * 1.1f, size * 0.6f)
    val corner = CornerRadius(size * 0.25f)
    drawRoundRect(droneBody.copy(alpha = alpha), spot - Offset(hull.width / 2f, hull.height), hull, corner)
    val hook = spot + Offset(0f, size * 0.55f)
    val load = size * 0.62f
    drawCargo(resource, hook, load, alpha)
}

internal fun DrawScope.drawCargo(
    resource: ResourceType,
    center: Offset,
    size: Float,
    alpha: Float
) {
    val color = cargoColor(resource).copy(alpha = alpha)
    val rim = Color.Black.copy(alpha = alpha * 0.45f)
    val line = Stroke(size * 0.18f)
    if (resource == ResourceType.COMPONENTS) {
        drawCircle(color, size, center)
        drawCircle(rim, size, center, style = line)
        val hole = size * 0.35f
        drawCircle(rim, hole, center)
        return
    }
    val corners =
        when (resource) {
            ResourceType.ORE -> listOf(-0.9f to 0.3f, -0.5f to -0.8f, 0.5f to -0.9f, 1f to 0.2f, 0.4f to 0.9f)
            ResourceType.ALLOYS -> listOf(-0.6f to -0.6f, 0.6f to -0.6f, 1.1f to 0.6f, -1.1f to 0.6f)
            ResourceType.FUEL -> listOf(0f to -1.1f, 0.8f to 0.4f, 0f to 1f, -0.8f to 0.4f)
            else -> listOf(-0.9f to -0.8f, 0.9f to -0.8f, 0.9f to 0.8f, -0.9f to 0.8f)
        }
    val shape =
        Path().apply {
            corners.forEachIndexed { nth, (x, y) ->
                val point = center + Offset(x, y) * size
                if (nth == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
            close()
        }
    drawPath(shape, color)
    drawPath(shape, rim, style = line)
}
