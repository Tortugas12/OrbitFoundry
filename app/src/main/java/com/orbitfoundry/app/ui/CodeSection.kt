package com.orbitfoundry.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** For trying things out: a code jumps ahead in the game. */
@Composable
internal fun CodeSection(onEnterCode: (String) -> Unit) {
    val tokens = LocalOrbitColors.current
    var code by rememberSaveable { mutableStateOf("") }
    val enter = { if (code.isNotBlank()) onEnterCode(code) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.settings_code_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text(stringResource(R.string.settings_code_label)) },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                keyboardActions = KeyboardActions(onDone = { enter() }),
                modifier = Modifier.weight(1f).testTag(OrbitTestTags.CODE_FIELD)
            )
            OutlinedButton(onClick = enter, modifier = Modifier.testTag(OrbitTestTags.CODE_BTN)) {
                Text(stringResource(R.string.settings_code_enter), style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(
            text = stringResource(R.string.settings_code_note),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    }
}
