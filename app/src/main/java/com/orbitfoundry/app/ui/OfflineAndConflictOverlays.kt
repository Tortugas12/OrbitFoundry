package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.OfflineSummary
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun OfflineSummaryCard(
    summary: OfflineSummary,
    mode: NumberFormatMode,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag(OrbitTestTags.OFFLINE_SUMMARY_CARD)
                .background(tokens.surface, RoundedCornerShape(14.dp))
                .border(1.dp, tokens.primaryAccent, RoundedCornerShape(14.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.offline_title),
            style = MaterialTheme.typography.titleLarge,
            color = tokens.onSurface
        )
        Text(
            text =
                stringResource(
                    R.string.offline_duration,
                    NumberFormatter.formatDuration(summary.simulatedSeconds),
                    summary.ticksExecuted
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.primaryAccent
        )
        if (summary.wasCapped) {
            Text(
                text = stringResource(R.string.offline_capped),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.warningAmber
            )
        }
        Text(
            text = stringResource(R.string.offline_note),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        for ((res, delta) in summary.resourceDeltas) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = stringResource(resourceNameRes(res)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onSurface
                )
                val prefix = if (delta >= 0.0) "+" else ""
                Text(
                    text = "$prefix${NumberFormatter.format(delta, mode)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (delta >= 0.0) tokens.balanced else tokens.onSurface
                )
            }
        }
        if (summary.dysonSegmentsGained > 0) {
            Text(
                text = stringResource(R.string.offline_dyson_gain, summary.dysonSegmentsGained),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primaryAccent
            )
        }
        AchievedWhileAway(summary)
        if (summary.shuttlesDelivered > 0) {
            Text(
                text = stringResource(R.string.offline_shuttles_gain, summary.shuttlesDelivered),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
            )
        }
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
            Text(text = stringResource(R.string.offline_continue))
        }
    }
}

@Composable
private fun AchievedWhileAway(summary: OfflineSummary) {
    val milestones =
        summary.milestonesReached.map { stringResource(R.string.msg_milestone, stringResource(milestoneNameRes(it))) }
    val breakthroughs =
        summary.retroUpgradesUnlocked.map {
            stringResource(R.string.offline_retro_gain, stringResource(retroUpgradeNameRes(it)))
        }
    for (line in milestones + breakthroughs) {
        Text(text = line, style = MaterialTheme.typography.labelMedium, color = LocalOrbitColors.current.balanced)
    }
}

@Composable
fun CloudConflictDialog(
    localState: GameState,
    cloudState: GameState,
    onPickLocal: () -> Unit,
    onPickCloud: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag(OrbitTestTags.CLOUD_CONFLICT_DIALOG)
                .background(tokens.surface, RoundedCornerShape(14.dp))
                .border(1.dp, tokens.warningAmber, RoundedCornerShape(14.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.conflict_title),
            style = MaterialTheme.typography.titleLarge,
            color = tokens.onSurface
        )
        Text(
            text = stringResource(R.string.conflict_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurfaceMuted
        )
        ConflictOptionSummary(label = stringResource(R.string.conflict_local), state = localState)
        ConflictOptionSummary(label = stringResource(R.string.conflict_cloud), state = cloudState)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPickLocal, modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.conflict_local), style = MaterialTheme.typography.labelSmall)
            }
            Button(onClick = onPickCloud, modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.conflict_cloud), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ConflictOptionSummary(
    label: String,
    state: GameState
) {
    val tokens = LocalOrbitColors.current
    val unlockedBodies = state.bodies.values.count { it.unlocked }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = tokens.primaryAccent)
        Text(
            text =
                stringResource(
                    R.string.conflict_summary_v2,
                    state.currentSystem.name,
                    state.prestige.jumpsCompleted,
                    unlockedBodies,
                    state.dyson.segmentsCompleted,
                    state.dyson.totalSegments,
                    state.retroUpgradesUnlocked.size,
                    NumberFormatter.formatDuration(state.simTimeSec.toLong())
                ),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    }
}
