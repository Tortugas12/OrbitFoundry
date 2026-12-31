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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.ui.components.BudgetMeterBar
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun DysonFtlPanel(
    gameState: GameState,
    onFtlJump: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val dyson = gameState.dyson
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
        OverlayHeader(title = stringResource(R.string.dyson_title), onClose = onClose)
        BudgetMeterBar(
            label =
                stringResource(
                    R.string.dyson_progress,
                    dyson.segmentsCompleted,
                    dyson.totalSegments,
                    NumberFormatter.formatPercent(dyson.progressFraction)
                ),
            valueText = NumberFormatter.formatPercent(dyson.progressFraction),
            fraction = dyson.progressFraction.toFloat(),
            barColor = tokens.primaryAccent
        )
        DysonShellPicture(gameState = gameState)
        DysonMilestoneSection(gameState = gameState)
        DysonEscrowSection(gameState = gameState)
        PrestigeSection(gameState = gameState)
        Button(
            onClick = onFtlJump,
            enabled = dyson.isComplete,
            modifier = Modifier.fillMaxWidth(),
            colors = warmButtonColors()
        ) {
            val labelRes = if (dyson.isComplete) R.string.dyson_jump_action else R.string.dyson_jump_locked
            Text(text = stringResource(labelRes), style = MaterialTheme.typography.labelMedium)
        }
        Text(
            text = stringResource(R.string.dyson_archived_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        if (gameState.prestige.archivedSystems.isEmpty()) {
            Text(
                text = stringResource(R.string.dyson_archived_empty),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
            )
        } else {
            for (archived in gameState.prestige.archivedSystems) {
                Text(
                    text =
                        stringResource(
                            R.string.dyson_archived_item,
                            archived.info.name,
                            archived.info.spectralClass,
                            archived.relicsEarned,
                            archived.blueprintsEarned
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurfaceMuted
                )
            }
        }
        Text(
            text =
                stringResource(
                    R.string.dyson_run_time,
                    NumberFormatter.formatDuration(gameState.simTimeSec.toLong())
                ),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    }
}

@Composable
private fun DysonEscrowSection(gameState: GameState) {
    val tokens = LocalOrbitColors.current
    val mode = gameState.settings.numberFormatMode
    Text(
        text = stringResource(R.string.dyson_escrow_title),
        style = MaterialTheme.typography.titleMedium,
        color = tokens.onSurface
    )
    if (gameState.dyson.escrow.isEmpty()) {
        Text(
            text = stringResource(R.string.dyson_escrow_empty),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (res in Catalog.dysonResources()) {
                val have = gameState.dyson.escrow[res] ?: 0.0
                val need = Catalog.dysonSegmentCost()[res] ?: 0.0
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = stringResource(resourceNameRes(res)),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onSurfaceMuted
                    )
                    Text(
                        text = "${NumberFormatter.format(have, mode)} / ${NumberFormatter.format(need, mode)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun PrestigeSection(gameState: GameState) {
    val tokens = LocalOrbitColors.current
    val prestige = gameState.prestige
    val mode = gameState.settings.numberFormatMode
    val multText = NumberFormatter.format(prestige.productionMultiplier, mode)
    val payout = com.orbitfoundry.sim.FtlPrestige.previewRelicPayout(gameState)
    val perkMultText = NumberFormatter.format(payout.perkMultiplier, mode)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(R.string.dyson_prestige_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.primaryAccent
        )
        Text(
            text = stringResource(R.string.dyson_relics, prestige.starChartRelics),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurface
        )
        Text(
            text = stringResource(R.string.dyson_blueprints, prestige.ftlBlueprints),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurface
        )
        Text(
            text = stringResource(R.string.dyson_multiplier, multText),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.balanced
        )
        Text(
            text = stringResource(R.string.ftl_payout_preview, payout.totalRelics),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.warningAmber
        )
        Text(
            text =
                stringResource(
                    R.string.ftl_payout_breakdown,
                    payout.baseRelics,
                    payout.retroUpgradeBonus,
                    payout.allBodiesPeakBonus + payout.overflowPerkBonus,
                    perkMultText
                ),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        if (gameState.ftlBlueprintPerksUnlocked.isNotEmpty()) {
            for ((perk, rank) in gameState.ftlBlueprintPerksUnlocked) {
                Text(
                    text =
                        stringResource(
                            R.string.joined_facts,
                            stringResource(ftlPerkNameRes(perk)),
                            stringResource(R.string.ftl_perk_rank, rank, perk.maxRank)
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primaryAccent
                )
            }
        }
    }
}
