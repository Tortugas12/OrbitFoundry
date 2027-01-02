package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.ui.canvas.ShipOnMap
import com.orbitfoundry.ui.canvas.SkyCamera
import com.orbitfoundry.ui.canvas.SkyName
import com.orbitfoundry.ui.canvas.SkyNews
import com.orbitfoundry.ui.canvas.SkyView
import com.orbitfoundry.ui.canvas.drawSolarSystem
import com.orbitfoundry.ui.canvas.rememberSceneClock
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.abs
import kotlin.math.pow

private const val MAX_DRIFT_SEC = 3.0
private const val WHEEL_STEP = 1.18f

internal sealed interface SkyPick {
    data class Ship(val id: String) : SkyPick

    data class World(val world: BodyId?) : SkyPick

    data object Sphere : SkyPick

    data object Station : SkyPick
}

@Stable
internal class SkyState(
    private val here: BodyId,
    startSec: Double
) {
    var sec by mutableDoubleStateOf(startSec)
        private set
    private var moved by mutableStateOf<SkyCamera?>(null)
    var window by mutableStateOf(Size(1f, 1f))
    val camera: SkyCamera get() = moved?.copy(window = window) ?: SkyCamera.startingAt(here, window, sec)
    val view: SkyView get() = SkyView(camera, sec)

    fun advance(
        passed: Float,
        gameSec: Double
    ) {
        val next = sec + passed
        sec = if (abs(gameSec - next) > MAX_DRIFT_SEC) gameSec else next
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

@Composable
internal fun SolarMap(
    state: GameState,
    here: BodyId,
    onAction: (com.orbitfoundry.sim.SimInputEvent) -> Unit,
    onTravel: (BodyId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    atDysonStation: Boolean = false,
    onTravelToStation: () -> Unit = {}
) {
    val tokens = LocalOrbitColors.current
    val sky = remember { SkyState(here, state.simTimeSec) }
    val gameSec by rememberUpdatedState(state.simTimeSec)
    val clock = rememberSceneClock(emptyList()) { sky.advance(it, gameSec) }
    val art by rememberJourneyArt()
    var pick by remember { mutableStateOf<SkyPick?>(null) }
    var requestTarget by remember { mutableStateOf<BodyId?>(null) }
    var requestStation by remember { mutableStateOf(false) }
    var showMissions by remember { mutableStateOf(false) }
    val ships = remember(state.shuttles) { shipsOnMap(state.shuttles, state.simTimeSec) }
    val news = skyNews(state, here, ships, pick, atDysonStation)
    val sphere = stringResource(R.string.sky_sphere)
    val stationLabel = stringResource(R.string.dyson_station_short)
    BoxWithConstraints(modifier = modifier.clipToBounds().background(tokens.background)) {
        sky.window = Size(maxWidth.value, maxHeight.value)
        SolarMapCanvas(art, sky, news, clock.seconds, sphere, stationLabel)
        SolarTargets(sky, state, here, news.known, ships, sphere, stationLabel) { pick = it }
        MapTitle(onBack, Modifier.align(Alignment.TopStart))
        MissionsButton(
            count = state.shipping.shipments.size,
            onClick = { showMissions = true },
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
        )
        ZoomButtons(sky, Modifier.align(Alignment.BottomEnd).padding(10.dp))
        SolarOverlays(
            pick = pick, requestTarget = requestTarget, requestStation = requestStation,
            showMissions = showMissions, here = here, atStation = atDysonStation, state = state,
            onAction = onAction,
            onViewHere = {
                pick = null
                onBack()
            },
            onTravel = { destination ->
                pick = null
                onTravel(destination)
            },
            onTravelToStation = onTravelToStation,
            onRequestResources = { destination ->
                pick = null
                requestStation = false
                requestTarget = destination
            },
            onRequestStation = {
                pick = null
                requestTarget = null
                requestStation = true
            },
            onClosePick = { pick = null },
            onCloseRequest = {
                requestTarget = null
                requestStation = false
            },
            onCloseMissions = { showMissions = false }
        )
    }
}

private fun skyNews(
    state: GameState,
    here: BodyId,
    ships: List<ShipOnMap>,
    pick: SkyPick?,
    atStation: Boolean
): SkyNews =
    SkyNews(
        here = here,
        landed = state.bodies.values.filter { it.unlocked && it.id != BodyId.EARTH }.map { it.id }.toSet(),
        known = knownWorlds(state),
        ships = ships,
        pickedShip = (pick as? SkyPick.Ship)?.id,
        sphere = DysonSphere.built(state),
        stationDeployed = state.dysonStation.deployed,
        isConstructing = state.dysonStation.activeBuild != null,
        atStation = atStation
    )

@Composable
private fun SolarMapCanvas(
    art: com.orbitfoundry.ui.scene.JourneyArt?,
    sky: SkyState,
    news: SkyNews,
    seconds: Float,
    sphere: String,
    stationLabel: String
) {
    val tokens = LocalOrbitColors.current
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val style = MaterialTheme.typography.labelMedium
    val names = BodyId.entries.associateWith { stringResource(worldNameRes(it)) }
    val unknown = stringResource(R.string.world_unknown)
    val giant = stringResource(R.string.world_jupiter)
    val fontScale = LocalDensity.current.fontScale
    Canvas(modifier = Modifier.fillMaxSize().skyGestures(sky)) {
        scale(density, Offset.Zero) {
            drawSolarSystem(art, sky.view, news, tokens, seconds) { name, spot ->
                val label =
                    when (name) {
                        is SkyName.World -> names.getValue(name.world)
                        SkyName.Giant -> giant
                        SkyName.Sphere -> sphere
                        SkyName.Station -> stationLabel
                        SkyName.Unknown -> unknown
                    }
                val text = measurer.measure(label, style, softWrap = false, density = Density(1f, fontScale))
                val bright = name is SkyName.World || name == SkyName.Station
                drawText(
                    text,
                    if (bright) tokens.onBackground else tokens.onSurfaceMuted,
                    Offset(spot.x - text.size.width / 2f, spot.y)
                )
            }
        }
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
    stationLabel: String,
    onPick: (SkyPick) -> Unit
) {
    if (state.dysonStation.deployed) {
        SkyTarget(stationLabel, OrbitTestTags.skyTarget("station"), sky, { it.station to it.stationRadius }) {
            onPick(SkyPick.Station)
        }
        SkyTarget(sphere, OrbitTestTags.skyTarget("sphere"), sky, { it.sun to 0f }) { onPick(SkyPick.Station) }
    } else if (state.journey.isKnown(ProjectId.DYSON_RING)) {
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

/** Earth and the Moon can be seen from home. */
internal fun knownWorlds(state: GameState): Set<BodyId> =
    setOf(BodyId.EARTH, BodyId.MOON) + farLandings.filterValues { state.journey.isKnown(it) }.keys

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
