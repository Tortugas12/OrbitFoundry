package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.text.drawText
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens
import com.orbitfoundry.ui.theme.OrbitColorTokens

private const val DARK_ENOUGH = 0.5f
private const val DIMMEST_LAMP = 0.02f
private val paleMark = Color(0xFFF1F5F9)
private val lampLight = Color(0xFFFFC27A)
private val fireLight = Color(0xFFFF8A2B)

/** How bright the lamp of a building at rest is. */
private const val IDLE_LAMP = 0.35f
private const val LAMP_ALPHA = 0.55f
private const val POOL_ALPHA = 0.20f
private const val POOL_REACH = 1.7f
private const val FOOT = 0.4f
private const val PADLOCK_LINE = 1.5f
private const val SILO_REACH = 0.7f
private const val SILO_ALPHA = 0.30f

/** [place] is in pad radii from the middle of the pad and fits the building's picture. */
private class Lamp(
    val color: Color,
    val place: Offset
)

private val plainLamp = Lamp(lampLight, Offset(0f, 0.05f))
private val moonLamp = Lamp(coolLight, Offset(0f, -0.15f))
private val lamps =
    mapOf(
        ModuleType.ALLOY_SMELTER to Lamp(fireLight, Offset(-0.42f, 0.10f)),
        ModuleType.COMPONENT_FAB to Lamp(coolLight, Offset(-0.35f, 0.05f)),
        ModuleType.FUEL_REFINERY to Lamp(fireLight, Offset(0.45f, -1.0f)),
        ModuleType.RADIATOR_FIN to Lamp(fireLight, Offset(0f, -0.25f))
    )

/** Dims everything that [draw] draws, and nothing behind it. */
internal fun DrawScope.inLight(
    layout: SceneLayout,
    light: SceneLight,
    draw: DrawScope.() -> Unit
) {
    if (light.brightness >= 1f) {
        draw()
        return
    }
    val paint = Paint().apply { colorFilter = ColorFilter.lighting(light.tint, Color.Black) }
    drawIntoCanvas { canvas -> canvas.withSaveLayer(Rect(Offset.Zero, layout.size), paint) { draw() } }
}

/** The light theme marks things on the ground in a dark color, which can't be seen at night. */
internal fun marksOnGround(
    light: SceneLight,
    tokens: OrbitColorTokens
): OrbitColorTokens =
    if (tokens.isDark || light.night < DARK_ENOUGH) {
        tokens
    } else {
        tokens.copy(
            background = DeepSpaceIndigoTokens.background,
            surface = DeepSpaceIndigoTokens.surface,
            onSurface = paleMark,
            primaryAccent = paleMark
        )
    }

/** At night the buildings shine by themselves. One that stands still leaves only a small lamp on. */
internal fun DrawScope.drawLamps(
    layout: SceneLayout,
    view: SceneView,
    light: SceneLight
) {
    if (light.night < DIMMEST_LAMP) return
    val inShade = view.shadyPads
    val radius = layout.padRadius
    view.buildings.forEachIndexed { pad, building ->
        if (building != null && !building.isRefitting && pad in inShade) {
            val center = layout.padCenters[pad]
            val power = light.night * (IDLE_LAMP + (1f - IDLE_LAMP) * building.activity.coerceIn(0f, 1f))
            val lamp = if (building.isModern) moonLamp else lamps[building.type] ?: plainLamp
            val poolLight = if (building.isModern) coolLight else lampLight
            val foot = center + Offset(0f, radius * FOOT)
            drawGlow(center + lamp.place * radius, radius, lamp.color, LAMP_ALPHA * power)
            drawGlow(foot, radius * POOL_REACH, poolLight, POOL_ALPHA * power)
        }
    }
    val silo = layout.silo
    val siloLight = if (view.silo.isModern) coolLight else lampLight
    drawGlow(silo.center, silo.width * SILO_REACH, siloLight, SILO_ALPHA * light.night)
}

/** The day and the time, on the hills beside the last district's sign. */
internal fun DrawScope.drawDateSign(
    text: String,
    layout: SceneLayout,
    measurer: SceneText,
    tokens: OrbitColorTokens
) {
    val label = measurer.measure(text)
    val padding = 8f
    val board = Size(label.size.width + padding * 2f, label.size.height + 4f)
    val origin = Offset(layout.size.width - board.width - padding, layout.horizonY - board.height - padding)
    val corner = CornerRadius(board.height / 2f)
    val boardAlpha = 0.8f
    drawRoundRect(tokens.surface.copy(alpha = boardAlpha), origin, board, corner)
    drawRoundRect(tokens.border, origin, board, corner, Stroke(1f))
    drawText(label, tokens.onSurface, origin + Offset(padding, 2f))
}

/** On the sign of a district that isn't open yet. */
internal fun DrawScope.drawPadlock(
    center: Offset,
    color: Color
) {
    val body = Size(9f, 7f)
    drawRoundRect(color, center - Offset(body.width / 2f, 1f), body, CornerRadius(PADLOCK_LINE))
    val shackle = Size(5.6f, 7f)
    val top = center - Offset(shackle.width / 2f, 5f)
    val half = 180f
    drawArc(color, half, half, useCenter = false, topLeft = top, size = shackle, style = Stroke(PADLOCK_LINE))
}
