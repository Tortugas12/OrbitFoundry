package com.orbitfoundry.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionPreview
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Modernization
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.SiloInputEvent
import com.orbitfoundry.sim.SiloState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Named after its version once it has one. */
@Composable
internal fun siloName(silo: SiloState): String =
    stringResource(silo.version?.let { siloVersionText(it).name } ?: R.string.silo_name)

/** How the space of the common silo is split, and how there can be more of it. */
@Composable
internal fun SiloPanel(
    state: GameState,
    body: BodyState,
    onAction: (SimInputEvent) -> Unit,
    exits: MenuExits
) {
    val silo = body.silo
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    val draft = remember(silo.shares) { SpaceDraft(silo.shares) }
    Column(
        modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.SILO_PANEL),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val room = stringResource(R.string.silo_capacity, NumberFormatter.format(CommonSilo.capacity(silo), mode))
        val title = stringResource(R.string.building_level, siloName(silo), silo.level)
        PanelHeader(title, room, OrbitTestTags.PANEL_CLOSE_BTN, exits)
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(remember { ScrollState(0) }),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.silo_desc),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurfaceMuted
            )
            if (silo.isRefitting) RefitNote(silo.refitSec)
            SpaceSection(state, body, draft)
            SiloVersion(state, body, onAction)
            SiloUpgrade(state, body, onAction)
        }
        if (draft.isChanged) SpaceDecision(state, body, draft, onAction)
    }
}

@Composable
private fun SiloVersion(
    state: GameState,
    body: BodyState,
    onAction: (SimInputEvent) -> Unit
) {
    val chosen = body.silo.version
    if (!CommonSilo.canPickVersion(body.silo)) return
    var changing by remember(chosen) { mutableStateOf(chosen == null) }
    if (chosen == null) {
        Text(stringResource(R.string.evolution_version), style = MaterialTheme.typography.titleMedium)
    } else {
        OptionText(siloVersionText(chosen))
        TextButton(onClick = { changing = !changing }) {
            Text(stringResource(R.string.action_change), style = MaterialTheme.typography.labelMedium)
        }
    }
    if (!changing) return
    for (option in EvolutionOption.entries.filter { it != chosen }) {
        val action = SiloInputEvent.ChooseVersion(body.id, option)
        val tag = OrbitTestTags.evolutionButton(OrbitTestTags.SILO, option.name)
        OptionCard(state, body, action, siloVersionText(option), tag, onAction)
    }
    val note = if (chosen == null) R.string.note_evolution_fee else R.string.note_evolution_change
    Text(
        text = stringResource(note),
        style = MaterialTheme.typography.labelSmall,
        color = LocalOrbitColors.current.onSurfaceMuted
    )
}

@Composable
private fun SiloUpgrade(
    state: GameState,
    body: BodyState,
    onAction: (SimInputEvent) -> Unit
) {
    if (body.silo.level >= Catalog.MAX_LEVEL) {
        Text(stringResource(R.string.max_level), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val action = SiloInputEvent.Upgrade(body.id)
    val price = Price(ActionProcessor.costOf(state, action), body.stockpiles, state.settings.numberFormatMode)
    val effect = remember(state) { ActionPreview.of(state, body.id, action) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        effect?.let { EffectSummary(it, state.settings) }
        PriceButton(
            label = stringResource(R.string.action_upgrade, body.silo.level + 1),
            price = price,
            enabled = price.isAffordable,
            tag = OrbitTestTags.UPGRADE_BTN,
            onClick = { onAction(action) }
        )
        NewLookNote(
            state,
            action,
            look = Modernization.lookOf(body),
            source = Modernization.sourceFor(body.silo.level + 1, body.id)
        )
    }
}
