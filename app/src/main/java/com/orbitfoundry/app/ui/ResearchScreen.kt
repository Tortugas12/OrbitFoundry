package com.orbitfoundry.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.JourneyState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ProjectState
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.scene.drawProjectPicture
import com.orbitfoundry.ui.scene.drawProjectSilhouette
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.theme.LocalOrbitColors

private const val MAX_COLUMNS = 3
private val columnWidth = 340.dp

/** What can be worked on, then what is still a riddle, then what is done. */
internal fun researchOrder(journey: JourneyState): List<ProjectId> =
    ProjectId.entries.sortedBy {
        if (journey.isDone(it)) {
            2
        } else if (journey.isKnown(it)) {
            0
        } else {
            1
        }
    }

/** Every idea on the way out. The ones nobody has had yet are shadows with a clue. */
@Composable
internal fun ResearchScreen(
    state: GameState,
    onAction: (SimInputEvent) -> Unit,
    onOpenCrewLog: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    BoxWithConstraints(modifier = modifier.background(tokens.background).testTag(OrbitTestTags.RESEARCH_SCREEN)) {
        val columns = (maxWidth / columnWidth).toInt().coerceIn(1, MAX_COLUMNS)
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackButton(onBack)
                Text(
                    text = stringResource(R.string.research_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = onOpenCrewLog, modifier = Modifier.testTag(OrbitTestTags.CREW_LOG_BTN)) {
                    Text(stringResource(R.string.action_crew_log), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (state.dysonStation.deployed) {
                Text(
                    text = stringResource(R.string.dyson_station_research_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.primaryAccent,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(tokens.surface, RoundedCornerShape(14.dp))
                            .border(1.dp, tokens.primaryAccent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                )
            }
            val visibleProjects =
                researchOrder(state.journey).filterNot { it in DysonSphere.parts }
            for (row in visibleProjects.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (id in row) ProjectCard(state, id, onAction, Modifier.weight(1f))
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun ProjectCard(
    state: GameState,
    id: ProjectId,
    onAction: (SimInputEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val project = state.journey.projects[id]
    val art by rememberJourneyArt()
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier =
            modifier
                .background(tokens.surface, shape)
                .border(1.dp, tokens.border, shape)
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(modifier = Modifier.size(84.dp)) {
                val frame = Rect(Offset.Zero, size)
                val pictures = art ?: return@Canvas
                if (project == null) {
                    drawProjectSilhouette(pictures, id, frame, tokens.ringLine)
                } else {
                    drawProjectPicture(pictures, id, project.delivered, frame, tokens.onSurfaceMuted)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(if (project == null) R.string.project_unknown else projectNameRes(id)),
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.onSurface
                )
                Text(
                    text = stringResource(if (project == null) projectClueRes(id) else projectDescRes(id)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (project == null) tokens.onSurfaceMuted else tokens.onSurface
                )
            }
        }
        if (project != null) ProjectProgress(state, id, project, onAction)
    }
}

@StringRes
private fun launchLabelRes(id: ProjectId): Int =
    when (id) {
        ProjectId.ENGINE_TEST_STAND -> R.string.action_start_engine
        ProjectId.DYSON_CORE -> R.string.action_switch_on
        in DysonSphere.parts -> R.string.action_send_to_sun
        else -> R.string.action_launch
    }

@Composable
private fun ProjectProgress(
    state: GameState,
    id: ProjectId,
    project: ProjectState,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val total = Projects.def(id).deliveries.size
    val price = Projects.nextDelivery(state, id)
    val stock = state.body(Projects.def(id).district.bodyId).stockpiles
    val reward = stringResource(projectRewardRes(id))
    Text(
        text = stringResource(if (project.isDone) R.string.project_done else R.string.project_reward, reward),
        style = MaterialTheme.typography.labelMedium,
        color = if (project.isDone) tokens.balanced else tokens.onSurfaceMuted
    )
    if (price != null) {
        val offer = Price(price, stock, state.settings.numberFormatMode)
        PriceButton(
            label = stringResource(R.string.action_deliver, project.delivered + 1, total),
            price = offer,
            enabled = offer.isAffordable,
            tag = OrbitTestTags.deliverButton(id.name),
            onClick = { onAction(SimInputEvent.DeliverToProject(id)) }
        )
    } else if (!project.isDone) {
        Button(
            onClick = { onAction(SimInputEvent.LaunchProject(id)) },
            shape = RoundedCornerShape(14.dp),
            colors =
                ButtonDefaults.buttonColors(containerColor = tokens.warningAmber, contentColor = tokens.onWarm),
            modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.launchButton(id.name))
        ) {
            Text(stringResource(launchLabelRes(id)), style = MaterialTheme.typography.titleMedium)
        }
        val note = if (project.shortFlights > 0) R.string.note_launch_again else R.string.note_launch_free
        Text(stringResource(note), style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
    }
}
