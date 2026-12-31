package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.SupplyCatch
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SupplyFlight
import com.orbitfoundry.ui.canvas.SceneClock
import com.orbitfoundry.ui.canvas.rememberSceneClock
import com.orbitfoundry.ui.scene.ShuttleFlight
import com.orbitfoundry.ui.scene.drawCrate
import com.orbitfoundry.ui.scene.drawShuttle
import com.orbitfoundry.ui.scene.shuttlePicture
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.resourceColor
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val DROP_SEC = 0.35f
private const val LEAVE_SEC = 1.7f
private const val ARRIVE_SEC = 2.3f
private const val GAIN_SHOWN_MS = 2_600L

/** Where the shuttle was last seen and where each counter stands, in pixels from the corner of the window. */
internal class SupplyStage {
    var shuttleAt = Offset.Zero
    val counters = mutableMapOf<ResourceType, Offset>()
}

/** The shuttle that is crossing right now. It can be caught with a tap, a click, Enter, C or a screen reader. */
@Composable
internal fun SupplyShuttleLayer(
    flight: SupplyFlight,
    area: Size,
    stage: SupplyStage,
    onCatch: () -> Unit
) = key(flight.number) {
    val tokens = LocalOrbitColors.current
    val clock = rememberSceneClock(emptyList())
    val latestCatch by rememberUpdatedState(onCatch)
    val latestArea by rememberUpdatedState(area)
    val label = stringResource(supplyKindRes(flight.kind))
    val picture = shuttlePicture(flight.kind)
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    // A shuttle that was already under way when the game was opened goes on from where it was.
    val begun = remember { (flight.kind.flightSec - flight.remainingSec).toFloat() }

    fun pose() =
        if (clock.isMoving) {
            val progress = (begun + clock.seconds) / flight.kind.flightSec.toFloat()
            ShuttleFlight.poseAt(flight.kind, progress, latestArea)
        } else {
            ShuttleFlight.resting(latestArea)
        }
    Canvas(
        modifier =
            Modifier
                .offset {
                    val corner = pose().center - Offset(ShuttleFlight.REACH, ShuttleFlight.REACH)
                    IntOffset((corner.x * density).roundToInt(), (corner.y * density).roundToInt())
                }.size((ShuttleFlight.REACH * 2f).dp)
                .onGloballyPositioned { stage.shuttleAt = it.boundsInRoot().center }
                .testTag(OrbitTestTags.SUPPLY_SHUTTLE)
                .pointerInput(Unit) {
                    // Counts from the moment it is touched: by the time a finger lifts, the shuttle has moved on.
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        latestCatch()
                    }
                }.semantics {
                    contentDescription = label
                    role = Role.Button
                    liveRegion = LiveRegionMode.Polite
                    onClick {
                        latestCatch()
                        true
                    }
                }.onKeyEvent {
                    val isEnter = it.key == Key.Enter || it.key == Key.NumPadEnter || it.key == Key.DirectionCenter
                    if (isEnter && it.type == KeyEventType.KeyDown) latestCatch()
                    isEnter
                }.focusable(interactionSource = interactions)
                .then(if (focused) Modifier.border(3.dp, tokens.primaryAccent, CircleShape) else Modifier)
    ) {
        drawShuttle(flight.kind, picture, pose(), clock.seconds)
    }
}

/** A crate drops from the shuttle, what was in it floats up, and then it flies into the counters. */
@Composable
internal fun SupplyGains(
    caught: SupplyCatch?,
    stage: SupplyStage,
    mode: NumberFormatMode,
    modifier: Modifier = Modifier
) {
    // What was caught before this screen was opened is not news.
    var shown by remember { mutableStateOf(caught?.number) }
    if (caught == null || caught.number == shown) return
    LaunchedEffect(caught.number) {
        delay(GAIN_SHOWN_MS)
        shown = caught.number
    }
    key(caught.number) {
        val clock = rememberSceneClock(emptyList())
        val from = remember { stage.shuttleAt }
        var room by remember { mutableStateOf(Size.Zero) }
        var corner by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier =
                modifier.fillMaxSize().onGloballyPositioned {
                    corner = it.positionInRoot()
                    room = it.boundsInRoot().size
                }
        ) {
            FallingCrate(clock, from - corner)
            caught.rewards.entries.forEachIndexed { nth, (resource, amount) ->
                GainLabel(
                    resource = resource,
                    text =
                        stringResource(
                            R.string.supply_gain,
                            NumberFormatter.format(amount, mode),
                            stringResource(resourceNameRes(resource))
                        ),
                    modifier =
                        Modifier.graphicsLayer {
                            val counter = stage.counters[resource] ?: Offset(corner.x + room.width / 2f, corner.y)
                            val lane = nth - (caught.rewards.size - 1) / 2f
                            placeGain(clock, from - corner, counter - corner, lane, room)
                        }
                )
            }
        }
    }
}

private fun GraphicsLayerScope.placeGain(
    clock: SceneClock,
    from: Offset,
    counter: Offset,
    lane: Float,
    room: Size
) {
    val seconds = if (clock.isMoving) clock.seconds else (DROP_SEC + LEAVE_SEC) / 2f
    val rowHeight = size.height * 1.15f
    val margin = 8f * density
    val floating = ((seconds - DROP_SEC) / (LEAVE_SEC - DROP_SEC)).coerceIn(0f, 1f)
    val flying = ((seconds - LEAVE_SEC) / (ARRIVE_SEC - LEAVE_SEC)).coerceIn(0f, 1f)
    val rise = size.height * (0.4f + 1.1f * floating)
    // The whole label stays inside the window, however close to its edge the shuttle was.
    val edge = minOf(size.width / 2f + margin, room.width / 2f)
    val x = from.x.coerceIn(edge, room.width - edge)
    val y = (from.y + lane * rowHeight - rise).coerceIn(size.height, maxOf(room.height - size.height, size.height))
    val spot = lerp(Offset(x, y), counter, flying * flying)
    val appear = (seconds / DROP_SEC).coerceIn(0f, 1f)
    val shrink = 1f - 0.6f * flying
    val leave = ((1f - flying) * 4f).coerceAtMost(1f)
    translationX = spot.x - size.width / 2f
    translationY = spot.y - size.height / 2f
    scaleX = appear * shrink
    scaleY = appear * shrink
    alpha = appear * leave
}

@Composable
private fun FallingCrate(
    clock: SceneClock,
    from: Offset
) {
    val side = 22.dp
    Canvas(
        modifier =
            Modifier.size(side).graphicsLayer {
                val falling = clock.seconds
                val depth = 150f * density
                val turn = 220f
                translationX = from.x - size.width / 2f
                translationY = from.y + depth * falling * falling
                rotationZ = turn * falling
                alpha = if (clock.isMoving) (1f - falling * 1.2f).coerceAtLeast(0f) else 0f
            }
    ) {
        drawCrate(Offset.Zero, size.width)
    }
}

@Composable
private fun GainLabel(
    resource: ResourceType,
    text: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(16.dp)
    val padding = 12.dp
    Row(
        modifier =
            modifier
                .testTag(OrbitTestTags.SUPPLY_GAIN)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .background(tokens.surface, shape)
                .border(2.dp, resourceColor(resource), shape)
                .padding(horizontal = padding, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ResourceIcon(resource, size = 26.dp)
        Text(text = text, style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
    }
}
