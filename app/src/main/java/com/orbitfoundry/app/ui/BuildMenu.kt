package com.orbitfoundry.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyBudget
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BuildingReport
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Ice
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.Thermometer
import com.orbitfoundry.ui.components.ThermometerReading
import com.orbitfoundry.ui.scene.BuildingSprites
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
internal fun BuildMenu(
    state: GameState,
    bodyId: BodyId,
    padIndex: Int,
    suggested: ModuleType?,
    onPick: (ModuleType) -> Unit
) {
    val options = remember(state, padIndex, suggested) { buildOptions(state, bodyId, padIndex, suggested) }
    val pool = ActionProcessor.addMaps(state.body(bodyId).stockpiles, state.body(bodyId).pads[padIndex].investedCost)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val (fitting, others) = options.partition { it.fits }
        val budget = remember(state, bodyId) { ThrottleCalculator.computeBodyBudget(state.body(bodyId), state) }
        // Only a building that would be replaced has numbers to compare with.
        val now = remember(state, padIndex) { BuildingReport.of(state, bodyId, padIndex) }
        for ((group, title) in listOf(fitting to R.string.build_best_here, others to R.string.build_others)) {
            if (group.isEmpty()) continue
            val share = NumberFormatter.formatPercent(Districts.FIT_BONUS)
            Text(
                text = stringResource(title, share),
                style = MaterialTheme.typography.labelLarge,
                color = LocalOrbitColors.current.onSurfaceMuted,
                modifier = Modifier.semantics { heading() }
            )
            for (option in group) BuildRow(option, pool, state, budget, now, onPick)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildRow(
    option: BuildOption,
    pool: Map<ResourceType, Double>,
    state: GameState,
    budget: BodyBudget,
    now: BuildingReport?,
    onPick: (ModuleType) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val price = Price(option.cost, pool, state.settings.numberFormatMode)
    val shape = RoundedCornerShape(12.dp)
    val spriteAlpha = if (option.affordable) 1f else 0.5f
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.buildButton(option.type.name))
                .clip(shape)
                .background(tokens.surfaceElevated)
                .border(if (option.isSuggested) 2.dp else 1.dp, frameColor(option), shape)
                .clickable(role = Role.Button) { onPick(option.type) }
                .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painter = painterResource(BuildingSprites.resIdFor(budget.bodyId, option.type)),
            contentDescription = null,
            alpha = spriteAlpha,
            modifier = Modifier.size(52.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(moduleNameRes(option.type)),
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.onSurface
                )
                if (option.isSuggested) Tag(stringResource(R.string.tag_suggested), tokens.primaryAccent)
            }
            Text(
                text = stringResource(moduleDescRes(option.type)),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
            )
            option.effect?.let { effect ->
                val next = effect.building
                if (now != null && next != null) {
                    BuildingStats(now, next, state.settings, onlyChanges = true)
                    SpeedChanges(effect)
                } else {
                    EffectSummary(effect, state.settings)
                }
                if (option.isInShade) {
                    SunlightNote()
                } else {
                    PowerPreview(budget, effect)
                }
                for ((district, change) in effect.temperature) {
                    if (shownDegrees(change, state.settings.temperatureUnit) == 0L) continue
                    val coldest =
                        if (Ice.isDrill(option.type)) {
                            Ice.coldLimit(district, state)
                        } else {
                            Ice.coldLimitNow(state.body(budget.bodyId), district, state)
                        }
                    val reading = ThermometerReading.of(budget.bodyId, change.before, change.after, coldest)
                    Thermometer(reading, isSlim = true)
                }
            }
            BuildPrice(price)
        }
    }
}

/** The whole card can be pressed. This part looks like the button, so that it is clear what a press does and costs. */
@Composable
private fun BuildPrice(price: Price) {
    val tokens = LocalOrbitColors.current
    val ready = price.isAffordable
    val color = if (ready) tokens.background else tokens.onSurface
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (ready) tokens.primaryAccent else tokens.surface, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = stringResource(R.string.action_build), style = MaterialTheme.typography.titleMedium, color = color)
        PriceLine(price, color, Alignment.Start, Modifier.weight(1f))
    }
}

@Composable
private fun frameColor(option: BuildOption) =
    if (option.isSuggested) LocalOrbitColors.current.primaryAccent else LocalOrbitColors.current.border
