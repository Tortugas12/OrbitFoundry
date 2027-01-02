package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.canvas.ShipOnMap
import com.orbitfoundry.ui.canvas.SkyCamera
import com.orbitfoundry.ui.canvas.SkyFlight
import com.orbitfoundry.ui.canvas.SkyName
import com.orbitfoundry.ui.canvas.SkyNews
import com.orbitfoundry.ui.canvas.SkyView
import com.orbitfoundry.ui.canvas.drawSolarSystem
import com.orbitfoundry.ui.canvas.rememberSceneClock
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.resourceColor
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private const val MAX_DRIFT_SEC = 3.0
private const val CATCH_UP = 0.05
private const val WHEEL_STEP = 1.18f
private const val BUTTON_STEP = 1.7f
private const val TOUCH_SIDE = 48f

/** What the player has tapped to learn more about it. */
private sealed interface SkyPick {
    data class Ship(val id: String) : SkyPick

    /** Null is the world that nobody knows anything about. */
    data class World(val world: BodyId?) : SkyPick

    data object Sphere : SkyPick
}

/** The camera, and a clock that runs smoothly between two steps of the game. */
@Stable
private class SkyState(
    private val here: BodyId,
    startSec: Double
) {
    var sec by mutableDoubleStateOf(startSec)
        private set
    private var moved by mutableStateOf<SkyCamera?>(null)
    var window by mutableStateOf(Size(1f, 1f))

    val camera: SkyCamera
        get() = moved?.copy(window = window) ?: SkyCamera.startingAt(here, window, sec)

    val view: SkyView
        get() = SkyView(camera, sec)

    fun advance(
        passed: Float,
        gameSec: Double
    ) {
        val next = sec + passed
        sec = if (abs(gameSec - next) > MAX_DRIFT_SEC) gameSec else next + (gameSec - next) * CATCH_UP
    }

    fun pan(by: Offset) {
        moved = camera.pan(by, sec)
    }

    fun zoom(
        factor: Float,
        pivot: Offset = Offset(window.width / 2f, window.height / 2f)
    ) {
        moved = camera.zoom(factor, pivot, sec)
    }

    fun showAll() {
        moved = SkyCamera.whole(window)
    }
}

/** The Solar System from above. Worlds open a detail popup; ships show what they carry. */
@Composable
internal fun SolarMap(
    state: GameState,
    here: BodyId,
    onAction: (com.orbitfoundry.sim.SimInputEvent) -> Unit,
    onTravel: (BodyId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val sky = remember { SkyState(here, state.simTimeSec) }
    val gameSec by rememberUpdatedState(state.simTimeSec)
    val clock = rememberSceneClock(emptyList()) { sky.advance(it, gameSec) }
    val art by rememberJourneyArt()
    var pick by remember { mutableStateOf<SkyPick?>(null) }
    var requestTarget by remember { mutableStateOf<BodyId?>(null) }
    var showMissions by remember { mutableStateOf(false) }
    val ships = remember(state.shuttles) { state.shuttles.map { shipOnMap(it, state.simTimeSec) } }
    val news =
        SkyNews(
            here = here,
            landed = state.bodies.values.filter { it.unlocked && it.id != BodyId.EARTH }.map { it.id }.toSet(),
            known = knownWorlds(state),
            ships = ships,
            pickedShip = (pick as? SkyPick.Ship)?.id,
            sphere = DysonSphere.built(state)
        )
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val style = MaterialTheme.typography.labelMedium
    val names = BodyId.entries.associateWith { stringResource(worldNameRes(it)) }
    val unknown = stringResource(R.string.world_unknown)
    val giant = stringResource(R.string.world_jupiter)
    val sphere = stringResource(R.string.sky_sphere)
    BoxWithConstraints(modifier = modifier.clipToBounds().background(tokens.background)) {
        val fontScale = LocalDensity.current.fontScale
        sky.window = Size(maxWidth.value, maxHeight.value)
        Canvas(modifier = Modifier.fillMaxSize().skyGestures(sky)) {
            scale(density, Offset.Zero) {
                drawSolarSystem(art, sky.view, news, tokens, clock.seconds) { name, spot ->
                    val text =
                        measurer.measure(
                            text =
                                when (name) {
                                    is SkyName.World -> names.getValue(name.world)
                                    SkyName.Giant -> giant
                                    SkyName.Sphere -> sphere
                                    SkyName.Unknown -> unknown
                                },
                            style = style,
                            softWrap = false,
                            density = Density(1f, fontScale)
                        )
                    val color = if (name is SkyName.World) tokens.onBackground else tokens.onSurfaceMuted
                    drawText(text, color, Offset(spot.x - text.size.width / 2f, spot.y))
                }
            }
        }
        SolarTargets(sky, state, here, news.known, ships, sphere) { pick = it }
        MapTitle(onBack, Modifier.align(Alignment.TopStart))
        MissionsButton(
            count = state.shipping.shipments.size,
            onClick = { showMissions = true },
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
        )
        ZoomButtons(sky, Modifier.align(Alignment.BottomEnd).padding(10.dp))
        SolarOverlays(
            pick = pick,
            requestTarget = requestTarget,
            showMissions = showMissions,
            here = here,
            state = state,
            onAction = onAction,
            onViewHere = {
                pick = null
                onBack()
            },
            onTravel = { destination ->
                pick = null
                onTravel(destination)
            },
            onRequestResources = { destination ->
                pick = null
                requestTarget = destination
            },
            onClosePick = { pick = null },
            onCloseRequest = { requestTarget = null },
            onCloseMissions = { showMissions = false }
        )
    }
}

@Composable
private fun MissionsButton(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(12.dp)
    val label =
        if (count > 0) stringResource(R.string.missions_btn_count, count) else stringResource(R.string.missions_btn)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(tokens.surfaceElevated)
                .border(1.dp, tokens.ringLine, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag(OrbitTestTags.MISSIONS_BTN),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (count > 0) tokens.primaryAccent else tokens.onSurface
        )
    }
}

@Composable
private fun SolarTargets(
    sky: SkyState,
    state: GameState,
    here: BodyId,
    known: Set<BodyId>,
    ships: List<ShipOnMap>,
    sphere: String,
    onPick: (SkyPick) -> Unit
) {
    if (state.journey.isKnown(ProjectId.DYSON_RING)) {
        SkyTarget(sphere, OrbitTestTags.skyTarget("sphere"), sky, { it.sun to 0f }) { onPick(SkyPick.Sphere) }
    }
    for (world in BodyId.entries) {
        WorldTarget(sky, state, world, here, isKnown = world in known) {
            onPick(SkyPick.World(world.takeIf { it in known }))
        }
    }
    for (ship in ships) {
        key(ship.id) {
            val name = shipName(state.shuttles.first { it.id == ship.id })
            SkyTarget(name, OrbitTestTags.skyTarget(ship.id), sky, { it.ship(ship.flight) to it.shipSide / 2f }) {
                onPick(SkyPick.Ship(ship.id))
            }
        }
    }
}

@Composable
private fun BoxScope.SolarOverlays(
    pick: SkyPick?,
    requestTarget: BodyId?,
    showMissions: Boolean,
    here: BodyId,
    state: GameState,
    onAction: (com.orbitfoundry.sim.SimInputEvent) -> Unit,
    onViewHere: () -> Unit,
    onTravel: (BodyId) -> Unit,
    onRequestResources: (BodyId) -> Unit,
    onClosePick: () -> Unit,
    onCloseRequest: () -> Unit,
    onCloseMissions: () -> Unit
) {
    when (pick) {
        is SkyPick.World ->
            PlanetPopup(
                world = pick.world,
                here = here,
                state = state,
                onAction = onAction,
                onViewHere = onViewHere,
                onTravel = onTravel,
                onRequestResources = onRequestResources,
                onClose = onClosePick
            )
        else -> PickCard(pick, state, onClosePick)
    }
    requestTarget?.let { target ->
        RequestResourcesDialog(
            targetWorld = target,
            state = state,
            onAction = onAction,
            onClose = onCloseRequest
        )
    }
    if (showMissions) {
        MissionsDialog(state = state, onAction = onAction, onClose = onCloseMissions)
    }
}

/** Earth and the Moon can be seen from home. */
internal fun knownWorlds(state: GameState): Set<BodyId> =
    setOf(BodyId.EARTH, BodyId.MOON) + farLandings.filterValues { state.journey.isKnown(it) }.keys

private fun shipOnMap(
    shuttle: ShuttleInFlight,
    nowSec: Double
): ShipOnMap {
    val arrival = nowSec + shuttle.remainingSec
    val from = if (shuttle.isReturning) shuttle.target else shuttle.source
    val to = if (shuttle.isReturning) shuttle.source else shuttle.target
    val flight = SkyFlight(from, to, arrival - shuttle.totalSec, arrival)
    return ShipOnMap(shuttle.id, flight, resourceColor(shuttle.primaryResource))
}

/** Drag and pinch with fingers, drag and wheel with a mouse. */
@Composable
private fun Modifier.skyGestures(sky: SkyState): Modifier =
    this
        .pointerInput(sky) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                if (pan != Offset.Zero) sky.pan(pan / density)
                if (zoom != 1f) sky.zoom(zoom, centroid / density)
            }
        }.pointerInput(sky) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.first()
                    if (event.type == PointerEventType.Scroll) {
                        sky.zoom(WHEEL_STEP.pow(-change.scrollDelta.y), change.position / density)
                        change.consume()
                    }
                }
            }
        }

@Composable
private fun WorldTarget(
    sky: SkyState,
    state: GameState,
    world: BodyId,
    here: BodyId,
    isKnown: Boolean,
    onClick: () -> Unit
) {
    val name = stringResource(worldInTextRes(world))
    val text =
        when {
            !isKnown -> stringResource(R.string.world_unknown)
            world == here -> stringResource(R.string.sky_here, name)
            state.body(world).unlocked -> stringResource(R.string.action_travel, name)
            else -> name
        }
    SkyTarget(text, OrbitTestTags.travelButton(world), sky, { it.center(world) to it.radius(world, isKnown) }, onClick)
}

/** An invisible button over something on the map. It moves along, and can be reached with the keyboard. */
@Composable
private fun SkyTarget(
    text: String,
    tag: String,
    sky: SkyState,
    place: (SkyView) -> Pair<Offset, Float>,
    onClick: () -> Unit
) {
    val side = TOUCH_SIDE.dp
    Box(
        modifier =
            Modifier
                .offset {
                    val (center, _) = place(sky.view)
                    val corner = center - Offset(TOUCH_SIDE / 2f, TOUCH_SIDE / 2f)
                    IntOffset((corner.x * density).roundToInt(), (corner.y * density).roundToInt())
                }.size(side)
                .clip(CircleShape)
                .testTag(tag)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = text }
    )
}

@Composable
private fun MapTitle(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BackButton(onBack)
        Text(
            text = stringResource(R.string.solar_title),
            style = MaterialTheme.typography.titleLarge,
            color = LocalOrbitColors.current.onBackground
        )
    }
}

@Composable
private fun ZoomButtons(
    sky: SkyState,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ZoomButton(R.string.sky_zoom_all_sign, R.string.sky_zoom_all, "all") { sky.showAll() }
        ZoomButton(R.string.sky_zoom_out_sign, R.string.sky_zoom_out, "out") { sky.zoom(1f / BUTTON_STEP) }
        ZoomButton(R.string.sky_zoom_in_sign, R.string.sky_zoom_in, "in") { sky.zoom(BUTTON_STEP) }
    }
}

@Composable
private fun ZoomButton(
    sign: Int,
    label: Int,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val text = stringResource(label)
    Box(
        modifier =
            Modifier
                .size(TOUCH_SIDE.dp)
                .clip(CircleShape)
                .background(tokens.surfaceElevated)
                .border(1.dp, tokens.ringLine, CircleShape)
                .testTag(OrbitTestTags.skyTarget("zoom_$tag"))
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = text },
        contentAlignment = Alignment.Center
    ) {
        Text(stringResource(sign), style = MaterialTheme.typography.titleLarge, color = tokens.onSurface)
    }
}

@Composable
private fun shipName(shuttle: ShuttleInFlight): String =
    stringResource(
        R.string.sky_ship,
        stringResource(resourceNameRes(shuttle.primaryResource)),
        stringResource(worldInTextRes(shuttle.source)),
        stringResource(worldInTextRes(shuttle.target))
    )

/** What is known about the ship or sphere that was tapped. A ship that has landed takes its card along. */
@Composable
private fun BoxScope.PickCard(
    pick: SkyPick?,
    state: GameState,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val ship = (pick as? SkyPick.Ship)?.let { chosen -> state.shuttles.firstOrNull { it.id == chosen.id } }
    if (pick == null || (pick is SkyPick.Ship && ship == null)) return
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier =
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, end = 10.dp, bottom = 68.dp)
                .widthIn(max = 340.dp)
                .background(tokens.surfaceElevated, shape)
                .border(1.dp, tokens.ringLine, shape)
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                .testTag(OrbitTestTags.SKY_CARD)
                .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (ship != null) {
            ResourceIcon(ship.primaryResource)
            ShipFacts(ship, state, Modifier.weight(1f, fill = false))
        } else {
            Text(
                text = sphereText(state),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
    }
}

@Composable
private fun sphereText(state: GameState): String {
    val count = DysonSphere.built(state).size
    val parts =
        if (DysonSphere.isOn(state)) {
            stringResource(R.string.sky_sphere_on)
        } else {
            stringResource(R.string.sky_sphere_parts, count, DysonSphere.parts.size)
        }
    if (count == 0) return parts
    return parts + " " + stringResource(R.string.sky_sphere_power, spherePower(state))
}

@Composable
private fun ShipFacts(
    ship: ShuttleInFlight,
    state: GameState,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    if (ship.isReturning) {
        Column(modifier = modifier) {
            Text(
                text = stringResource(R.string.sky_returning_to, stringResource(worldInTextRes(ship.source))),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.onSurface
            )
            Text(
                text =
                    stringResource(
                        R.string.sky_returning_in,
                        NumberFormatter.formatDuration(ship.remainingSec.toLong())
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
        }
        return
    }
    val cargo = ship.effectiveCargo
    val headline =
        if (cargo.size <= 1) {
            "${NumberFormatter.format(ship.totalCargo, mode)} ${stringResource(resourceNameRes(ship.primaryResource))}"
        } else {
            stringResource(R.string.shipment_mixed_cargo, NumberFormatter.format(ship.totalCargo, mode), cargo.size)
        }
    val arrival =
        if (ship.remainingSec > 0.0) {
            stringResource(R.string.sky_lands_in, NumberFormatter.formatDuration(ship.remainingSec.toLong()))
        } else {
            stringResource(R.string.sky_waits)
        }
    Column(modifier = modifier) {
        Text(text = headline, style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
        if (cargo.size > 1) {
            for ((resource, amount) in cargo.entries.sortedByDescending { it.value }) {
                Text(
                    text = "${NumberFormatter.format(amount, mode)} ${stringResource(resourceNameRes(resource))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurfaceMuted
                )
            }
        }
        Text(
            text =
                stringResource(
                    R.string.sky_way,
                    stringResource(worldInTextRes(ship.source)),
                    stringResource(worldInTextRes(ship.target))
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurface
        )
        Text(text = arrival, style = MaterialTheme.typography.bodyMedium, color = tokens.onSurfaceMuted)
    }
}
