package com.orbitfoundry.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.RemovalReport
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Before a building goes: what the planet does without it, and what comes back for it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DismantleSection(
    report: RemovalReport,
    settings: SettingsState,
    onKeep: () -> Unit,
    onDismantle: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val view = remember { BringIntoViewRequester() }
    // It opens at the very end of the panel, where it would often be out of sight.
    LaunchedEffect(view) { view.bringIntoView() }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(view)
                .testTag(OrbitTestTags.DISMANTLE_REPORT)
                .background(tokens.surfaceElevated, RoundedCornerShape(12.dp))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Title(
            stringResource(R.string.dismantle_title),
            Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            }
        )
        RemovalStats(report, settings)
        if (report.refund.isNotEmpty()) {
            Title(stringResource(R.string.dismantle_refund), Modifier.semantics { heading() })
            PriceLine(
                Price(report.refund, report.refund, settings.numberFormatMode),
                tokens.balanced,
                Alignment.Start,
                Modifier.testTag(OrbitTestTags.DISMANTLE_REFUND)
            )
        }
        if (report.losesChoice) Note(stringResource(R.string.dismantle_choice))
        if (report.overfillsSilo) Note(stringResource(R.string.dismantle_overfills))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onKeep, modifier = Modifier.weight(1f).testTag(OrbitTestTags.KEEP_BTN)) {
                Text(stringResource(R.string.action_keep), style = MaterialTheme.typography.labelLarge)
            }
            Button(
                onClick = onDismantle,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.background
                    ),
                modifier = Modifier.weight(1f).testTag(OrbitTestTags.DISMANTLE_CONFIRM_BTN)
            ) {
                Text(stringResource(R.string.action_dismantle), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Title(
    text: String,
    modifier: Modifier
) = Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    color = LocalOrbitColors.current.onSurface,
    modifier = modifier
)

@Composable
private fun Note(text: String) =
    Text(text = text, style = MaterialTheme.typography.labelSmall, color = LocalOrbitColors.current.onSurfaceMuted)
