package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** One group of choices, of which exactly one is picked. Wraps cleanly onto multiple rows when more than 3 options. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChoiceSection(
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
        if (options.size > 3) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (option in options) {
                    ChoiceChipText(
                        text = nameOf(option),
                        isSelected = option == selected,
                        tag = tagOf(option),
                        shape = shape,
                        onPick = { onPick(option) }
                    )
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (option in options) {
                    ChoiceChipText(
                        text = nameOf(option),
                        isSelected = option == selected,
                        tag = tagOf(option),
                        shape = shape,
                        onPick = { onPick(option) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceChipText(
    text: String,
    isSelected: Boolean,
    tag: String,
    shape: RoundedCornerShape,
    onPick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = if (isSelected) tokens.background else tokens.onSurface,
        modifier =
            modifier
                .testTag(tag)
                .background(if (isSelected) tokens.primaryAccent else tokens.surfaceElevated, shape)
                .border(1.dp, if (isSelected) tokens.primaryAccent else tokens.border, shape)
                .selectable(selected = isSelected, role = Role.RadioButton) { onPick() }
                .padding(horizontal = 10.dp, vertical = 10.dp)
    )
}

@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchModifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = switchModifier)
    }
}
