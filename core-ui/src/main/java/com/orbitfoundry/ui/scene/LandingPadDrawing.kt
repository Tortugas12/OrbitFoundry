package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.orbitfoundry.ui.theme.OrbitColorTokens

private const val BELT_RAIL_SHARE = 0.24f
private const val BELT_INNER_SHARE = 0.14f
private const val CARGO_ICON_SHARE = 0.36f
private const val ITEMS_ON_BELT = 3
private const val BELT_SPEED = 0.45f
private const val PAD_RING_SHARE = 0.56f
private const val RING_WIDTH = 2.5f
private const val FALLBACK_PAD_SHARE = 0.9f
private const val CARGO_LIFT_SHARE = 0.25f

private val railColor = Color(0xFF39414E)
private val treadColor = Color(0xFF20252E)

/** Draws the built-in Landing Pad beside the Common Silo and its dedicated unloading conveyor belt. */
internal fun DrawScope.drawLandingPadAndBelt(
    layout: SceneLayout,
    view: SceneView,
    seconds: Float,
    tools: SceneTools
) {
    val padRect = layout.landingPad
    val start = padRect.center
    val end = Offset(layout.silo.center.x, layout.silo.bottom - layout.silo.height * 0.28f)
    val railWidth = (layout.padRadius * BELT_RAIL_SHARE).coerceAtLeast(5f)
    val treadWidth = (layout.padRadius * BELT_INNER_SHARE).coerceAtLeast(3f)

    inLight(layout, view.light) {
        drawLine(railColor, start, end, strokeWidth = railWidth, cap = StrokeCap.Round)
        drawLine(treadColor, start, end, strokeWidth = treadWidth, cap = StrokeCap.Round)
        drawLandingBeltCargo(start, end, view, seconds, layout.padRadius, tools)
    }

    if (view.isLandingPadSelected) {
        drawLandingRing(padRect.center, padRect.width * PAD_RING_SHARE, marksOnGround(view.light, tools.tokens))
    }
    val sprite = tools.art?.landingPad
    if (sprite != null) {
        drawPicture(sprite, padRect, 1f)
    } else {
        drawLandingFallback(padRect.center, layout.padRadius * FALLBACK_PAD_SHARE, tools.tokens)
    }
}

private fun DrawScope.drawLandingBeltCargo(
    start: Offset,
    end: Offset,
    view: SceneView,
    seconds: Float,
    radius: Float,
    tools: SceneTools
) {
    val resources = view.landingPadFlows.entries.filter { it.value > 0.0 }.map { it.key }
    if (resources.isEmpty()) return
    val art = tools.art ?: return
    val iconSize = radius * CARGO_ICON_SHARE
    for (slot in 0 until ITEMS_ON_BELT) {
        val phase = ((seconds * BELT_SPEED + slot.toFloat() / ITEMS_ON_BELT) % 1f)
        val spot = Offset(start.x + (end.x - start.x) * phase, start.y + (end.y - start.y) * phase)
        val res = resources[slot % resources.size]
        val picture = art.cargo[res] ?: continue
        drawPicture(picture, spot - Offset(0f, iconSize * CARGO_LIFT_SHARE), Size(iconSize, iconSize), 1f)
    }
}

private fun DrawScope.drawLandingRing(
    center: Offset,
    radius: Float,
    tokens: OrbitColorTokens
) {
    drawCircle(
        color = tokens.primaryAccent,
        radius = radius,
        center = center,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = RING_WIDTH)
    )
}

private fun DrawScope.drawLandingFallback(
    center: Offset,
    radius: Float,
    tokens: OrbitColorTokens
) {
    drawCircle(tokens.surfaceElevated, radius, center)
    drawCircle(
        color = tokens.ringLine,
        radius = radius,
        center = center,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
    )
}
