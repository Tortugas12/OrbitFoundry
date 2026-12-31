package com.orbitfoundry.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.orbitfoundry.app.viewmodel.LaunchInProgress
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.ui.canvas.rememberSceneClock
import com.orbitfoundry.ui.components.HoverTooltipCard
import com.orbitfoundry.ui.scene.BeltPlan
import com.orbitfoundry.ui.scene.BeltTraffic
import com.orbitfoundry.ui.scene.GrowthMoment
import com.orbitfoundry.ui.scene.LaunchFlight
import com.orbitfoundry.ui.scene.LaunchMoment
import com.orbitfoundry.ui.scene.SceneCamera
import com.orbitfoundry.ui.scene.SceneGeometry
import com.orbitfoundry.ui.scene.SceneLayout
import com.orbitfoundry.ui.scene.SceneMotion
import com.orbitfoundry.ui.scene.SceneText
import com.orbitfoundry.ui.scene.SceneTools
import com.orbitfoundry.ui.scene.SceneView
import com.orbitfoundry.ui.scene.drawSceneLife
import com.orbitfoundry.ui.scene.drawSceneSky
import com.orbitfoundry.ui.scene.drawTerrain
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.scene.rememberSceneArt
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

private const val CAMERA_MS = 420
private const val MS_PER_SEC = 1_000f

/** What the scene tells the game. */
internal class SceneActions(
    val onPad: (Int) -> Unit,
    val onDistrict: (DistrictId) -> Unit,
    val onSilo: () -> Unit,
    /** Null for the common silo. */
    val onQuickUpgrade: (Int?) -> Unit,
    val onSky: () -> Unit,
    val onProject: () -> Unit,
    val onLaunchShown: () -> Unit,
    val onZoomedIn: (Boolean) -> Unit
)

/** What the view should show. A new value moves the camera there; after that the player may look elsewhere. */
internal data class SceneFocus(
    val district: DistrictId?,
    val isOnSilo: Boolean,
    val overviewRequests: Int,
    /** The strip at the top of the window that the goal and the way back need, in dp. */
    val topInset: Float
)

/** The camera in dp, kept valid for the size of the window and the part of it that no panel covers. */
@Stable
private class SceneCameraState {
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

    suspend fun glideTo(target: SceneCamera) {
        val start = shown
        animate(0f, 1f, animationSpec = tween(CAMERA_MS, easing = FastOutSlowInEasing)) { part, _ ->
            wanted =
                SceneCamera(lerp(start.scale, target.scale, part), lerp(start.offset, target.offset, part))
        }
    }
}

@Composable
internal fun PlanetScene(
    bodyId: BodyId,
    view: SceneView,
    labels: SceneLabels,
    focus: SceneFocus,
    covered: Offset,
    displayScale: Float,
    launch: LaunchInProgress?,
    actions: SceneActions,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds().testTag(OrbitTestTags.SCENE)) {
        val size = Size(maxWidth.value, maxHeight.value)
        val layout = remember(bodyId, size) { SceneGeometry.layout(bodyId, size) }
        val camera = remember { SceneCameraState() }
        val visible = Size(size.width - covered.x, size.height - covered.y)
        camera.scene = size
        camera.visible = visible
        CameraMoves(camera, layout, focus, visible, actions)

        val latestActions by rememberUpdatedState(actions)
        val latestLayout by rememberUpdatedState(layout)
        val latestView by rememberUpdatedState(view)
        var pointer by remember { mutableStateOf<Offset?>(null) }
        val openDistricts = remember(view.districts) { view.districts.filter { it.isOpen }.map { it.id }.toSet() }

        // The ground is a lot of drawing that rarely changes. The outer layer keeps the finished picture, so what moves
        // in front of it costs nothing here. The inner one keeps the drawing itself while the camera moves.
        val keepPicture = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        val light = view.light
        val journey by rememberJourneyArt()
        // By day and at night the land looks the same for a long time, so it keeps its picture while the sky moves on.
        val lightOnLand = remember(light?.inSteps()) { light }
        StillCanvas(camera) { drawSceneSky(layout, light, journey, tokens) }
        StillCanvas(camera, keepPicture) { drawTerrain(bodyId, layout, openDistricts, lightOnLand, tokens) }
        SceneLifeCanvas(
            view = view,
            layout = layout,
            camera = camera,
            textScale = displayScale,
            launch = rememberLaunch(launch, latestActions.onLaunchShown),
            modifier =
                Modifier.fillMaxSize().pointerInput(camera) {
                    val toDp = 1f / this.density

                    fun scenePoint(px: Offset) = camera.shown.toScene(px * toDp)
                    detectCanvasGestures(
                        CanvasGestureHandlers(
                            onTap = { latestActions.hit(latestLayout, latestView, scenePoint(it), camera.shown.scale) },
                            onSecondaryTap = { at ->
                                val spot = scenePoint(at)
                                val pad = SceneGeometry.padAt(latestLayout, spot, camera.shown.scale)
                                val isBuilding =
                                    if (pad == null) {
                                        SceneGeometry.isSiloAt(latestLayout, spot)
                                    } else {
                                        latestView.buildings[pad] != null
                                    }
                                if (isBuilding) latestActions.onQuickUpgrade(pad)
                            },
                            onHover = { pointer = it },
                            onPan = { camera.pan(it * toDp) },
                            onZoom = { factor, at -> camera.zoom(factor, at * toDp) }
                        )
                    )
                }
        )
        SceneTargets(layout, camera, view, labels, actions)
        pointer?.let { at ->
            val spot = camera.shown.toScene(at / density.density)
            val label =
                SceneGeometry.padAt(layout, spot, camera.shown.scale)?.let { labels.pads[it] }
                    ?: labels.silo.takeIf { SceneGeometry.isSiloAt(layout, spot) }
            if (label != null) {
                ScaledDisplay(displayScale) {
                    HoverTooltipCard(label.title, label.place, label.hint, Modifier.tooltipNear(at))
                }
            }
        }
    }
}

/** Something that doesn't move by itself, only with the camera. */
@Composable
private fun StillCanvas(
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

private fun SceneActions.hit(
    layout: SceneLayout,
    view: SceneView,
    point: Offset,
    scale: Float
) {
    val pad = SceneGeometry.padAt(layout, point, scale)
    val district = SceneGeometry.districtAt(layout, point)
    when {
        pad != null -> onPad(pad)
        SceneGeometry.isSiloAt(layout, point) -> onSilo()
        district != null -> onDistrict(district)
        view.site != null && layout.site.contains(point) -> onProject()
        point.y < layout.horizonY -> onSky()
    }
}

@Composable
private fun CameraMoves(
    camera: SceneCameraState,
    layout: SceneLayout,
    focus: SceneFocus,
    visible: Size,
    actions: SceneActions
) {
    val latestActions by rememberUpdatedState(actions)
    var overviewSeen by remember { mutableStateOf(focus.overviewRequests) }
    LaunchedEffect(focus, layout, visible) {
        val whole = Rect(Offset.Zero, layout.size)
        if (focus.overviewRequests != overviewSeen) {
            overviewSeen = focus.overviewRequests
            camera.glideTo(SceneCamera.focusOn(whole, layout.size, visible).copy(scale = SceneCamera.MIN_SCALE))
        } else if (focus.district != null) {
            camera.glideTo(
                SceneCamera.focusOn(layout.plot(focus.district).bounds, layout.size, visible, focus.topInset)
            )
        } else if (focus.isOnSilo) {
            camera.glideTo(SceneCamera.focusOn(layout.silo, layout.size, visible, focus.topInset))
        }
    }
    LaunchedEffect(camera) {
        snapshotFlow { camera.shown.isZoomedIn }.distinctUntilChanged().collectLatest { latestActions.onZoomedIn(it) }
    }
}

@Composable
private fun SceneLifeCanvas(
    view: SceneView,
    layout: SceneLayout,
    camera: SceneCameraState,
    textScale: Float,
    launch: State<LaunchMoment?>,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val art by rememberSceneArt()
    val journey by rememberJourneyArt()
    val plan = remember(layout, view.connectedPads) { BeltPlan.of(layout, view.connectedPads) }
    val traffic = remember(plan) { BeltTraffic(plan) }
    DisposableEffect(traffic, view.routes) {
        traffic.show(view.routes)
        onDispose {}
    }
    val activity = view.buildings.map { it?.activity ?: 0f }
    val clock = rememberSceneClock(activity, traffic::advance)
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
            val motion = SceneMotion(clock, growth.value, launch.value)
            drawSceneLife(layout, view, motion, SceneTools(art, journey, plan, traffic, text, tokens))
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
private fun rememberLaunch(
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

/** What Tab, Enter and screen readers use. Fingers and the mouse go through to the scene below. */
@Composable
private fun SceneTargets(
    layout: SceneLayout,
    camera: SceneCameraState,
    view: SceneView,
    labels: SceneLabels,
    actions: SceneActions
) {
    view.dateText?.let { date ->
        val sky = Rect(0f, 0f, layout.size.width, layout.horizonY)
        val text = Modifier.testTag(OrbitTestTags.DATE_SIGN).semantics { contentDescription = date }
        Box(modifier = Modifier.follow(camera, sky).then(text))
    }
    labels.site?.let { site ->
        SceneTarget(OrbitTestTags.PROJECT_SITE, layout.site, site, camera) { actions.onProject() }
    }
    val silo = "${labels.silo.title}. ${labels.silo.place}"
    SceneTarget(OrbitTestTags.SILO, layout.silo, silo, camera) { actions.onSilo() }
    for (plot in layout.plots.reversed()) {
        val district = view.districts.first { it.id == plot.id }
        val sign = if (district.isOpen) Rect(plot.sign, SceneGeometry.MIN_TOUCH_RADIUS / 2f) else plot.bounds
        SceneTarget(
            tag = OrbitTestTags.district(plot.id),
            bounds = sign,
            label = labels.districts.getValue(plot.id),
            camera = camera,
            onActivate = { actions.onDistrict(plot.id) }
        )
        if (!district.isOpen) continue
        for (pad in plot.padIndices) {
            val label = labels.pads[pad]
            SceneTarget(
                tag = OrbitTestTags.pad(pad),
                bounds = Rect(layout.padCenters[pad], layout.padRadius),
                label = "${label.title}. ${label.place}",
                camera = camera,
                onActivate = { actions.onPad(pad) }
            )
        }
    }
}

/** Keeps an invisible box over a part of the scene. */
private fun Modifier.follow(
    camera: SceneCameraState,
    bounds: Rect
): Modifier =
    layout { measurable, _ ->
        val shown = camera.shown
        val topLeft = shown.toScreen(bounds.topLeft) * density
        val side = bounds.size * shown.scale * density
        val placeable = measurable.measure(Constraints.fixed(side.width.toInt(), side.height.toInt()))
        layout(placeable.width, placeable.height) {
            placeable.place(topLeft.x.roundToInt(), topLeft.y.roundToInt())
        }
    }

@Composable
private fun SceneTarget(
    tag: String,
    bounds: Rect,
    label: String,
    camera: SceneCameraState,
    onActivate: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val latestActivate by rememberUpdatedState(onActivate)
    Box(
        modifier =
            Modifier
                .follow(camera, bounds)
                .testTag(tag)
                .semantics {
                    contentDescription = label
                    role = Role.Button
                    onClick {
                        latestActivate()
                        true
                    }
                }.onKeyEvent {
                    val isEnter = it.key == Key.Enter || it.key == Key.NumPadEnter || it.key == Key.DirectionCenter
                    if (isEnter && it.type == KeyEventType.KeyDown) latestActivate()
                    isEnter
                }.focusable(interactionSource = interactions)
                .then(
                    if (focused) {
                        Modifier.border(3.dp, tokens.primaryAccent, RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    }
                )
    )
}
