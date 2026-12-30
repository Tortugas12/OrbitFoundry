package com.orbitfoundry.app.ui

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
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

private const val PINCH_OUT_RATIO = 1.15f
private const val PINCH_IN_RATIO = 0.85f
private const val MAX_PAN_FRACTION = 0.35f
private const val TOOLTIP_GAP_PX = 14

/** What a map canvas reacts to. Positions are in canvas pixels. */
internal class CanvasGestureHandlers(
    val onTap: (Offset) -> Unit,
    val onSecondaryTap: (Offset) -> Unit,
    val onHover: (Offset?) -> Unit,
    val onPan: (Offset) -> Unit,
    val onZoomIn: () -> Unit,
    val onZoomOut: () -> Unit
)

/** Touch, mouse and trackpad input for the two map canvases: tap, right-click, hover, wheel, pinch and drag. */
internal suspend fun PointerInputScope.detectCanvasGestures(handlers: CanvasGestureHandlers) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.first()
            when (event.type) {
                PointerEventType.Enter, PointerEventType.Move -> handlers.onHover(change.position)
                PointerEventType.Exit -> handlers.onHover(null)
                PointerEventType.Scroll ->
                    if (change.scrollDelta.y > 0f) {
                        handlers.onZoomOut()
                    } else if (change.scrollDelta.y < 0f) {
                        handlers.onZoomIn()
                    }
                PointerEventType.Press -> trackPress(event, handlers)
                else -> Unit
            }
        }
    }
}

/** Running totals for one press, from first contact to the last finger or button up. */
private class PressTracker(private val touchSlop: Float) {
    var isTap = true
        private set
    private var travel = Offset.Zero
    private var pinch = 1f
    private var zoomFired = false

    fun update(
        event: PointerEvent,
        handlers: CanvasGestureHandlers
    ) {
        val pan = event.calculatePan()
        travel += pan
        pinch *= event.calculateZoom()
        if (event.changes.size > 1 || travel.getDistance() > touchSlop) isTap = false
        if (!isTap) handlers.onPan(pan)
        if (!zoomFired && pinch !in PINCH_IN_RATIO..PINCH_OUT_RATIO) {
            // Once per pinch: the zoom switches between two views, it is not continuous.
            zoomFired = true
            if (pinch > 1f) handlers.onZoomIn() else handlers.onZoomOut()
        }
    }
}

/** Follows one press to its release. It counts as a tap only if it never became a drag or a pinch. */
private suspend fun AwaitPointerEventScope.trackPress(
    press: PointerEvent,
    handlers: CanvasGestureHandlers
) {
    val tracker = PressTracker(viewConfiguration.touchSlop)
    var event: PointerEvent
    var cancelled: Boolean
    do {
        event = awaitPointerEvent()
        tracker.update(event, handlers)
        cancelled = event.changes.any { it.isConsumed }
    } while (!cancelled && event.changes.any { it.pressed })
    if (cancelled || !tracker.isTap) return
    val start = press.changes.first().position
    if (press.buttons.isSecondaryPressed) handlers.onSecondaryTap(start) else handlers.onTap(start)
}

/** Keeps most of the map on screen however far the player drags. */
internal fun clampPan(
    pan: Offset,
    size: IntSize
): Offset {
    val maxX = size.width * MAX_PAN_FRACTION
    val maxY = size.height * MAX_PAN_FRACTION
    return Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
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
