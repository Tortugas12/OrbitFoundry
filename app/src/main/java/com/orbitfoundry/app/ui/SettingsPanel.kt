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
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.platform.gpgs.GamesSignInState
import com.orbitfoundry.sim.DisplaySize
import com.orbitfoundry.sim.LossWarning
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.SettingsState
import com.orbitfoundry.sim.TemperatureUnit
import com.orbitfoundry.sim.ThemeId
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
internal fun SettingsPanel(
    settings: SettingsState,
    signInState: GamesSignInState,
    onUpdateSettings: (SettingsState) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onCloudSync: () -> Unit,
    onEnterCode: (String) -> Unit,
    onOpenCrewLog: () -> Unit,
    exits: MenuExits,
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
        OverlayHeader(title = stringResource(R.string.settings_title), exits = exits)
        DisplaySections(settings = settings, onUpdateSettings = onUpdateSettings)
        AudioHapticsSection(settings = settings, onUpdateSettings = onUpdateSettings)
        CrewSection(settings, onUpdateSettings, onOpenCrewLog)
        BackupSection(onExportJson = onExportJson, onImportJson = onImportJson)
        CloudSyncSection(signInState = signInState, onCloudSync = onCloudSync)
        CodeSection(onEnterCode)
    }
}

/** One row of choices, of which exactly one is picked. */
@Composable
private fun <T> ChoiceSection(
    title: String,
    options: List<T>,
    selected: T,
    nameOf: @Composable (T) -> String,
    tagOf: (T) -> String,
    onPick: (T) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (option in options) {
                val isSelected = option == selected
                Text(
                    text = nameOf(option),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) tokens.background else tokens.onSurface,
                    modifier =
                        Modifier
                            .weight(1f)
                            .testTag(tagOf(option))
                            .background(if (isSelected) tokens.primaryAccent else tokens.surfaceElevated, shape)
                            .border(1.dp, if (isSelected) tokens.primaryAccent else tokens.border, shape)
                            .selectable(selected = isSelected, role = Role.RadioButton) { onPick(option) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun DisplaySections(
    settings: SettingsState,
    onUpdateSettings: (SettingsState) -> Unit
) {
    ChoiceSection(
        title = stringResource(R.string.settings_theme),
        options = ThemeId.entries,
        selected = settings.themeId,
        nameOf = { stringResource(themeNameRes(it)) },
        tagOf = { OrbitTestTags.settingButton(it) },
        onPick = { onUpdateSettings(settings.copy(themeId = it)) }
    )
    ChoiceSection(
        title = stringResource(R.string.settings_display_size),
        options = DisplaySize.entries,
        selected = settings.displaySize,
        nameOf = { stringResource(displaySizeRes(it)) },
        tagOf = { OrbitTestTags.settingButton(it) },
        onPick = { onUpdateSettings(settings.copy(displaySize = it)) }
    )
    ChoiceSection(
        title = stringResource(R.string.settings_temperature),
        options = TemperatureUnit.entries,
        selected = settings.temperatureUnit,
        nameOf = { stringResource(unitNameRes(it)) },
        tagOf = { OrbitTestTags.settingButton(it) },
        onPick = { onUpdateSettings(settings.copy(temperatureUnit = it)) }
    )
    ChoiceSection(
        title = stringResource(R.string.settings_number_format),
        options = NumberFormatMode.entries,
        selected = settings.numberFormatMode,
        nameOf = { stringResource(formatNameRes(it)) },
        tagOf = { OrbitTestTags.settingButton(it) },
        onPick = { onUpdateSettings(settings.copy(numberFormatMode = it)) }
    )
    ChoiceSection(
        title = stringResource(R.string.settings_loss_warning),
        options = LossWarning.entries,
        selected = settings.lossWarning,
        nameOf = { stringResource(lossWarningRes(it)) },
        tagOf = { OrbitTestTags.settingButton(it) },
        onPick = { onUpdateSettings(settings.copy(lossWarning = it)) }
    )
    Text(
        text = stringResource(R.string.settings_loss_warning_note),
        style = MaterialTheme.typography.labelSmall,
        color = LocalOrbitColors.current.onSurfaceMuted
    )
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
private fun CrewSection(
    settings: SettingsState,
    onUpdateSettings: (SettingsState) -> Unit,
    onOpenLog: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.settings_crew), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_crew_speaks),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurface
            )
            Switch(
                checked = settings.crewSpeaks,
                onCheckedChange = { onUpdateSettings(settings.copy(crewSpeaks = it)) },
                modifier = Modifier.testTag(OrbitTestTags.CREW_SWITCH)
            )
        }
        val button = Modifier.fillMaxWidth().testTag(OrbitTestTags.CREW_LOG_BTN)
        OutlinedButton(onClick = onOpenLog, modifier = button) {
            Text(stringResource(R.string.action_crew_log), style = MaterialTheme.typography.labelSmall)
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
