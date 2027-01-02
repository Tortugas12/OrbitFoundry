package com.orbitfoundry.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

private const val MS_PER_SEC = 1_000f

/** How much more power the parts give that are at the Sun. */
internal fun spherePower(state: GameState): String = NumberFormatter.formatPercent(DysonSphere.powerFactor(state) - 1.0)

/**
 * A Dyson Sphere part flies from the Solar Construction Station to the Sun and locks onto the megastructure.
 * For the final Sphere Core, it pauses after docking so the player can tap "Ignite Dyson Sphere" to trigger
 * the 3-act Triumph -> Overload Surge -> Alien Rift cliffhanger.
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
    var hasIgnited by remember(part) { mutableStateOf(false) }
    val isOver by remember(film) { derivedStateOf { film.isLast && time.value >= film.seconds } }
    val waitingForIgnite by remember(film, hasIgnited) {
        derivedStateOf { film.isLast && !hasIgnited && !isSkipped && time.value >= film.igniteHoldSec }
    }
    val focus = remember { FocusRequester() }
    SphereTimelineEffect(film, time, isWaiting, isSkipped, hasIgnited, onDone)
    LaunchedEffect(film) { focus.requestFocus() }
    BackHandler { if (isOver) onDone() else isSkipped = true }

    val description = stringResource(R.string.sphere_film_description, stringResource(projectNameRes(part)))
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
                .pointerInput(part, waitingForIgnite) {
                    detectTapGestures { if (!waitingForIgnite) isSkipped = true }
                }.semantics { contentDescription = description }
    ) {
        FilmPicture(state, part, film, time)
        ScaledDisplay(displayScale) {
            if (isOver) {
                ToBeContinuedCard(state, onDone)
            } else {
                FinaleStageOverlay(
                    part = part,
                    isLast = film.isLast,
                    moment = film.at(time.value),
                    timeSec = time.value,
                    waitingForIgnite = waitingForIgnite,
                    onIgnite = { hasIgnited = true },
                    onSkip = { isSkipped = true }
                )
            }
        }
    }
}

@Composable
private fun SphereTimelineEffect(
    film: SphereFilm,
    time: Animatable<Float, *>,
    isWaiting: Boolean,
    isSkipped: Boolean,
    hasIgnited: Boolean,
    onDone: () -> Unit
) {
    val latestDone by rememberUpdatedState(onDone)
    LaunchedEffect(film, isWaiting, isSkipped, hasIgnited) {
        if (isWaiting) return@LaunchedEffect
        if (isSkipped) {
            time.snapTo(film.seconds)
            if (!film.isLast) latestDone()
            return@LaunchedEffect
        }
        val target = if (film.isLast && !hasIgnited) film.igniteHoldSec else film.seconds
        if (time.value < target) {
            val left = ((target - time.value) * MS_PER_SEC).toInt().coerceAtLeast(1)
            time.animateTo(target, tween(left, easing = LinearEasing))
        }
        if (!film.isLast && time.value >= film.seconds) latestDone()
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
    }
}
