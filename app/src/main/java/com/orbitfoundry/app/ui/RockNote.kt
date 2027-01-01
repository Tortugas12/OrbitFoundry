package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.Deposits
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Pad
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.ceil

private const val SECONDS_PER_MINUTE = 60.0

/** In the Belt: how full the rock below is and what that does to a miner. Nothing at all on other worlds. */
@Composable
internal fun RockNote(
    state: GameState,
    body: BodyState,
    pad: Pad
) {
    if (!Catalog.bodyDef(body.id).hasRocks) return
    val tokens = LocalOrbitColors.current
    val rock = Deposits.rockAt(body, pad.index)
    val work = NumberFormatter.formatPercent(Deposits.workFactor(ModuleType.ORE_EXTRACTOR, body, pad.index))
    if (rock == null) {
        // Only a miner has anything to do with rocks.
        if (Deposits.isMiner(pad.activeType)) {
            Text(
                text = stringResource(R.string.rock_none, work),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.warningAmber
            )
        }
        return
    }
    val isLow = rock.left <= Deposits.NEARLY_EMPTY
    val arrives = Deposits.arrivesInSec(body, state, pad.index)
    val color = if (isLow) tokens.warningAmber else tokens.onSurface
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.ROCK_NOTE)
                .background(tokens.surfaceElevated, RoundedCornerShape(12.dp))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = MaterialTheme.typography.labelMedium
            Text(stringResource(R.string.rock_title), style = style, color = tokens.onSurface)
            val left = NumberFormatter.formatPercent(rock.left)
            Text(stringResource(R.string.rock_left, left), style = style, color = color)
        }
        val shape = RoundedCornerShape(4.dp)
        Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(shape).background(tokens.background)) {
            Box(Modifier.fillMaxWidth(rock.left.toFloat()).fillMaxHeight().background(color, shape))
        }
        Text(
            text =
                when {
                    arrives != null ->
                        stringResource(R.string.rock_drifting, ceil(arrives / SECONDS_PER_MINUTE).toInt())
                    isLow -> stringResource(R.string.rock_low, work)
                    else -> stringResource(R.string.rock_working, work)
                },
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    }
}
