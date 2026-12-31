package com.orbitfoundry.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.util.lerp
import com.orbitfoundry.app.viewmodel.LaunchInProgress
import com.orbitfoundry.ui.canvas.rememberSceneClock
import com.orbitfoundry.ui.scene.BeltPlan
import com.orbitfoundry.ui.scene.BeltTraffic
import com.orbitfoundry.ui.scene.GrowthMoment
import com.orbitfoundry.ui.scene.LaunchFlight
import com.orbitfoundry.ui.scene.LaunchMoment
import com.orbitfoundry.ui.scene.SceneCamera
import com.orbitfoundry.ui.scene.SceneLayout
import com.orbitfoundry.ui.scene.SceneMotion
import com.orbitfoundry.ui.scene.SceneText
import com.orbitfoundry.ui.scene.SceneTools
import com.orbitfoundry.ui.scene.SceneView
import com.orbitfoundry.ui.scene.ShipTraffic
import com.orbitfoundry.ui.scene.drawSceneLife
import com.orbitfoundry.ui.scene.drawSceneSky
import com.orbitfoundry.ui.scene.drawTerrain
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.scene.rememberSceneArt
import com.orbitfoundry.ui.theme.LocalOrbitColors

private const val CAMERA_MS = 420
private const val MS_PER_SEC = 1_000f

/** The camera in dp, kept valid for the size of the window and the part of it that no panel covers. */
@Stable
internal class SceneCameraState {
    var scene by mutableStateOf(Size.Zero)
    var visible by mutableStateOf(Size.Zero)
    private var wanted by mutableStateOf(SceneCamera())

    val shown: SceneCamera
        get() = SceneCamera.clamp(wanted, scene, visible)

    fun pan(by: Offset) {
        val from = shown
        wanted = SceneCamera.clamp(from.copy(offset = from.offset + by), scene, visible)
    }

    fun zoom(
        factor: Float,
        pivot: Offset
    ) {
        wanted = SceneCamera.zoom(shown, factor, pivot, scene, visible)
    }

    fun jumpTo(target: SceneCamera) {
        wanted = target
    }

    suspend fun glideTo(target: SceneCamera) {
        val start = shown
        animate(0f, 1f, animationSpec = tween(CAMERA_MS, easing = FastOutSlowInEasing)) { part, _ ->
            wanted =
                SceneCamera(lerp(start.scale, target.scale, part), lerp(start.offset, target.offset, part))
        }
    }
}

/** The sky and the land. */
@Composable
internal fun SceneBackdrop(
    view: SceneView,
    layout: SceneLayout,
    camera: SceneCameraState
) {
    val openDistricts = remember(view.districts) { view.districts.filter { it.isOpen }.map { it.id }.toSet() }
    // The ground is a lot of drawing that rarely changes. The outer layer keeps the finished picture, so what moves
    // in front of it costs nothing here. The inner one keeps the drawing itself while the camera moves.
    val keepPicture = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    val light = view.light
    val journey by rememberJourneyArt()
    // By day and at night the land looks the same for a long time, so it keeps its picture while the sky moves on.
    val lightOnLand = remember(view.world, light.inSteps()) { light }
    StillCanvas(camera) { drawSceneSky(layout, light, journey) }
    StillCanvas(camera, keepPicture) { drawTerrain(view.world, layout, openDistricts, lightOnLand) }
}

/** Something that doesn't move by itself, only with the camera. */
@Composable
internal fun StillCanvas(
    camera: SceneCameraState,
    modifier: Modifier = Modifier,
    draw: DrawScope.() -> Unit
) {
    Canvas(
        modifier =
            Modifier.fillMaxSize().then(modifier).graphicsLayer {
                val shown = camera.shown
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = shown.scale
                scaleY = shown.scale
                translationX = shown.offset.x * this.density
                translationY = shown.offset.y * this.density
            }
    ) {
        scale(this.density, pivot = Offset.Zero, block = draw)
    }
}

@Composable
internal fun SceneLifeCanvas(
    view: SceneView,
    layout: SceneLayout,
    camera: SceneCameraState,
    textScale: Float,
    launch: State<LaunchMoment?>?,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val art by rememberSceneArt(view.silo.isModern)
    val journey by rememberJourneyArt()
    val plan = remember(layout, view.connectedPads) { BeltPlan.of(layout, view.connectedPads) }
    val traffic = remember(plan) { BeltTraffic(plan) }
    DisposableEffect(traffic, view.routes) {
        traffic.show(view.routes)
        onDispose {}
    }
    val ships = remember(view.world) { ShipTraffic() }
    DisposableEffect(ships, view.ships) {
        ships.show(view.ships)
        onDispose {}
    }
    val activity = view.buildings.map { it?.activity ?: 0f }
    val clock =
        rememberSceneClock(activity) { seconds ->
            traffic.advance(seconds)
            ships.advance(seconds)
        }
    val measurer = rememberTextMeasurer(cacheSize = 48)
    val style = MaterialTheme.typography.labelSmall
    val fontScale = LocalDensity.current.fontScale
    val text = remember(measurer, style, fontScale, textScale) { SceneText(measurer, style, fontScale, textScale) }
    val growth = rememberGrowth(view)
    Canvas(modifier = modifier) {
        val shown = camera.shown
        val pxPerDp = density
        withTransform({
            translate(shown.offset.x * pxPerDp, shown.offset.y * pxPerDp)
            scale(shown.scale * pxPerDp, shown.scale * pxPerDp, Offset.Zero)
        }) {
            val motion = SceneMotion(clock, growth.value, launch?.value)
            drawSceneLife(layout, view, motion, SceneTools(art, journey, plan, traffic, ships, text, tokens))
        }
    }
}

/** Sparks and builder drones around a building that was just built or raised. The silo counts as the last one. */
@Composable
private fun rememberGrowth(view: SceneView): State<GrowthMoment?> {
    val growth = remember { mutableStateOf<GrowthMoment?>(null) }
    val levels = view.buildings.map { it?.level ?: 0 } + view.silo.level
    var before by remember { mutableStateOf(levels) }
    LaunchedEffect(levels) {
        val grown = levels.indices.singleOrNull { levels[it] > before.getOrElse(it) { 0 } }
        before = levels
        if (grown != null) {
            val pad = grown.takeIf { it < levels.lastIndex }
            val seconds = GrowthMoment.DURATION_MS / MS_PER_SEC
            Animatable(0f).animateTo(seconds, tween(GrowthMoment.DURATION_MS, easing = LinearEasing)) {
                growth.value = GrowthMoment(pad, value)
            }
        }
        growth.value = null
    }
    return growth
}

/** Plays the launch once from beginning to end, then says that it has been seen. */
@Composable
internal fun rememberLaunch(
    launch: LaunchInProgress?,
    onShown: () -> Unit
): State<LaunchMoment?> {
    val moment = remember { mutableStateOf<LaunchMoment?>(null) }
    val latestShown by rememberUpdatedState(onShown)
    LaunchedEffect(launch) {
        if (launch != null) {
            Animatable(0f).animateTo(1f, tween(LaunchFlight.DURATION_MS, easing = LinearEasing)) {
                moment.value = LaunchMoment(launch.project, launch.reachedGoal, value)
            }
            latestShown()
        }
        moment.value = null
    }
    return moment
}
