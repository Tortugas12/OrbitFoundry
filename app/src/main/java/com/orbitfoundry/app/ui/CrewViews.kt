package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.CrewLine
import com.orbitfoundry.sim.CrewLog
import com.orbitfoundry.ui.components.CrewPortrait
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlinx.coroutines.delay

private const val MESSAGE_SHOWN_MS = 7_000L

/** Goes away by itself and never covers the ground. A tap opens everything said so far. */
@Composable
internal fun CrewMessage(
    line: CrewLine,
    onShown: () -> Unit,
    onOpenLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val latestShown by rememberUpdatedState(onShown)
    val shape = RoundedCornerShape(18.dp)
    LaunchedEffect(line) {
        delay(MESSAGE_SHOWN_MS)
        latestShown()
    }
    CrewLineRow(
        line = line,
        modifier =
            modifier
                .padding(horizontal = 8.dp)
                .widthIn(max = 440.dp)
                .testTag(OrbitTestTags.CREW_MESSAGE)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .clip(shape)
                .background(tokens.surface.copy(alpha = 0.94f))
                .border(1.dp, tokens.border, shape)
                .clickable(role = Role.Button, onClick = onOpenLog)
                .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun CrewLineRow(
    line: CrewLine,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CrewPortrait(line.speaker, Modifier.size(38.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = stringResource(crewNameRes(line.speaker)),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
            )
            Text(
                text = stringResource(crewLineRes(line)),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.onSurface
            )
        }
    }
}

/** Everything the crew has said, newest first. */
@Composable
internal fun CrewLogPanel(
    log: CrewLog,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier =
            modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .testTag(OrbitTestTags.CREW_LOG)
                .background(tokens.surface, shape)
                .border(1.dp, tokens.border, shape)
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OverlayHeader(title = stringResource(R.string.action_crew_log), onClose = onClose)
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (log.lines.isEmpty()) {
                Text(stringResource(R.string.crew_log_empty), style = MaterialTheme.typography.bodyMedium)
            }
            for (line in log.lines.reversed()) CrewLineRow(line, Modifier.fillMaxWidth())
        }
    }
}
