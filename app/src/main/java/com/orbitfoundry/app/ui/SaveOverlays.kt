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
import com.orbitfoundry.app.viewmodel.SaveNotice
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.OfflineCatchUpEngine
import com.orbitfoundry.sim.OfflineSummary
import com.orbitfoundry.ui.theme.LocalOrbitColors

private const val AWAY_PERCENT = (OfflineCatchUpEngine.AWAY_PACE * 100).toInt()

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
                    AWAY_PERCENT
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.primaryAccent
        )
        if (summary.wasCapped) {
            Text(
                text = stringResource(R.string.offline_capped),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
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
    val levels = state.bodies.values.sumOf { body -> body.pads.sumOf { it.level } }
    val districts = state.bodies.values.filter { it.unlocked }.sumOf { it.openDistricts.size }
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
                    R.string.conflict_summary,
                    districts,
                    levels,
                    NumberFormatter.formatDuration(state.simTimeSec.toLong())
                ),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    }
}

@Composable
internal fun SaveNoticeCard(
    notice: SaveNotice,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val (title, text) =
        when (notice) {
            SaveNotice.OUTDATED -> R.string.notice_outdated_title to R.string.notice_outdated_text
            SaveNotice.NEWER_ON_DEVICE -> R.string.notice_newer_title to R.string.notice_newer_text
            SaveNotice.NEWER_IN_CLOUD -> R.string.notice_newer_title to R.string.notice_newer_cloud_text
        }
    Column(
        modifier =
            modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag(OrbitTestTags.SAVE_NOTICE_CARD)
                .background(tokens.surface, RoundedCornerShape(14.dp))
                .border(1.dp, tokens.primaryAccent, RoundedCornerShape(14.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, color = tokens.onSurface)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = tokens.onSurface)
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
            Text(text = stringResource(R.string.offline_continue))
        }
    }
}
