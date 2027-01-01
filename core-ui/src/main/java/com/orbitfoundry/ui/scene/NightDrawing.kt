package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.text.drawText
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.ui.theme.DeepSpaceIndigoTokens
import com.orbitfoundry.ui.theme.OrbitColorTokens

private const val DARK_ENOUGH = 0.5f
private const val DIMMEST_LAMP = 0.02f
private val paleMark = Color(0xFFF1F5F9)

/** How far the lamps of a building bring back its daylight colors. One that stands still leaves few of them on. */
private const val IDLE_LAMP = 0.45f
private const val LAMP_POWER = 0.88f
private const val PADLOCK_LINE = 1.5f
private const val POOL_REACH = 1.6f
private const val POOL_POWER = 0.40f
private const val SILO_REACH = 0.72f

/** Close to white, so that the pictures keep their own colors. */
private val warmLight = Color(0xFFFFEFD9)
private val coldLight = Color(0xFFEAFBFF)

/** The color of the light that falls on a building. By day all of them stand in the same light. */
fun SceneView.lightOn(pad: Int): Color {
    val building = buildings.getOrNull(pad)
    return when {
        pad !in shadyPads -> Color.White
        building == null -> light.tint
        else -> light.withLamps(building)
    }
}

internal fun SceneView.lightOnSilo(): Color = light.withLamps(silo)

private val coldLooks = setOf(BodyId.MOON, BodyId.BELT, BodyId.EUROPA)

private fun lampOf(building: BuildingView): Color = if (building.look in coldLooks) coldLight else warmLight

private fun SceneLight.withLamps(building: BuildingView): Color {
    if (building.isRefitting) return tint
    val power = IDLE_LAMP + (LAMP_POWER - IDLE_LAMP) * building.activity.coerceIn(0f, 1f)
    return lerp(tint, lampOf(building), power * night)
}

/** Dims everything that [draw] draws, and nothing behind it. */
internal fun DrawScope.inLight(
    layout: SceneLayout,
    light: SceneLight,
    draw: DrawScope.() -> Unit
) {
    if (light.brightness >= 1f && light.haze <= 0f) {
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
    if (tokens.isDark || (light.night < DARK_ENOUGH && !light.isInSpace)) {
        tokens
    } else {
        tokens.copy(
            background = DeepSpaceIndigoTokens.background,
            surface = DeepSpaceIndigoTokens.surface,
            onSurface = paleMark,
            primaryAccent = paleMark
        )
    }

/**
 * The light of the lamps on the ground around the buildings. It makes the ground brighter instead of laying a glow over
 * it, so nothing gets hazy.
 */
internal fun DrawScope.drawLightOnGround(
    layout: SceneLayout,
    view: SceneView
) {
    val night = view.light.night
    if (night < DIMMEST_LAMP) return
    val reach = layout.padRadius * POOL_REACH
    view.buildings.forEachIndexed { pad, building ->
        if (building != null && !building.isRefitting && pad in view.shadyPads) {
            drawPool(layout.padCenters[pad], reach, lampOf(building), night)
        }
    }
    val silo = layout.silo
    drawPool(silo.center, silo.width * SILO_REACH, lampOf(view.silo), night)
}

private fun DrawScope.drawPool(
    center: Offset,
    radius: Float,
    color: Color,
    night: Float
) {
    val pool =
        Brush.radialGradient(
            listOf(color.copy(alpha = POOL_POWER * night), color.copy(alpha = 0f)),
            center,
            radius
        )
    drawCircle(pool, radius, center, blendMode = BlendMode.Overlay)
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
