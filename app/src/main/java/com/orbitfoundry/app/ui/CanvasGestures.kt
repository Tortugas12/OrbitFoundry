package com.orbitfoundry.app.ui

import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.layout.layout
import kotlin.math.pow
import kotlin.math.roundToInt

private const val WHEEL_STEP = 1.18f
private const val TOOLTIP_GAP_PX = 14

/** What the scene reacts to. Positions are in canvas pixels. */
internal class CanvasGestureHandlers(
    val onTap: (Offset) -> Unit,
    val onSecondaryTap: (Offset) -> Unit,
    val onHover: (Offset?) -> Unit,
    val onPan: (Offset) -> Unit,
    /** A factor and the point that should stay where it is. */
    val onZoom: (Float, Offset) -> Unit
)

/** Touch, mouse and trackpad input for the scene: tap, right-click, hover, wheel, pinch and drag. */
internal suspend fun PointerInputScope.detectCanvasGestures(handlers: CanvasGestureHandlers) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.first()
            when (event.type) {
                PointerEventType.Enter, PointerEventType.Move -> handlers.onHover(change.position)
                PointerEventType.Exit -> handlers.onHover(null)
                PointerEventType.Scroll ->
                    handlers.onZoom(WHEEL_STEP.pow(-change.scrollDelta.y), change.position)
                PointerEventType.Press -> trackPress(event, handlers)
                else -> Unit
            }
        }
    }
}

/** Follows one press to its release. It counts as a tap only if it never became a drag or a pinch. */
private suspend fun AwaitPointerEventScope.trackPress(
    press: PointerEvent,
    handlers: CanvasGestureHandlers
) {
    var travel = Offset.Zero
    var isTap = true
    var event: PointerEvent
    var cancelled: Boolean
    do {
        event = awaitPointerEvent()
        cancelled = event.changes.any { it.isConsumed }
        val pan = event.calculatePan()
        travel += pan
        if (event.changes.size > 1 || travel.getDistance() > viewConfiguration.touchSlop) isTap = false
        if (!isTap && !cancelled) {
            handlers.onPan(pan)
            val zoom = event.calculateZoom()
            if (zoom != 1f) handlers.onZoom(zoom, event.calculateCentroid())
        }
    } while (!cancelled && event.changes.any { it.pressed })
    if (cancelled || !isTap) return
    val start = press.changes.first().position
    if (press.buttons.isSecondaryPressed) handlers.onSecondaryTap(start) else handlers.onTap(start)
}

/** Places a tooltip beside the pointer without letting it leave the parent. */
internal fun Modifier.tooltipNear(pointer: Offset): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(placeable.width, placeable.height) {
            val maxX = (constraints.maxWidth - placeable.width).coerceAtLeast(0)
            val maxY = (constraints.maxHeight - placeable.height).coerceAtLeast(0)
            placeable.place(
                x = (pointer.x.roundToInt() + TOOLTIP_GAP_PX).coerceIn(0, maxX),
                y = (pointer.y.roundToInt() + TOOLTIP_GAP_PX).coerceIn(0, maxY)
            )
        }
    }
