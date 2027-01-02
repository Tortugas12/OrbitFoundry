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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.ui.canvas.rememberSceneClock
import com.orbitfoundry.ui.scene.SphereFilm
import com.orbitfoundry.ui.scene.drawSphereFilm
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.theme.LocalOrbitColors

private const val MS_PER_SEC = 1_000f
private val captionColor = Color(0xFFF1F5F9)
private val captionBack = Color(0x99070B1F)

/** How much more power the parts give that are at the Sun. */
internal fun spherePower(state: GameState): String = NumberFormatter.formatPercent(DysonSphere.powerFactor(state) - 1.0)

/**
 * A part of the Dyson Sphere flies to the Sun. The last one switches it on, and that film ends with a card that stays
 * until the player goes on. Any tap or key skips ahead.
 */
@Composable
internal fun SphereScreen(
    state: GameState,
    part: ProjectId,
    displayScale: Float,
    isWaiting: Boolean,
    onDone: () -> Unit
) {
    val film = remember(part) { SphereFilm(isLast = part == ProjectId.DYSON_CORE) }
    val time = remember(part) { Animatable(0f) }
    var isSkipped by remember(part) { mutableStateOf(false) }
    val latestDone by rememberUpdatedState(onDone)
    val hasArrived by remember(film) { derivedStateOf { film.at(time.value).way >= 1f } }
    val isOver by remember(film) { derivedStateOf { film.isLast && time.value >= film.seconds } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(film, isWaiting, isSkipped) {
        if (isWaiting) return@LaunchedEffect
        if (time.value < film.seconds) {
            if (isSkipped) {
                time.snapTo(film.seconds)
            } else {
                val left = ((film.seconds - time.value) * MS_PER_SEC).toInt().coerceAtLeast(1)
                time.animateTo(film.seconds, tween(left, easing = LinearEasing))
            }
        }
        if (!film.isLast) latestDone()
    }
    LaunchedEffect(film) { focus.requestFocus() }
    BackHandler { if (isOver) latestDone() else isSkipped = true }
    val name = stringResource(projectNameRes(part))
    val description = stringResource(R.string.sphere_film_description, name)
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .background(Color.Black)
                .testTag(OrbitTestTags.SPHERE_FILM)
                .focusRequester(focus)
                .skipOnKey(isEnabled = !isOver) { isSkipped = true }
                .focusable()
                .pointerInput(part) { detectTapGestures { isSkipped = true } }
                .semantics { contentDescription = description }
    ) {
        FilmPicture(state, part, film, time)
        ScaledDisplay(displayScale) {
            if (isOver) {
                ToBeContinued(state, onDone)
            } else {
                FilmCaption(part, hasArrived) { isSkipped = true }
            }
        }
    }
}

@Composable
private fun FilmPicture(
    state: GameState,
    part: ProjectId,
    film: SphereFilm,
    time: Animatable<Float, *>
) {
    val clock = rememberSceneClock(emptyList())
    val art by rememberJourneyArt()
    val before = remember(state.journey, part) { DysonSphere.built(state) - part }
    val from = Projects.def(part).district.bodyId
    Canvas(Modifier.fillMaxSize()) {
        val sizeInDp = size / density
        val moment = film.at(time.value)
        scale(density, Offset.Zero) {
            art?.let { drawSphereFilm(it, part, from, before, moment, sizeInDp, clock.seconds) }
        }
        drawRect(Color.Black, alpha = moment.darkness)
    }
}

@Composable
private fun FilmCaption(
    part: ProjectId,
    hasArrived: Boolean,
    onSkip: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val name = stringResource(projectNameRes(part))
    val gain = NumberFormatter.formatPercent(DysonSphere.POWER_PER_PART)
    val text =
        if (hasArrived) {
            stringResource(R.string.sphere_part_works, name, gain)
        } else {
            stringResource(R.string.sphere_part_flies, name)
        }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = captionColor,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .background(captionBack, shape)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
        )
        TextButton(
            onClick = onSkip,
            colors = ButtonDefaults.textButtonColors(containerColor = captionBack, contentColor = captionColor),
            modifier = Modifier.testTag(OrbitTestTags.VOYAGE_SKIP_BTN)
        ) {
            Text(stringResource(R.string.voyage_skip), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The end of the home solar system, for now. Everything the player has built goes on behind it. */
@Composable
private fun ToBeContinued(
    state: GameState,
    onDone: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(20.dp)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.BottomCenter) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 492.dp)
                    .padding(16.dp)
                    .background(tokens.surface.copy(alpha = 0.94f), shape)
                    .border(2.dp, tokens.warningAmber, shape)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
                    .testTag(OrbitTestTags.TO_BE_CONTINUED),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.finale_title),
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.onSurface,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    }
            )
            ArrivalText(stringResource(R.string.finale_text))
            ArrivalText(journeyStats(state))
            ArrivalText(stringResource(R.string.finale_safe, spherePower(state)))
            Button(
                onClick = onDone,
                shape = RoundedCornerShape(14.dp),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = tokens.warningAmber,
                        contentColor = tokens.onWarm
                    ),
                modifier =
                    Modifier.heightIn(
                        min = 48.dp
                    ).fillMaxWidth().focusRequester(focus).testTag(OrbitTestTags.FINALE_BTN)
            ) {
                Text(stringResource(R.string.finale_back), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
