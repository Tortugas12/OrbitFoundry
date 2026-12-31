package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.sim.ThemeId
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun SettingsPanel(
    settings: SettingsState,
    signInState: GamesSignInState,
    onUpdateSettings: (SettingsState) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onCloudSync: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .testTag(OrbitTestTags.SETTINGS_PANEL)
                .background(tokens.surface, RoundedCornerShape(14.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(14.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OverlayHeader(title = stringResource(R.string.settings_title), onClose = onClose)
        ThemeSelectorSection(settings = settings, onUpdateSettings = onUpdateSettings)
        FormatSelectorSection(settings = settings, onUpdateSettings = onUpdateSettings)
        AudioHapticsSection(settings = settings, onUpdateSettings = onUpdateSettings)
        BackupSection(onExportJson = onExportJson, onImportJson = onImportJson)
        CloudSyncSection(signInState = signInState, onCloudSync = onCloudSync)
    }
}

@Composable
private fun ThemeSelectorSection(
    settings: SettingsState,
    onUpdateSettings: (SettingsState) -> Unit
) {
    val tokens = LocalOrbitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.settings_theme),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (theme in ThemeId.entries) {
                val selected = settings.themeId == theme
                Text(
                    text = stringResource(themeNameRes(theme)),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) tokens.background else tokens.onSurface,
                    modifier =
                        Modifier
                            .weight(1f)
                            .testTag(OrbitTestTags.themeButton(theme.name))
                            .background(
                                color = if (selected) tokens.primaryAccent else tokens.surfaceElevated,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .border(
                                1.dp,
                                if (selected) tokens.primaryAccent else tokens.border,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onUpdateSettings(settings.copy(themeId = theme)) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun FormatSelectorSection(
    settings: SettingsState,
    onUpdateSettings: (SettingsState) -> Unit
) {
    val tokens = LocalOrbitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.settings_number_format),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (mode in NumberFormatMode.entries) {
                val selected = settings.numberFormatMode == mode
                Text(
                    text = stringResource(formatNameRes(mode)),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) tokens.background else tokens.onSurface,
                    modifier =
                        Modifier
                            .weight(1f)
                            .testTag(OrbitTestTags.formatButton(mode.name))
                            .background(
                                color = if (selected) tokens.primaryAccent else tokens.surfaceElevated,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .border(
                                1.dp,
                                if (selected) tokens.primaryAccent else tokens.border,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onUpdateSettings(settings.copy(numberFormatMode = mode)) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun AudioHapticsSection(
    settings: SettingsState,
    onUpdateSettings: (SettingsState) -> Unit
) {
    val tokens = LocalOrbitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.settings_audio_haptics),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_sfx_mute),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurface
            )
            Switch(
                checked = settings.sfxMuted,
                onCheckedChange = { onUpdateSettings(settings.copy(sfxMuted = it)) }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_haptics_mute),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurface
            )
            Switch(
                checked = settings.hapticsMuted,
                onCheckedChange = { onUpdateSettings(settings.copy(hapticsMuted = it)) }
            )
        }
    }
}

@Composable
private fun BackupSection(
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.settings_backup_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.settings_export_json), style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.settings_import_json), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun CloudSyncSection(
    signInState: GamesSignInState,
    onCloudSync: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val statusText =
        when (signInState) {
            GamesSignInState.LocalOnly -> stringResource(R.string.settings_cloud_local_only)
            is GamesSignInState.SignedIn -> stringResource(R.string.settings_cloud_signed_in, signInState.playerName)
            GamesSignInState.Unavailable -> stringResource(R.string.settings_cloud_unavailable)
        }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.settings_cloud_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        Text(text = statusText, style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
        Button(onClick = onCloudSync, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(R.string.settings_cloud_sync_now), style = MaterialTheme.typography.labelSmall)
        }
    }
}
