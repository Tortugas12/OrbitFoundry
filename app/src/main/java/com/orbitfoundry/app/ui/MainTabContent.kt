package com.orbitfoundry.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.app.viewmodel.OrbitViewModel

/** Main content area below the TopHudBar for Factory (planet or Solar Station), Solar System, and Research. */
@Composable
internal fun MainTabContent(
    uiState: OrbitUiState,
    viewModel: OrbitViewModel,
    onStepBack: () -> Unit,
    onGameArea: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier
) {
    when (uiState.tab) {
        GameTab.FACTORY ->
            if (uiState.atDysonStation) {
                DysonStationScreen(
                    state = uiState.gameState,
                    onAction = viewModel::dispatch,
                    onPlayCinematic = viewModel.navigation::startDysonCinematic,
                    onOpenSolarMap = { viewModel.navigation.selectTab(GameTab.SOLAR_SYSTEM) },
                    modifier = modifier
                )
            } else {
                onGameArea(modifier)
            }
        GameTab.SOLAR_SYSTEM ->
            SolarSystemScreen(
                state = uiState.gameState,
                here = uiState.selectedBody,
                onAction = viewModel::dispatch,
                onTravel = viewModel.navigation::travelTo,
                onBack = onStepBack,
                modifier = modifier,
                atDysonStation = uiState.atDysonStation,
                onTravelToStation = viewModel.navigation::travelToStation
            )
        GameTab.RESEARCH ->
            ResearchScreen(
                state = uiState.gameState,
                onAction = viewModel::dispatch,
                onOpenCrewLog = { viewModel.openOverlay(ActiveOverlay.CREW_LOG) },
                onBack = onStepBack,
                modifier = modifier
            )
    }
}
