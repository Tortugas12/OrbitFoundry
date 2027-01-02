package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyProductionStep
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** The landing project for any world beyond Earth. */
internal val landingProjects: Map<BodyId, ProjectId> =
    mapOf(
        BodyId.MOON to ProjectId.MOON_LANDING,
        BodyId.MARS to ProjectId.MARS_LANDING,
        BodyId.BELT to ProjectId.BELT_LANDING,
        BodyId.EUROPA to ProjectId.EUROPA_LANDING
    )

/** Modal popup showing a planet's full production stats, landing project, View/Travel, and Request resources. */
@Composable
internal fun PlanetPopup(
    world: BodyId?,
    here: BodyId,
    state: GameState,
    onAction: (SimInputEvent) -> Unit,
    onViewHere: () -> Unit,
    onTravel: (BodyId) -> Unit,
    onRequestResources: (BodyId) -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(tokens.background.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose
                ).padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 520.dp)
                    .heightIn(max = 680.dp)
                    .fillMaxWidth()
                    .background(tokens.surface, shape)
                    .border(1.dp, tokens.ringLine, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ).padding(16.dp)
                    .testTag(OrbitTestTags.PLANET_POPUP),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PopupHeader(world, here, onClose)
            if (world == null) {
                Text(
                    text = stringResource(R.string.sky_unknown_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onSurfaceMuted
                )
            } else {
                val body = state.body(world)
                if (body.unlocked) {
                    UnlockedPlanetContent(
                        body,
                        here,
                        state,
                        onViewHere,
                        onTravel,
                        onRequestResources,
                        Modifier.weight(1f, fill = false)
                    )
                } else {
                    LockedPlanetContent(world, state, onAction, Modifier.weight(1f, fill = false))
                }
            }
        }
    }
}

@Composable
private fun PopupHeader(
    world: BodyId?,
    here: BodyId,
    onClose: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val title =
        if (world == null) stringResource(R.string.world_unknown) else stringResource(worldNameRes(world))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = tokens.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (world == here) {
                Tag(stringResource(R.string.planet_you_are_here), tokens.primaryAccent)
            }
        }
        TextButton(onClick = onClose, modifier = Modifier.testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun LockedPlanetContent(
    world: BodyId,
    state: GameState,
    onAction: (SimInputEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val project = landingProjects[world]
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (project != null && state.journey.isKnown(project)) {
            ProjectCard(state, project, onAction)
        } else {
            Text(
                text = stringResource(R.string.sky_not_landed, stringResource(worldInTextRes(world))),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
        }
    }
}

@Composable
private fun UnlockedPlanetContent(
    body: BodyState,
    here: BodyId,
    state: GameState,
    onViewHere: () -> Unit,
    onTravel: (BodyId) -> Unit,
    onRequestResources: (BodyId) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val budget = remember(state, body.id) { ThrottleCalculator.computeBodyBudget(body, state) }
    val rates = remember(state, body.id) { BodyProductionStep.observedRatesPerSec(body, state) }
    val activePads = state.shipping.shipments.count { it.bodyId == body.id && !it.isPaused && it.manifest.isNotEmpty() }
    val incoming = state.shuttles.count { !it.isReturning && it.target == body.id }
    val hasOtherWorlds = state.bodies.values.count { it.unlocked } > 1
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PowerOverviewCard(budget, mode)
            EnvironmentAndDistricts(body, budget, state)
            ProductionSection(body, rates, mode)
            Text(
                text = stringResource(R.string.planet_ships_summary, activePads, incoming),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (body.id == here) {
                Button(
                    onClick = onViewHere,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag(OrbitTestTags.PLANET_VIEW_BTN)
                ) {
                    Text(stringResource(R.string.planet_view_here), style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(
                    onClick = { onTravel(body.id) },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag(OrbitTestTags.PLANET_TRAVEL_BTN)
                ) {
                    Text(stringResource(R.string.planet_travel_here), style = MaterialTheme.typography.labelLarge)
                }
            }
            if (hasOtherWorlds) {
                OutlinedButton(
                    onClick = { onRequestResources(body.id) },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag(OrbitTestTags.PLANET_SEND_BTN)
                ) {
                    Text(stringResource(R.string.planet_send_resources), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
