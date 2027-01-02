package com.orbitfoundry.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.scene.JourneyArt
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Dedicated orbital station screen where cargo from all 5 worlds arrives and Dyson Sphere parts are built. */
@Composable
internal fun DysonStationScreen(
    state: GameState,
    onAction: (SimInputEvent) -> Unit,
    onPlayCinematic: (ProjectId) -> Unit,
    onOpenSolarMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val art by rememberJourneyArt()
    var showRequestDialog by remember { mutableStateOf(false) }
    val built = remember(state.journey) { DysonSphere.built(state) }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(OrbitTestTags.DYSON_STATION_SCREEN)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StationHeroCard(state, built.size, art, onOpenSolarMap)
        StationActiveBanner(state, onPlayCinematic)
        StationDockingAndVaultCard(state, onRequestResources = { showRequestDialog = true })
        for (part in DysonSphere.parts) {
            DysonPartBuildCard(
                state = state,
                part = part,
                onBeginBuild = { onAction(SimInputEvent.StartDysonPartBuild(part)) },
                onDeploy = { onPlayCinematic(part) },
                onRequest = { showRequestDialog = true }
            )
        }
    }

    if (showRequestDialog) {
        RequestResourcesDialog(
            targetWorld = BodyId.EARTH,
            state = state,
            onAction = onAction,
            onClose = { showRequestDialog = false },
            toDysonStation = true
        )
    }
}

@Composable
private fun StationHeroCard(
    state: GameState,
    builtCount: Int,
    art: JourneyArt?,
    onOpenSolarMap: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surface,
        border = BorderStroke(1.dp, tokens.ringLine),
        modifier = Modifier.fillMaxWidth().height(210.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DysonStationCanvas(state = state, art = art, modifier = Modifier.fillMaxSize())
            Row(
                modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dyson_station_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.onSurface
                    )
                    val totalParts = DysonSphere.parts.size
                    Text(
                        text = stringResource(R.string.dyson_station_parts_progress, builtCount, totalParts),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.primaryAccent
                    )
                }
                OutlinedButton(onClick = onOpenSolarMap) {
                    Text(
                        text = stringResource(R.string.tab_solar_system),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun StationActiveBanner(
    state: GameState,
    onPlayCinematic: (ProjectId) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val station = state.dysonStation
    val ready = station.readyToDeploy
    val active = station.activeBuild
    AnimatedVisibility(visible = ready != null || active != null || DysonSphere.isOn(state)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = tokens.surface,
            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    ready != null -> {
                        val isCore = ready == ProjectId.DYSON_CORE
                        Text(
                            text = stringResource(projectNameRes(ready)),
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.onSurface
                        )
                        Text(
                            text = stringResource(projectRewardRes(ready)),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.primaryAccent
                        )
                        val btnRes =
                            if (isCore) R.string.dyson_station_install_core_btn else R.string.dyson_station_deploy_btn
                        Button(
                            onClick = { onPlayCinematic(ready) },
                            modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.DYSON_DEPLOY_BTN)
                        ) {
                            Text(stringResource(btnRes))
                        }
                    }
                    active != null -> {
                        Text(
                            text =
                                stringResource(
                                    R.string.dyson_station_building,
                                    stringResource(projectNameRes(active))
                                ),
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.onSurface
                        )
                        LinearProgressIndicator(
                            progress = { station.buildProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = tokens.primaryAccent,
                            trackColor = tokens.ringLine
                        )
                        Text(
                            text =
                                stringResource(
                                    R.string.dyson_station_remaining,
                                    NumberFormatter.formatDuration(station.buildRemainingSec.toLong())
                                ),
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.onSurfaceMuted
                        )
                    }
                    DysonSphere.isOn(state) -> {
                        Text(
                            text = stringResource(R.string.dyson_perk_core),
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.primaryAccent
                        )
                        OutlinedButton(
                            onClick = { onPlayCinematic(ProjectId.DYSON_CORE) },
                            modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.DYSON_REPLAY_BTN)
                        ) {
                            Text(stringResource(R.string.dyson_station_replay_finale))
                        }
                    }
                }
            }
        }
    }
}
