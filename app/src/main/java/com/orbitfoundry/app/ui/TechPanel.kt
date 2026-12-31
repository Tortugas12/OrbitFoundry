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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.RetroUpgradeDef
import com.orbitfoundry.sim.RetroUpgrades
import com.orbitfoundry.sim.TechChoiceId
import com.orbitfoundry.sim.TechPairId
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun TechPanel(
    gameState: GameState,
    onSelectTech: (TechChoiceId) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .background(tokens.surface, RoundedCornerShape(14.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(14.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OverlayHeader(title = stringResource(R.string.tech_panel_title), onClose = onClose)
        Text(
            text = stringResource(R.string.tech_panel_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurfaceMuted
        )
        for (pair in TechPairId.entries) {
            val choices = TechChoiceId.entries.filter { it.pairId == pair }
            val chosen = choices.firstOrNull { it in gameState.selectedTechs }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(techPairRes(pair)),
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.primaryAccent
                )
                for (choice in choices) {
                    val isSelected = chosen == choice
                    val isLocked = chosen != null && chosen != choice
                    TechChoiceCard(
                        choice = choice,
                        isSelected = isSelected,
                        isLocked = isLocked,
                        onSelect = { onSelectTech(choice) }
                    )
                }
            }
        }
        BreakthroughSection(gameState)
    }
}

/** All cross-planet upgrades: what each does, and what to ship where to get it. */
@Composable
private fun BreakthroughSection(gameState: GameState) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier = Modifier.testTag(OrbitTestTags.BREAKTHROUGH_LIST),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.retro_section_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.primaryAccent
        )
        Text(
            text = stringResource(R.string.retro_section_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        for (upgrade in RetroUpgrades.all()) {
            BreakthroughCard(
                upgrade = upgrade,
                unlocked = upgrade.id in gameState.retroUpgradesUnlocked,
                progress = RetroUpgrades.progressFraction(gameState, upgrade.id)
            )
        }
    }
}

@Composable
private fun BreakthroughCard(
    upgrade: RetroUpgradeDef,
    unlocked: Boolean,
    progress: Double
) {
    val tokens = LocalOrbitColors.current
    val targets =
        if (upgrade.targetBodies.size == BodyId.entries.size) {
            stringResource(R.string.retro_any_body)
        } else {
            upgrade.targetBodies.map { stringResource(bodyNameRes(it)) }
                .joinToString(stringResource(R.string.list_separator))
        }
    val status =
        if (unlocked) {
            stringResource(R.string.retro_unlocked_badge)
        } else {
            stringResource(
                R.string.retro_delivery_goal,
                stringResource(resourceNameRes(upgrade.resource)),
                stringResource(bodyNameRes(upgrade.originBody)),
                targets,
                NumberFormatter.formatPercent(progress)
            )
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .border(1.dp, if (unlocked) tokens.balanced else tokens.border, RoundedCornerShape(10.dp))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(retroUpgradeNameRes(upgrade.id)),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurface
        )
        Text(
            text = stringResource(retroUpgradeDescRes(upgrade.id)),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            color = if (unlocked) tokens.balanced else tokens.primaryAccent
        )
    }
}

@Composable
private fun TechChoiceCard(
    choice: TechChoiceId,
    isSelected: Boolean,
    isLocked: Boolean,
    onSelect: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val borderColor =
        when {
            isSelected -> tokens.balanced
            isLocked -> tokens.border
            else -> tokens.primaryAccent.copy(alpha = 0.5f)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(techNameRes(choice)),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurface
            )
            Text(
                text = stringResource(techDescRes(choice)),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
            )
        }
        val labelRes =
            when {
                isSelected -> R.string.tech_selected
                isLocked -> R.string.tech_locked_conflict
                else -> R.string.tech_select_action
            }
        Button(onClick = onSelect, enabled = !isSelected && !isLocked) {
            Text(text = stringResource(labelRes), style = MaterialTheme.typography.labelSmall)
        }
    }
}
