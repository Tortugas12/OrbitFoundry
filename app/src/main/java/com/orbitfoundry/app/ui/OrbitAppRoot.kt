package com.orbitfoundry.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.StatusMessage
import com.orbitfoundry.app.viewmodel.ZoomLevel
import com.orbitfoundry.platform.persistence.SafBackupController
import com.orbitfoundry.platform.persistence.SaveWriteResult
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitFoundryTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Many file providers report a downloaded .json file as plain text or generic binary data. */
private val IMPORT_MIME_TYPES = arrayOf("application/json", "text/plain", "application/octet-stream")
private const val STATUS_BANNER_TIMEOUT_MS = 2_600L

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
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(tokens.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .onPreviewKeyEvent { handleGameShortcut(it.nativeKeyEvent, viewModel) }
    ) {
        val windowLayout = WindowLayout.forWidth(maxWidth)
        val isExpanded = windowLayout == WindowLayout.EXPANDED
        val hasPendingPerk = uiState.gameState.pendingFtlPerkChoice && uiState.activeOverlay == ActiveOverlay.NONE
        val hasModalOverlay = uiState.activeOverlay != ActiveOverlay.NONE || hasPendingPerk
        val showCompactInspector = !isExpanded && uiState.selectedSlotIndex != null && !hasModalOverlay
        val showNavigation = !hasModalOverlay && !showCompactInspector
        val useNavRail = windowLayout == WindowLayout.MEDIUM
        val canStepBack =
            uiState.activeOverlay != ActiveOverlay.NONE ||
                uiState.selectedSlotIndex != null ||
                uiState.movingFromSlot != null
        BackHandler(enabled = canStepBack) { stepBack(viewModel) }

        ScaffoldBody(
            uiState = uiState,
            isExpanded = isExpanded,
            useNavRail = useNavRail,
            showNavigation = showNavigation,
            viewModel = viewModel
        )

        ModalOverlaysLayer(
            uiState = uiState,
            showCompactInspector = showCompactInspector,
            hasPendingPerk = hasPendingPerk,
            viewModel = viewModel,
            onExportJson = onExportJson,
            onImportJson = onImportJson
        )
        uiState.statusMessage?.let { msg ->
            StatusToastPill(message = msg, modifier = Modifier.align(Alignment.TopCenter).padding(top = 84.dp))
        }
    }
}

@Composable
private fun ScaffoldBody(
    uiState: OrbitUiState,
    isExpanded: Boolean,
    useNavRail: Boolean,
    showNavigation: Boolean,
    viewModel: OrbitViewModel
) {
    val toggleZoom = {
        val next =
            if (uiState.zoomLevel == ZoomLevel.PLANET_RING) {
                ZoomLevel.SOLAR_SYSTEM
            } else {
                ZoomLevel.PLANET_RING
            }
        viewModel.setZoomLevel(next)
    }
    val openBuild = {
        val body = uiState.gameState.bodies.getValue(uiState.selectedBody)
        val targetSlot = body.slots.firstOrNull { it.moduleType == null }?.index ?: 0
        viewModel.selectSlot(targetSlot)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        TopHudBar(
            uiState = uiState,
            onToggleZoom = toggleZoom,
            onOpenDyson = { viewModel.openOverlay(ActiveOverlay.DYSON_FTL) },
            onTriggerOverdrive = { viewModel.dispatch(SimInputEvent.TriggerOverdrive) },
            onClaimBoost = { viewModel.dispatch(SimInputEvent.ClaimBoostShuttle) }
        )
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (useNavRail && showNavigation) {
                SideNavRail(
                    onOpenBuild = openBuild,
                    onOpenOverlay = { viewModel.openOverlay(it) },
                    onToggleSolarMap = toggleZoom
                )
            }
            MainWorkspacePane(
                uiState = uiState,
                isExpanded = isExpanded,
                viewModel = viewModel,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        if (!useNavRail && showNavigation) {
            BottomHudDock(
                onOpenBuild = openBuild,
                onOpenOverlay = { viewModel.openOverlay(it) },
                onToggleSolarMap = toggleZoom
            )
        }
    }
}

@Composable
private fun ModalOverlaysLayer(
    uiState: OrbitUiState,
    showCompactInspector: Boolean,
    hasPendingPerk: Boolean,
    viewModel: OrbitViewModel,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    if (showCompactInspector) {
        OverlayBackdrop(
            onDismiss = { viewModel.selectSlot(null) },
            contentAlignment = Alignment.BottomCenter
        ) {
            InspectorForSelection(
                uiState = uiState,
                viewModel = viewModel,
                onClose = { viewModel.selectSlot(null) }
            )
        }
    }
    if (uiState.activeOverlay != ActiveOverlay.NONE) {
        ActiveOverlayHost(
            uiState = uiState,
            viewModel = viewModel,
            onExportJson = onExportJson,
            onImportJson = onImportJson
        )
    } else if (hasPendingPerk) {
        OverlayBackdrop(onDismiss = {}) {
            FtlPerkPickerDialog(
                gameState = uiState.gameState,
                onSelectPerk = { perk -> viewModel.dispatch(SimInputEvent.SelectFtlPerk(perk)) }
            )
        }
    }
}

@Composable
private fun MainWorkspacePane(
    uiState: OrbitUiState,
    isExpanded: Boolean,
    viewModel: OrbitViewModel,
    modifier: Modifier = Modifier
) {
    val body = uiState.gameState.bodies.getValue(uiState.selectedBody)
    Row(modifier = modifier) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            if (uiState.zoomLevel == ZoomLevel.PLANET_RING) {
                PlanetRingView(
                    body = body,
                    gameState = uiState.gameState,
                    selectedSlotIndex = uiState.selectedSlotIndex,
                    movingFromSlot = uiState.movingFromSlot,
                    onSelectSlot = { viewModel.selectSlot(it) },
                    onCancelMove = { viewModel.setMovingSlot(null) },
                    onQuickUpgradeSlot = { idx -> viewModel.dispatch(SimInputEvent.UpgradeModule(body.id, idx)) },
                    onZoomOut = { viewModel.setZoomLevel(ZoomLevel.SOLAR_SYSTEM) }
                )
            } else {
                SolarSystemView(
                    gameState = uiState.gameState,
                    selectedBody = uiState.selectedBody,
                    onBodyClicked = { clicked ->
                        val unlocked = uiState.gameState.bodies.getValue(clicked).unlocked
                        viewModel.focusBody(clicked, zoomInIfUnlocked = unlocked)
                        if (!unlocked) {
                            viewModel.selectSlot(0)
                        }
                    },
                    onBodyInspect = { clicked ->
                        viewModel.focusBody(clicked, zoomInIfUnlocked = false)
                        viewModel.selectSlot(0)
                    },
                    onZoomIn = { viewModel.setZoomLevel(ZoomLevel.PLANET_RING) }
                )
            }
        }
        if (isExpanded) {
            InspectorForSelection(
                uiState = uiState,
                viewModel = viewModel,
                onClose = null,
                modifier = Modifier.width(340.dp).fillMaxHeight().padding(8.dp)
            )
        }
    }
}

@Composable
private fun InspectorForSelection(
    uiState: OrbitUiState,
    viewModel: OrbitViewModel,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val body = uiState.gameState.bodies.getValue(uiState.selectedBody)
    val slotIdx = uiState.selectedSlotIndex
    SlotInspectorPanel(
        body = body,
        gameState = uiState.gameState,
        selectedSlotIndex = slotIdx,
        onBuild = { mod -> if (slotIdx != null) viewModel.dispatch(SimInputEvent.BuildModule(body.id, slotIdx, mod)) },
        onUpgrade = { if (slotIdx != null) viewModel.dispatch(SimInputEvent.UpgradeModule(body.id, slotIdx)) },
        onDismantle = { if (slotIdx != null) viewModel.dispatch(SimInputEvent.DismantleModule(body.id, slotIdx)) },
        onSwap = { mod -> if (slotIdx != null) viewModel.dispatch(SimInputEvent.SwapModule(body.id, slotIdx, mod)) },
        onMove = { viewModel.setMovingSlot(slotIdx) },
        onExpandSlot = { viewModel.dispatch(SimInputEvent.ExpandRingSlot(body.id)) },
        onUnlockBody = { viewModel.dispatch(SimInputEvent.UnlockBody(body.id)) },
        onClose = onClose,
        modifier = modifier
    )
}

@Composable
private fun ActiveOverlayHost(
    uiState: OrbitUiState,
    viewModel: OrbitViewModel,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    OverlayBackdrop(onDismiss = { viewModel.dismissOverlay() }) {
        when (uiState.activeOverlay) {
            ActiveOverlay.ROUTES ->
                RoutesPanel(
                    gameState = uiState.gameState,
                    onCreateRoute = { src, dest, res, batch ->
                        viewModel.dispatch(SimInputEvent.CreateOrUpdateRoute(null, src, dest, res, batch))
                    },
                    onToggleRoute = { id, enabled -> viewModel.dispatch(SimInputEvent.ToggleRoute(id, enabled)) },
                    onRemoveRoute = { id -> viewModel.dispatch(SimInputEvent.RemoveRoute(id)) },
                    onClose = { viewModel.dismissOverlay() }
                )
            ActiveOverlay.TECH ->
                TechPanel(
                    gameState = uiState.gameState,
                    onSelectTech = { tech -> viewModel.dispatch(SimInputEvent.SelectTech(tech)) },
                    onClose = { viewModel.dismissOverlay() }
                )
            ActiveOverlay.DYSON_FTL ->
                DysonFtlPanel(
                    gameState = uiState.gameState,
                    onFtlJump = { viewModel.dispatch(SimInputEvent.TriggerFtlJump) },
                    onClose = { viewModel.dismissOverlay() }
                )
            ActiveOverlay.SETTINGS ->
                SettingsPanel(
                    settings = uiState.gameState.settings,
                    signInState = uiState.signInState,
                    onUpdateSettings = { updated -> viewModel.dispatch(SimInputEvent.UpdateSettings(updated)) },
                    onExportJson = onExportJson,
                    onImportJson = onImportJson,
                    onCloudSync = { viewModel.syncCloudSave() },
                    onClose = { viewModel.dismissOverlay() }
                )
            ActiveOverlay.OFFLINE_SUMMARY ->
                uiState.offlineSummary?.let { summary ->
                    OfflineSummaryCard(
                        summary = summary,
                        mode = uiState.gameState.settings.numberFormatMode,
                        onContinue = { viewModel.dismissOverlay() }
                    )
                }
            ActiveOverlay.CLOUD_CONFLICT ->
                uiState.conflictCloudState?.let { cloud ->
                    CloudConflictDialog(
                        localState = uiState.conflictState?.localState ?: uiState.gameState,
                        cloudState = cloud,
                        onPickLocal = { viewModel.resolveCloudConflict(useCloud = false) },
                        onPickCloud = { viewModel.resolveCloudConflict(useCloud = true) }
                    )
                }
            ActiveOverlay.FTL_PERK_PICKER ->
                FtlPerkPickerDialog(
                    gameState = uiState.gameState,
                    onSelectPerk = { perk -> viewModel.dispatch(SimInputEvent.SelectFtlPerk(perk)) }
                )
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
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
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
                    .focusProperties { exit = { FocusRequester.Cancel } }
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
    val text =
        when (message) {
            is StatusMessage.FtlArrived -> stringResource(R.string.msg_ftl_complete, message.systemName)
            is StatusMessage.MilestoneReached ->
                stringResource(R.string.msg_milestone, stringResource(milestoneNameRes(message.milestone)))
            is StatusMessage.RetroUnlocked ->
                stringResource(R.string.msg_retro_unlocked, stringResource(retroUpgradeNameRes(message.upgradeId)))
            is StatusMessage.FtlPerkChosen ->
                stringResource(R.string.msg_ftl_perk_chosen, stringResource(ftlPerkNameRes(message.perkId)))
            is StatusMessage.Simple -> stringResource(statusMessageRes(message))
        }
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
