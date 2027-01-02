package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.orbitfoundry.ui.scene.SceneArranger.GROUND_SLOPE
import com.orbitfoundry.ui.theme.OrbitColorTokens

private const val CARGO_ICON_SHARE = 0.32f
private const val ITEMS_ON_BELT = 3
private const val BELT_MOVE_RADII_PER_SEC = 1.6f
private const val BELT_ITEM_SPEED = 0.55f
private const val PAD_RING_SHARE = 0.56f
private const val RING_WIDTH = 2.5f
private const val FALLBACK_PAD_SHARE = 0.9f
private const val CARGO_LIFT_SHARE = 0.12f
private const val PAD_BELT_START_Y = 0.18f
private const val SILO_BELT_END_Y = 0.44f
private const val ITEM_FADE_MARGIN = 0.18f

/** Draws the built-in Landing Pad above the Common Silo and its real moving conveyor belt into the Silo. */
internal fun DrawScope.drawLandingPadAndBelt(
    layout: SceneLayout,
    view: SceneView,
    seconds: Float,
    tools: SceneTools
) {
    val padRect = layout.landingPad
    val start = Offset(padRect.center.x, padRect.center.y + padRect.height * PAD_BELT_START_Y)
    val end = Offset(layout.silo.center.x, layout.silo.top + layout.silo.height * SILO_BELT_END_Y)
    val art = tools.art

    inLight(layout, view.light) {
        if (art != null) {
            val part = BeltPart(start.onGround(), end.onGround(), before = 0f)
            val isMoving = view.landingPadFlows.values.any { it > 0.0 }
            val moved = if (isMoving) seconds * layout.padRadius * BELT_MOVE_RADII_PER_SEC else 0f
            withTransform({ scale(1f, GROUND_SLOPE, Offset.Zero) }) {
                drawPart(part, art, moved, BELT_WIDTH * layout.padRadius)
            }
            drawLandingBeltCargo(start, end, view, seconds, layout.padRadius, art)
        }
        val sprite = art?.landingPad
        if (sprite != null) {
            drawPicture(sprite, padRect, 1f)
        } else {
            drawLandingFallback(padRect.center, layout.padRadius * FALLBACK_PAD_SHARE, tools.tokens)
        }
    }

    if (view.isLandingPadSelected) {
        drawLandingRing(padRect.center, padRect.width * PAD_RING_SHARE, marksOnGround(view.light, tools.tokens))
    }
}

private fun DrawScope.drawLandingBeltCargo(
    start: Offset,
    end: Offset,
    view: SceneView,
    seconds: Float,
    radius: Float,
    art: SceneArt
) {
    val resources = view.landingPadFlows.entries.filter { it.value > 0.0 }.map { it.key }
    if (resources.isEmpty()) return
    val iconSize = radius * CARGO_ICON_SHARE
    for (slot in 0 until ITEMS_ON_BELT) {
        val phase = ((seconds * BELT_ITEM_SPEED + slot.toFloat() / ITEMS_ON_BELT) % 1f)
        val alpha = (minOf(phase, 1f - phase) / ITEM_FADE_MARGIN).coerceIn(0f, 1f)
        val spot = Offset(start.x + (end.x - start.x) * phase, start.y + (end.y - start.y) * phase)
        val res = resources[slot % resources.size]
        val picture = art.cargo[res] ?: continue
        drawPicture(picture, spot - Offset(0f, iconSize * CARGO_LIFT_SHARE), Size(iconSize, iconSize), alpha)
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
        style = Stroke(width = RING_WIDTH)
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
        style = Stroke(width = 2f)
    )
}
