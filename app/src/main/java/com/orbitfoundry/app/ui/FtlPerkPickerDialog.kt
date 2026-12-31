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
import com.orbitfoundry.sim.FtlBlueprintPerkId
import com.orbitfoundry.sim.FtlPrestige
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun FtlPerkPickerDialog(
    gameState: GameState,
    onSelectPerk: (FtlBlueprintPerkId) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .testTag(OrbitTestTags.FTL_PERK_PICKER_DIALOG)
                .background(tokens.surface, RoundedCornerShape(14.dp))
                .border(1.dp, tokens.primaryAccent, RoundedCornerShape(14.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.ftl_perk_picker_title),
            style = MaterialTheme.typography.titleLarge,
            color = tokens.primaryAccent
        )
        Text(
            text = stringResource(R.string.ftl_perk_picker_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurfaceMuted
        )
        for (perk in FtlBlueprintPerkId.entries) {
            FtlPerkCard(
                perk = perk,
                rank = FtlPrestige.rankOf(gameState, perk),
                onSelect = { onSelectPerk(perk) }
            )
        }
    }
}

@Composable
private fun FtlPerkCard(
    perk: FtlBlueprintPerkId,
    rank: Int,
    onSelect: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val maxed = rank >= perk.maxRank
    val borderColor = if (maxed) tokens.border else tokens.primaryAccent.copy(alpha = 0.45f)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(ftlPerkNameRes(perk)),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.onSurface
            )
            Text(
                text =
                    if (maxed) {
                        stringResource(R.string.ftl_perk_maxed)
                    } else {
                        stringResource(R.string.ftl_perk_rank, rank, perk.maxRank)
                    },
                style = MaterialTheme.typography.labelSmall,
                color = if (maxed) tokens.warningAmber else tokens.balanced
            )
        }
        Text(
            text = stringResource(ftlPerkDescRes(perk)),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        Button(
            onClick = onSelect,
            enabled = !maxed,
            modifier = Modifier.fillMaxWidth()
        ) {
            val labelRes = if (maxed) R.string.ftl_perk_maxed else R.string.ftl_perk_select
            Text(text = stringResource(labelRes), style = MaterialTheme.typography.labelMedium)
        }
    }
}
