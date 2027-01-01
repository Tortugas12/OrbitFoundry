package com.orbitfoundry.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.app.viewmodel.Voyage
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameClock
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.JourneyState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.ui.canvas.rememberSceneClock
import com.orbitfoundry.ui.scene.BuildingPictures
import com.orbitfoundry.ui.scene.LunarLight
import com.orbitfoundry.ui.scene.MarsLight
import com.orbitfoundry.ui.scene.SceneGeometry
import com.orbitfoundry.ui.scene.Trip
import com.orbitfoundry.ui.scene.VoyageFilm
import com.orbitfoundry.ui.scene.VoyageStage
import com.orbitfoundry.ui.scene.crewShipPlace
import com.orbitfoundry.ui.scene.drawCrewShip
import com.orbitfoundry.ui.scene.drawCrossing
import com.orbitfoundry.ui.scene.drawFireworks
import com.orbitfoundry.ui.scene.drawFlag
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.floor

private const val MS_PER_SEC = 1_000f
private const val FLAG_SEC = 2.2f
private const val VEIL_MS = 450
private const val FIRST_LIGHT = 0.06f
private const val FIRST_MORNING = 9.5f
private const val LOW_WINDOW = 480f
private const val LOW_CARD_SHARE = 0.48f
private val captionColor = Color(0xFFF1F5F9)
private val captionBack = Color(0x99070B1F)

/** Everything about the trip that changes from frame to frame. Read it only while drawing. */
private class Projector(
    val voyage: Voyage,
    val time: Animatable<Float, *>
) {
    val film = VoyageFilm(voyage.isFirst)

    val moment
        get() = film.at(time.value)
}

/**
 * The way from one world to another: a ship lifts off, crosses space and lands. The first trip to a world is longer and
 * ends with a celebration. Any tap or key skips ahead, but never past the celebration.
 */
@Composable
internal fun VoyageScreen(
    uiState: OrbitUiState,
    voyage: Voyage,
    displayScale: Float,
    isWaiting: Boolean,
    onTouchdown: () -> Unit,
    onDone: () -> Unit
) {
    val projector = remember(voyage) { Projector(voyage, Animatable(0f)) }
    var isSkipped by remember(voyage) { mutableStateOf(false) }
    val latestTouchdown by rememberUpdatedState(onTouchdown)
    val latestDone by rememberUpdatedState(onDone)
    val stage by remember(projector) { derivedStateOf { projector.moment.stage } }
    val focus = remember { FocusRequester() }
    // Decoded while the ship is on its way, so that the other world is there when it arrives.
    val pictures = listOf(voyage.from, voyage.to).associateWith { rememberPictures(uiState.gameState.body(it)) }
    LaunchedEffect(projector, isWaiting, isSkipped) {
        val end = projector.film.seconds
        if (isWaiting || projector.time.value >= end) return@LaunchedEffect
        if (isSkipped) {
            projector.time.snapTo(end)
        } else {
            val left = ((end - projector.time.value) * MS_PER_SEC).toInt()
            projector.time.animateTo(end, tween(left, easing = LinearEasing))
        }
        latestTouchdown()
        if (!voyage.isFirst) latestDone()
    }
    LaunchedEffect(voyage) { focus.requestFocus() }
    BackHandler { isSkipped = true }
    val from = stringResource(worldInTextRes(voyage.from))
    val to = stringResource(worldInTextRes(voyage.to))
    val description = stringResource(R.string.voyage_description, from, to)
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .background(Color.Black)
                .testTag(OrbitTestTags.VOYAGE)
                .focusRequester(focus)
                .skipOnKey(isEnabled = stage != VoyageStage.ARRIVED) { isSkipped = true }
                .focusable()
                .pointerInput(voyage) { detectTapGestures { isSkipped = true } }
                .semantics { contentDescription = description }
    ) {
        if (stage == VoyageStage.SPACE) {
            SpaceShot(projector, voyage.trip(uiState.gameState))
        } else {
            val world = if (stage == VoyageStage.LIFTOFF) voyage.from else voyage.to
            WorldShot(uiState.watching(world), projector, pictures.getValue(world), stage)
        }
        Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = projector.film.fade(projector.moment)) }
        ScaledDisplay(displayScale) {
            if (stage == VoyageStage.ARRIVED && voyage.isFirst) {
                Arrival(uiState.gameState, voyage.to, onDone)
            } else {
                Captions(projector, to) { isSkipped = true }
            }
        }
    }
}

/** The film of a trip ends in the dark, and the factory comes out of it. It never stands in the way of a finger. */
@Composable
internal fun ArrivalVeil(isTravelling: Boolean) {
    val darkness = remember { Animatable(0f) }
    LaunchedEffect(isTravelling) {
        if (isTravelling) darkness.snapTo(1f) else darkness.animateTo(0f, tween(VEIL_MS, easing = LinearEasing))
    }
    if (!isTravelling) Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = darkness.value) }
}

private val skipKeys = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.Escape, Key.DirectionCenter)

internal fun Modifier.skipOnKey(
    isEnabled: Boolean,
    onSkip: () -> Unit
): Modifier =
    onKeyEvent {
        val skips = isEnabled && it.key in skipKeys
        if (skips && it.type == KeyEventType.KeyDown) onSkip()
        skips
    }

private fun Voyage.trip(state: GameState) = Trip(from, to, newestWorld(state))

/** The same game seen from another world, with nothing selected. */
private fun OrbitUiState.watching(world: BodyId): OrbitUiState =
    copy(selectedBody = world, selectedPad = null, selectedDistrict = null, isSiloSelected = false)

@Composable
private fun SpaceShot(
    projector: Projector,
    trip: Trip
) {
    val clock = rememberSceneClock(emptyList())
    val art by rememberJourneyArt()
    Canvas(Modifier.fillMaxSize()) {
        val sizeInDp = size / density
        scale(density, Offset.Zero) {
            art?.let {
                drawCrossing(it, trip, projector.moment, sizeInDp, clock.seconds)
            }
        }
    }
}

/** One world as it really is right now, with the crew's ship taking off or coming down. */
@Composable
private fun WorldShot(
    uiState: OrbitUiState,
    projector: Projector,
    pictures: BuildingPictures,
    stage: VoyageStage
) {
    val body = uiState.gameState.body(uiState.selectedBody)
    val isFirst = projector.voyage.isFirst
    // The crew uses its own spot on the horizon, except at home while a project stands there.
    val isSpotTaken = !isFirst && body.id == BodyId.EARTH && projectSite(uiState.gameState)?.isInOrbit == false
    val pad = body.pads.firstOrNull { it.activeType == ModuleType.LAUNCH_PAD }?.index.takeIf { isSpotTaken }
    val whole = rememberSceneView(uiState, pictures)
    val art by rememberJourneyArt()
    val light = whole.light
    // Skipping ahead must not make the first crew land in the dark.
    val shownLight =
        when {
            isFirst && light is LunarLight -> LunarLight(maxOf(light.phase, FIRST_LIGHT))
            isFirst && light is MarsLight -> MarsLight(FIRST_MORNING)
            else -> light
        }
    val view =
        whole.copy(
            light = shownLight,
            showsMarks = false,
            site = whole.site.takeIf { pad != null },
            camp = whole.camp?.copy(hasLander = false).takeIf { !isFirst },
            ships = whole.ships.filter { pad == null || it.pad != pad }
        )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val size = Size(maxWidth.value, maxHeight.value)
        val layout = remember(view.world, size) { SceneGeometry.layout(view.world, size) }
        val ground = remember(layout, pad) { crewShipPlace(layout, pad) }
        val camera =
            remember(view.world) {
                SceneCameraState().also {
                    it.scene = size
                    it.visible = size
                    it.jumpTo(projector.film.camera(projector.moment, ground, size))
                }
            }
        camera.scene = size
        camera.visible = size
        LaunchedEffect(camera, ground, size) {
            snapshotFlow { projector.film.camera(projector.moment, ground, size) }.collect { camera.jumpTo(it) }
        }
        SceneBackdrop(view, layout, camera)
        SceneLifeCanvas(view, layout, camera, textScale = 1f, launch = null, modifier = Modifier.fillMaxSize())
        if (stage == VoyageStage.ARRIVED && isFirst) {
            SceneCanvas(camera) { seconds ->
                drawFireworks(layout, seconds)
                art?.let { drawFlag(it, ground, (seconds / FLAG_SEC).coerceIn(0f, 1f)) }
            }
        }
        val trip = projector.voyage.trip(uiState.gameState)
        SceneCanvas(camera) { seconds ->
            art?.let { drawCrewShip(it, projector.film, projector.moment, trip, ground, seconds) }
        }
    }
}

/** Draws in the scene's own dp and is told how many seconds it has been there. */
@Composable
private fun SceneCanvas(
    camera: SceneCameraState,
    draw: DrawScope.(Float) -> Unit
) {
    val clock = rememberSceneClock(emptyList())
    Canvas(Modifier.fillMaxSize()) {
        val shown = camera.shown
        val pxPerDp = density
        withTransform({
            translate(shown.offset.x * pxPerDp, shown.offset.y * pxPerDp)
            scale(shown.scale * pxPerDp, shown.scale * pxPerDp, Offset.Zero)
        }) { draw(clock.seconds) }
    }
}

@Composable
private fun Captions(
    projector: Projector,
    goal: String,
    onSkip: () -> Unit
) {
    val countdown by remember(projector) { derivedStateOf { projector.film.countdown(projector.moment) } }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        countdown?.let {
            Text(text = it.toString(), fontSize = 72.sp, fontWeight = FontWeight.Bold, color = captionColor)
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = stringResource(R.string.voyage_next_stop, goal),
            style = MaterialTheme.typography.titleMedium,
            color = captionColor,
            modifier = Modifier.background(captionBack, shape).padding(horizontal = 16.dp, vertical = 8.dp)
        )
        TextButton(
            onClick = onSkip,
            colors = ButtonDefaults.textButtonColors(containerColor = captionBack, contentColor = captionColor),
            modifier = Modifier.testTag(OrbitTestTags.VOYAGE_SKIP_BTN)
        ) {
            Text(
                text = stringResource(R.string.voyage_skip),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

private fun JourneyState.launches(): Int =
    projects.filterKeys { Projects.def(it).hasLaunch }.values.sumOf { it.shortFlights + if (it.isDone) 1 else 0 }

@Composable
private fun Arrival(
    state: GameState,
    world: BodyId,
    onStart: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // In a low window the card stands beside the lander instead of in front of it.
        val isLow = maxHeight.value < LOW_WINDOW && maxWidth > maxHeight
        val place = if (isLow) Alignment.CenterEnd else Alignment.BottomCenter
        val width = if (isLow) maxWidth * LOW_CARD_SHARE else 492.dp
        ArrivalCard(state, world, onStart, Modifier.align(place).widthIn(max = width))
    }
}

/** What it took to get here, and what the crew has brought along. */
@Composable
private fun ArrivalCard(
    state: GameState,
    world: BodyId,
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(20.dp)
    val name = stringResource(worldInTextRes(world))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        modifier =
            modifier
                .padding(16.dp)
                .background(tokens.surface.copy(alpha = 0.94f), shape)
                .border(2.dp, tokens.warningAmber, shape)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.arrival_title, name),
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.onSurface,
            textAlign = TextAlign.Center,
            modifier =
                Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                }
        )
        ArrivalText(stringResource(R.string.arrival_text))
        ArrivalText(journeyStats(state))
        ArrivalText(cargoText(state, state.body(world)))
        Button(
            onClick = onStart,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = tokens.warningAmber, contentColor = tokens.onWarm),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(OrbitTestTags.ARRIVAL_BTN)
        ) {
            Text(stringResource(R.string.arrival_start), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun journeyStats(state: GameState): String {
    val buildings = state.bodies.values.flatMap { it.pads }.filter { it.activeType != null }
    val day = GameClock.of(state.simTimeSec).day
    return stringResource(R.string.arrival_stats, day, buildings.sumOf { it.level }, state.journey.launches())
}

@Composable
internal fun ArrivalText(text: String) =
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalOrbitColors.current.onSurface,
        textAlign = TextAlign.Center
    )

@Composable
private fun cargoText(
    state: GameState,
    body: BodyState
): String {
    val mode = state.settings.numberFormatMode
    val goods =
        body.stockpiles.filterValues { it >= 1.0 }.map { (resource, amount) ->
            "${NumberFormatter.format(floor(amount), mode)} ${stringResource(resourceNameRes(resource))}"
        }
    val list = goods.joinToString(stringResource(R.string.list_separator))
    return stringResource(R.string.arrival_cargo, list, stringResource(moduleNameRes(ModuleType.SOLAR_ARRAY)))
}
