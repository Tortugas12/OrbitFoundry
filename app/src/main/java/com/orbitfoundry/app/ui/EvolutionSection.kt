package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionPreview
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.EvolutionTier
import com.orbitfoundry.sim.Evolutions
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Pad
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Named after its version once it has one. */
@Composable
internal fun buildingName(pad: Pad): String {
    val type = pad.activeType ?: return stringResource(R.string.pad_empty)
    val version = pad.version?.let { evolutionTextOf(type, EvolutionTier.VERSION, it) }
    return stringResource(version?.name ?: moduleNameRes(type))
}

@Composable
internal fun RefitNote(pad: Pad) {
    Text(
        text = stringResource(R.string.refit_note, NumberFormatter.formatDuration(pad.refitSec.toLong())),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalOrbitColors.current.warningAmber
    )
}

/** The choices this building offers or has made. Nothing here ever holds up an upgrade. */
@Composable
internal fun EvolutionSection(
    state: GameState,
    body: BodyState,
    pad: Pad,
    onAction: (SimInputEvent) -> Unit
) {
    val type = pad.activeType ?: return
    val tokens = LocalOrbitColors.current
    for (tier in EvolutionTier.entries) {
        if (Evolutions.isOpen(state, pad, tier)) {
            EvolutionChoice(state, body, pad, tier, onAction)
        } else if (pad.level >= tier.level && type == ModuleType.ORE_EXTRACTOR) {
            Text(
                text = stringResource(R.string.evolution_needs_drilling),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
        }
    }
}

@Composable
private fun EvolutionChoice(
    state: GameState,
    body: BodyState,
    pad: Pad,
    tier: EvolutionTier,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val type = pad.activeType ?: return
    val chosen = pad.choice(tier)
    var changing by remember(pad.index, chosen) { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .border(1.dp, if (chosen == null) tokens.primaryAccent else tokens.border, shape)
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (chosen == null) {
            val title = if (tier == EvolutionTier.VERSION) R.string.evolution_version else R.string.evolution_specialty
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
        } else {
            OptionText(type, tier, chosen)
            TextButton(onClick = { changing = !changing }) {
                Text(stringResource(R.string.action_change), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (chosen == null || changing) {
            for (option in EvolutionOption.entries.filter { it != chosen }) {
                OptionCard(state, body, SimInputEvent.ChooseEvolution(body.id, pad.index, tier, option), type, onAction)
            }
            val note = if (chosen == null) R.string.note_evolution_fee else R.string.note_evolution_change
            Text(stringResource(note), style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
        }
    }
}

@Composable
private fun OptionText(
    type: ModuleType,
    tier: EvolutionTier,
    option: EvolutionOption
) {
    val tokens = LocalOrbitColors.current
    val text = evolutionTextOf(type, tier, option) ?: return
    Text(stringResource(text.name), style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
    Text(stringResource(text.desc), style = MaterialTheme.typography.labelMedium, color = tokens.onSurfaceMuted)
}

@Composable
private fun OptionCard(
    state: GameState,
    body: BodyState,
    action: SimInputEvent.ChooseEvolution,
    type: ModuleType,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val price = Price(ActionProcessor.costOf(state, action), body.stockpiles, state.settings.numberFormatMode)
    val effect = remember(state, action) { ActionPreview.of(state, body.id, action) }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(12.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OptionText(type, action.tier, action.option)
        effect?.let { EffectSummary(effectLines(it, state.settings)) }
        PriceButton(
            label = stringResource(R.string.action_choose),
            price = price,
            enabled = price.isAffordable,
            tag = OrbitTestTags.evolutionButton(action.tier.name, action.option.name),
            onClick = { onAction(action) }
        )
    }
}
