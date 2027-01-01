package com.orbitfoundry.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.StatusMessage
import com.orbitfoundry.platform.persistence.SafBackupController
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.SiloInputEvent
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitFoundryTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Many file providers report a downloaded .json file as plain text or generic binary data. */
private val IMPORT_MIME_TYPES = arrayOf("application/json", "text/plain", "application/octet-stream")
private const val STATUS_BANNER_TIMEOUT_MS = 2_600L

/** What the goal pill and the Overview button need at the top of the scene, in dp. */
private const val TOP_STRIP = 60f

@Composable
fun OrbitAppRoot(
    viewModel: OrbitViewModel,
    onDarkThemeChanged: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safController = remember { SafBackupController() }
    val latestViewModel by rememberUpdatedState(viewModel)
    val latestThemeCallback by rememberUpdatedState(onDarkThemeChanged)

    val exportLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val result =
                    safController.writeJsonToUri(
                        context.contentResolver,
                        uri,
                        latestViewModel.exportSaveJson()
                    )
                latestViewModel.notifyBackupExported(result is SaveWriteResult.Success)
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val readResult = safController.readJsonFromUri(context.contentResolver, uri)
                if (readResult.isSuccess) {
                    latestViewModel.importSaveJson(readResult.getOrThrow())
                } else {
                    latestViewModel.importSaveJson("")
                }
            }
        }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            delay(STATUS_BANNER_TIMEOUT_MS)
            latestViewModel.clearStatusMessage()
        }
    }

    OrbitFoundryTheme(themeId = uiState.gameState.settings.themeId) {
        val isDark = LocalOrbitColors.current.isDark
        LaunchedEffect(isDark) { latestThemeCallback(isDark) }
        AdaptiveGameScaffold(
            uiState = uiState,
            viewModel = viewModel,
            onExportJson = { exportLauncher.launch("orbit_foundry_save.json") },
            onImportJson = { importLauncher.launch(IMPORT_MIME_TYPES) }
        )
    }
}

@Composable
private fun AdaptiveGameScaffold(
    uiState: OrbitUiState,
    viewModel: OrbitViewModel,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val hasOverlay = uiState.activeOverlay != ActiveOverlay.NONE
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(tokens.surface)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .onPreviewKeyEvent { handleGameShortcut(it.nativeKeyEvent, viewModel) }
    ) {
        val canStepBack =
            hasOverlay || uiState.hasSelection || uiState.movingFromPad != null || uiState.isZoomedIn ||
                uiState.tab != GameTab.FACTORY
        BackHandler(enabled = canStepBack) { stepBack(viewModel) }
        val scale = DisplayScale.forWindow(maxWidth, maxHeight, uiState.gameState.settings.displaySize)
        val isNarrow = WindowLayout.forWidth(maxWidth / scale) == WindowLayout.BOTTOM_SHEET
        val stage = remember { SupplyStage() }
        val tabs: @Composable (Modifier) -> Unit = {
            GameTabs(uiState.gameState, uiState.selectedBody, uiState.tab, viewModel.navigation::selectEntry, it)
        }
        Films(uiState, viewModel, scale)
        ScaledDisplay(scale) {
            // Nothing else is there during a trip, for screen readers and the keyboard as well.
            if (!uiState.isFilm) {
                Column(modifier = Modifier.fillMaxSize()) {
                    TopHudBar(
                        state = uiState.gameState,
                        bodyId = uiState.selectedBody,
                        isNarrow = isNarrow,
                        stage = stage,
                        onTriggerOverdrive = { pushSelectedDistrict(viewModel) },
                        onOpenSettings = { viewModel.openOverlay(ActiveOverlay.SETTINGS) },
                        onOpenSilo = { openSilo(viewModel) },
                        tabs = { tabs(Modifier) }
                    )
                    val area = Modifier.weight(1f).fillMaxWidth()
                    when (uiState.tab) {
                        GameTab.FACTORY -> GameArea(uiState, viewModel, scale, stage, area)
                        GameTab.SOLAR_SYSTEM ->
                            SolarSystemScreen(
                                state = uiState.gameState,
                                here = uiState.selectedBody,
                                onAction = viewModel::dispatch,
                                onTravel = viewModel.navigation::travelTo,
                                onBack = { stepBack(viewModel) },
                                modifier = area
                            )
                        GameTab.RESEARCH ->
                            ResearchScreen(
                                state = uiState.gameState,
                                onAction = viewModel::dispatch,
                                onOpenCrewLog = { viewModel.openOverlay(ActiveOverlay.CREW_LOG) },
                                onBack = { stepBack(viewModel) },
                                modifier = area
                            )
                    }
                    if (isNarrow) tabs(Modifier.fillMaxWidth())
                }
            }
            SupplyGains(uiState.lastCatch, stage, uiState.gameState.settings.numberFormatMode)
            if (hasOverlay) ActiveOverlayHost(uiState, viewModel, onExportJson, onImportJson)
            uiState.statusMessage?.let { message ->
                StatusToastPill(message, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
            }
        }
        ArrivalVeil(isTravelling = uiState.isFilm)
    }
}

@Composable
private fun Films(
    uiState: OrbitUiState,
    viewModel: OrbitViewModel,
    scale: Float
) {
    val isWaiting = uiState.activeOverlay != ActiveOverlay.NONE
    uiState.voyage?.let { voyage ->
        VoyageScreen(
            uiState = uiState,
            voyage = voyage,
            displayScale = scale,
            isWaiting = isWaiting,
            onTouchdown = viewModel.navigation::touchedDown,
            onDone = viewModel.navigation::finishVoyage
        )
    }
    uiState.assembly?.let { part ->
        SphereScreen(uiState.gameState, part, scale, isWaiting, viewModel.navigation::finishAssembly)
    }
}

/**
 * The scene fills everything below the top bar. Whatever is open lies on top of it. Everything but the scene itself is
 * enlarged by [scale].
 */
@Composable
private fun GameArea(
    uiState: OrbitUiState,
    viewModel: OrbitViewModel,
    scale: Float,
    stage: SupplyStage,
    modifier: Modifier = Modifier
) {
    val state = uiState.gameState
    val bodyId = uiState.selectedBody
    val pictures = rememberPictures(uiState.gameState.body(bodyId))
    val topic = remember(state, bodyId) { PillLogic.topic(state, bodyId) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }
    BoxWithConstraints(modifier = modifier) {
        val isSide = WindowLayout.forWidth(maxWidth) == WindowLayout.SIDE_PANEL
        val sceneDensity = LocalDensity.current.density / scale
        val covered =
            when {
                !uiState.hasSelection -> Offset.Zero
                isSide -> Offset(panelSize.width / sceneDensity, 0f)
                else -> Offset(0f, panelSize.height / sceneDensity)
            }
        ScaledDisplay(1f / scale) {
            PlanetScene(
                view = rememberSceneView(uiState, pictures),
                labels = sceneLabels(state, state.body(bodyId)),
                focus =
                    SceneFocus(
                        uiState.focusDistrict(),
                        uiState.isSiloSelected,
                        uiState.overviewRequests,
                        TOP_STRIP * scale
                    ),
                covered = covered,
                displayScale = scale,
                launch = uiState.launch,
                actions = remember(viewModel, bodyId) { sceneActions(viewModel, bodyId) }
            )
            state.supply.flight?.takeIf { bodyId == BodyId.EARTH }?.let { flight ->
                val whole = Size(constraints.maxWidth / sceneDensity, constraints.maxHeight / sceneDensity)
                val area = Size(whole.width - covered.x, whole.height - covered.y)
                SupplyShuttleLayer(flight, area, stage) { viewModel.dispatch(SimInputEvent.CatchSupplyShuttle) }
            }
        }
        val sidePanelWidth = if (uiState.hasSelection && isSide) WindowLayout.sidePanelWidth(maxWidth) else 0.dp
        Column(modifier = Modifier.fillMaxSize().padding(end = sidePanelWidth)) {
            SceneOverlays(uiState, topic, viewModel, Modifier.fillMaxWidth())
            // How a launch ends is for the player to see first.
            uiState.crewLines.firstOrNull()?.takeIf { uiState.launch == null }?.let { line ->
                CrewMessage(
                    line = line,
                    onShown = viewModel::crewLineShown,
                    onOpenLog = { viewModel.openOverlay(ActiveOverlay.CREW_LOG) },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
        if (uiState.hasSelection) {
            val place =
                if (isSide) {
                    Modifier.align(Alignment.CenterEnd).width(sidePanelWidth).fillMaxHeight()
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .heightIn(max = maxHeight * WindowLayout.SHEET_SHARE)
                        .fillMaxWidth()
                }
            SelectionPanel(uiState, topic, viewModel, place.onSizeChanged { panelSize = it })
        }
    }
}

private fun OrbitUiState.focusDistrict(): DistrictId? =
    selectedDistrict ?: selectedPad?.let { Districts.districtOf(selectedBody, it) }

private fun openSilo(viewModel: OrbitViewModel) {
    viewModel.navigation.selectTab(GameTab.FACTORY)
    viewModel.navigation.selectSilo()
}

private fun sceneActions(
    viewModel: OrbitViewModel,
    bodyId: BodyId
) = SceneActions(
    onPad = viewModel.navigation::selectPad,
    onDistrict = viewModel.navigation::selectDistrict,
    onSilo = viewModel.navigation::selectSilo,
    onQuickUpgrade = { pad ->
        val upgrade = if (pad == null) SiloInputEvent.Upgrade(bodyId) else SimInputEvent.UpgradeModule(bodyId, pad)
        viewModel.dispatch(upgrade)
    },
    onSky = {
        viewModel.navigation.clearSelection()
        viewModel.navigation.showOverview()
    },
    onOutside = viewModel.navigation::clearSelection,
    onProject = { viewModel.navigation.selectTab(GameTab.RESEARCH) },
    onLaunchShown = viewModel::launchShown,
    onZoomedIn = viewModel.navigation::setZoomedIn
)

/** The goal, the way back to the whole planet and the banner while moving a building. */
@Composable
private fun SceneOverlays(
    uiState: OrbitUiState,
    topic: PillTopic?,
    viewModel: OrbitViewModel,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val body = uiState.gameState.body(uiState.selectedBody)
    val moving = uiState.movingFromPad?.let { body.pads[it].activeType }
    Row(
        modifier = modifier.padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top
    ) {
        if (uiState.isZoomedIn) {
            FilledTonalButton(
                onClick = {
                    viewModel.navigation.clearSelection()
                    viewModel.navigation.showOverview()
                },
                colors =
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor = tokens.surface.copy(alpha = 0.94f),
                        contentColor = tokens.onSurface
                    ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.heightIn(min = 44.dp).testTag(OrbitTestTags.OVERVIEW_BTN)
            ) {
                Text(stringResource(R.string.action_overview), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (moving != null) {
            MoveBanner(stringResource(moduleNameRes(moving)), viewModel.navigation::cancelMove)
        } else if (topic != null && uiState.initialized) {
            GoalPill(
                topic = topic,
                body = body,
                mode = uiState.gameState.settings.numberFormatMode,
                onClick = {
                    when (val target = PillLogic.target(body, topic)) {
                        is PillTarget.AtPad -> viewModel.navigation.selectPad(target.padIndex)
                        is PillTarget.AtDistrict -> viewModel.navigation.selectDistrict(target.district)
                        PillTarget.InSilo -> viewModel.navigation.selectSilo()
                        PillTarget.InResearch -> viewModel.navigation.selectTab(GameTab.RESEARCH)
                        null -> Unit
                    }
                }
            )
        }
    }
}

@Composable
private fun MoveBanner(
    name: String,
    onCancel: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier =
            Modifier
                .widthIn(max = 440.dp)
                .testTag(OrbitTestTags.MOVE_BANNER)
                .background(tokens.surface.copy(alpha = 0.94f), shape)
                .border(1.dp, tokens.primaryAccent, shape)
                .padding(start = 16.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.move_pick_target, name),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurface,
            modifier = Modifier.weight(1f, fill = false)
        )
        TextButton(onClick = onCancel) {
            Text(
                text = stringResource(R.string.move_cancel),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primaryAccent
            )
        }
    }
}

@Composable
private fun SelectionPanel(
    uiState: OrbitUiState,
    topic: PillTopic?,
    viewModel: OrbitViewModel,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val state = uiState.gameState
    val body = state.body(uiState.selectedBody)
    val pad = uiState.selectedPad?.let { body.pads.getOrNull(it) }
    val district = uiState.selectedDistrict
    val exits = MenuExits(onBack = { stepBack(viewModel) }, onClose = viewModel.navigation::clearSelection)
    Box(
        modifier =
            modifier
                // Swallows taps on the panel itself so they do not reach the scene.
                .pointerInput(Unit) { detectTapGestures {} }
                .background(tokens.surface)
                .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (pad != null) {
            PadPanel(
                state = state,
                body = body,
                pad = pad,
                suggested = topic?.let { PillLogic.suggestedBuild(it) },
                onAction = viewModel::dispatch,
                onMove = { viewModel.navigation.startMove(pad.index) },
                onOpenShipping = { viewModel.navigation.selectTab(GameTab.SOLAR_SYSTEM, fromPad = pad.index) },
                exits = exits
            )
        } else if (district != null) {
            DistrictPanel(
                state = state,
                body = body,
                districtId = district,
                onOpen = { viewModel.dispatch(SimInputEvent.OpenDistrict(district)) },
                onOverdrive = { viewModel.dispatch(SimInputEvent.TriggerOverdrive(district)) },
                exits = exits
            )
        } else {
            SiloPanel(state, body, viewModel::dispatch, exits)
        }
    }
}

@Composable
private fun ActiveOverlayHost(
    uiState: OrbitUiState,
    viewModel: OrbitViewModel,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val dismiss = viewModel::dismissOverlay
    val exits = MenuExits(onBack = { stepBack(viewModel) }, onClose = dismiss)
    OverlayBackdrop(onDismiss = dismiss) {
        when (uiState.activeOverlay) {
            ActiveOverlay.SETTINGS ->
                SettingsPanel(
                    settings = uiState.gameState.settings,
                    signInState = uiState.signInState,
                    onUpdateSettings = { updated -> viewModel.dispatch(SimInputEvent.UpdateSettings(updated)) },
                    onExportJson = onExportJson,
                    onImportJson = onImportJson,
                    onCloudSync = { viewModel.syncCloudSave() },
                    onEnterCode = { viewModel.dispatch(SimInputEvent.EnterCode(it)) },
                    onOpenCrewLog = { viewModel.openOverlay(ActiveOverlay.CREW_LOG) },
                    exits = exits
                )
            ActiveOverlay.CREW_LOG -> CrewLogPanel(uiState.gameState.crew, exits)
            ActiveOverlay.OFFLINE_SUMMARY ->
                uiState.offlineSummary?.let { summary ->
                    OfflineSummaryCard(
                        summary = summary,
                        mode = uiState.gameState.settings.numberFormatMode,
                        onContinue = dismiss
                    )
                }
            ActiveOverlay.CLOUD_CONFLICT ->
                uiState.conflictState?.let { conflict ->
                    CloudConflictDialog(
                        localState = conflict.localState,
                        cloudState = conflict.cloudState,
                        onPickLocal = { viewModel.resolveCloudConflict(useCloud = false) },
                        onPickCloud = { viewModel.resolveCloudConflict(useCloud = true) }
                    )
                }
            ActiveOverlay.SAVE_NOTICE ->
                uiState.saveNotice?.let { SaveNoticeCard(notice = it, onContinue = dismiss) }
            ActiveOverlay.NONE -> Unit
        }
    }
}

/** Scrim behind a panel. It takes keyboard focus on opening and keeps Tab inside until the panel closes. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun OverlayBackdrop(
    onDismiss: () -> Unit,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val latestDismiss by rememberUpdatedState(onDismiss)
    val focusRequester = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    // With touch the focus would go to a text field and call up the keyboard.
    LaunchedEffect(Unit) { if (inputMode.inputMode == InputMode.Keyboard) focusRequester.requestFocus() }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag(OrbitTestTags.OVERLAY_BACKDROP)
                .background(tokens.background.copy(alpha = 0.72f))
                .pointerInput(Unit) { detectTapGestures { latestDismiss() } }
                .padding(16.dp),
        contentAlignment = contentAlignment
    ) {
        Box(
            modifier =
                Modifier
                    // Swallows taps on the panel itself so they do not reach the scrim.
                    .pointerInput(Unit) { detectTapGestures {} }
                    .focusRequester(focusRequester)
                    // Tab stays inside. Back has to get through, or it could not close the menu.
                    .focusProperties {
                        exit = { if (it == FocusDirection.Exit) FocusRequester.Default else FocusRequester.Cancel }
                    }
                    .focusGroup()
        ) {
            content()
        }
    }
}

@Composable
private fun StatusToastPill(
    message: StatusMessage,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val text = stringResource(statusMessageRes(message))
    Row(
        modifier =
            modifier
                .widthIn(max = 360.dp)
                .background(tokens.surfaceElevated, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = tokens.primaryAccent)
    }
}
