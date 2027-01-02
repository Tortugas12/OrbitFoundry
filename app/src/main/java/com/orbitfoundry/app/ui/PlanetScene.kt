package com.orbitfoundry.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.viewmodel.LaunchInProgress
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.ui.components.HoverTooltipCard
import com.orbitfoundry.ui.scene.SceneCamera
import com.orbitfoundry.ui.scene.SceneGeometry
import com.orbitfoundry.ui.scene.SceneLayout
import com.orbitfoundry.ui.scene.SceneView
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

/** What the scene tells the game. */
internal class SceneActions(
    val onPad: (Int) -> Unit,
    val onDistrict: (DistrictId) -> Unit,
    val onSilo: () -> Unit,
    val onLandingPad: () -> Unit = {},
    val onQuickUpgrade: (Int?) -> Unit,
    val onSky: () -> Unit,
    val onOutside: () -> Unit,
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

@Composable
internal fun PlanetScene(
    view: SceneView,
    labels: SceneLabels,
    focus: SceneFocus,
    covered: Offset,
    displayScale: Float,
    launch: LaunchInProgress?,
    actions: SceneActions,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds().testTag(OrbitTestTags.SCENE)) {
        val size = Size(maxWidth.value, maxHeight.value)
        val layout = remember(view.world, size) { SceneGeometry.layout(view.world, size) }
        val camera = remember { SceneCameraState() }
        val visible = Size(size.width - covered.x, size.height - covered.y)
        camera.scene = size
        camera.visible = visible
        CameraMoves(camera, layout, focus, visible, actions)

        val latestActions by rememberUpdatedState(actions)
        val latestLayout by rememberUpdatedState(layout)
        val latestView by rememberUpdatedState(view)
        var pointer by remember { mutableStateOf<Offset?>(null) }
        SceneBackdrop(view, layout, camera)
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

/** While a menu is open, the ground of a district is empty space like any other. Its sign still opens it. */
internal fun SceneActions.hit(
    layout: SceneLayout,
    view: SceneView,
    point: Offset,
    scale: Float
) {
    val pad = SceneGeometry.padAt(layout, point, scale)
    val hasMenu =
        view.selectedPad != null ||
            view.selectedDistrict != null ||
            view.isSiloSelected ||
            view.isLandingPadSelected
    val district =
        SceneGeometry.districtAt(layout, point)?.takeIf { !hasMenu || SceneGeometry.isSignAt(layout.plot(it), point) }
    when {
        pad != null -> onPad(pad)
        SceneGeometry.isSiloAt(layout, point) -> onSilo()
        SceneGeometry.isLandingPadAt(layout, point, scale) -> onLandingPad()
        district != null -> onDistrict(district)
        view.site?.place(layout)?.contains(point) == true -> onProject()
        point.y < layout.horizonY -> onSky()
        hasMenu -> onOutside()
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
        val place = view.site?.place(layout) ?: layout.site
        SceneTarget(OrbitTestTags.PROJECT_SITE, place, site, camera) { actions.onProject() }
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
