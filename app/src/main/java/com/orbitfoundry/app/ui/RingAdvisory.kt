package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyRules
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Bottleneck
import com.orbitfoundry.sim.BottleneckAdvisor
import com.orbitfoundry.sim.FtueStep
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.LinkKind
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.PlacementPreview
import com.orbitfoundry.sim.SlotLink
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Everything the ring has to say, above the canvas: a move in progress, the tutorial or a hint, and Mars weather. */
@Composable
fun RingAdvisory(
    body: BodyState,
    gameState: GameState,
    movingType: ModuleType?,
    onCancelMove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.widthIn(max = 520.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when {
            movingType != null -> MoveBanner(movingType = movingType, onCancelMove = onCancelMove)
            gameState.ftueStep != FtueStep.COMPLETE -> DiegeticFtueBanner(step = gameState.ftueStep)
            body.unlocked -> {
                val bottleneck = BottleneckAdvisor.findBottleneck(body, gameState)
                AdvisoryRow(
                    status = bottleneckStatus(bottleneck),
                    text = bottleneckText(bottleneck, gameState),
                    testTag = OrbitTestTags.RING_HINT
                )
            }
        }
        if (body.unlocked) {
            RetroProgressChip(body = body, gameState = gameState)
        }
        if (body.id == BodyId.MARS && body.unlocked) {
            StormRow(gameState)
        }
    }
}

@Composable
private fun RetroProgressChip(
    body: BodyState,
    gameState: GameState
) {
    val nextRetro =
        com.orbitfoundry.sim.RetroUpgrades.nextForOrigin(body.id, gameState)
            ?: com.orbitfoundry.sim.RetroUpgrades.nextAffecting(body.id, gameState)
            ?: return
    val pct =
        NumberFormatter.formatPercent(
            com.orbitfoundry.sim.RetroUpgrades.progressFraction(gameState, nextRetro.id)
        )
    val text =
        if (nextRetro.originBody == body.id) {
            val targetName = stringResource(bodyNameRes(nextRetro.targetBodies.first()))
            stringResource(
                R.string.retro_ship_cue,
                stringResource(resourceNameRes(nextRetro.resource)),
                stringResource(retroUpgradeNameRes(nextRetro.id)),
                targetName
            )
        } else {
            stringResource(
                R.string.retro_progress_chip,
                stringResource(resourceNameRes(nextRetro.resource)),
                pct,
                stringResource(retroUpgradeNameRes(nextRetro.id))
            )
        }
    AdvisoryRow(
        status = StatusHealth.HOLDING_CARGO,
        text = text,
        testTag = OrbitTestTags.RETRO_CUE_CHIP
    )
}

@Composable
private fun StormRow(gameState: GameState) {
    val forecast = BodyRules.marsForecast(gameState)
    val remaining = NumberFormatter.formatDuration(forecast.remainingSec.toLong())
    AdvisoryRow(
        status = if (forecast.active) StatusHealth.POWER_SOFT_THROTTLED else StatusHealth.BALANCED,
        text = stringResource(if (forecast.active) R.string.storm_active else R.string.storm_next, remaining),
        testTag = OrbitTestTags.STORM_FORECAST
    )
}

@Composable
private fun MoveBanner(
    movingType: ModuleType,
    onCancelMove: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.MOVE_BANNER)
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .border(1.dp, tokens.primaryAccent, RoundedCornerShape(10.dp))
                .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.move_pick_target, stringResource(moduleNameRes(movingType))),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurface,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onCancelMove) {
            Text(text = stringResource(R.string.move_cancel), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Keeps a steady height, so the ring does not jump when the hint changes. */
@Composable
private fun AdvisoryRow(
    status: StatusHealth,
    text: String,
    testTag: String
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier =
            Modifier
                .heightIn(min = 44.dp)
                .fillMaxWidth()
                .testTag(testTag)
                .background(tokens.surfaceElevated, RoundedCornerShape(10.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatusBadgeDot(
            status = status,
            contentDescriptionText = stringResource(statusNameRes(status)),
            size = 12.dp
        )
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = tokens.onSurface)
    }
}

private fun bottleneckStatus(bottleneck: Bottleneck?): StatusHealth =
    when (bottleneck) {
        null -> StatusHealth.BALANCED
        is Bottleneck.LowPower, Bottleneck.StormPower -> StatusHealth.POWER_SOFT_THROTTLED
        is Bottleneck.Overheating -> StatusHealth.HEAT_SOFT_THROTTLED
        is Bottleneck.StorageCapBlocked,
        is Bottleneck.MissingInput,
        Bottleneck.RoutesNeedFuel,
        is Bottleneck.StorageFull -> StatusHealth.HOLDING_CARGO
    }

@Composable
private fun bottleneckText(
    bottleneck: Bottleneck?,
    gameState: GameState
): String =
    when (bottleneck) {
        null -> stringResource(R.string.hint_all_good)
        is Bottleneck.LowPower -> stringResource(R.string.hint_low_power, stringResource(moduleNameRes(bottleneck.fix)))
        Bottleneck.StormPower -> stringResource(R.string.hint_storm_power)
        is Bottleneck.Overheating ->
            stringResource(R.string.hint_overheating, stringResource(moduleNameRes(bottleneck.fix)))
        is Bottleneck.StorageCapBlocked -> {
            val mode = gameState.settings.numberFormatMode
            stringResource(
                R.string.hint_storage_cap_blocked,
                stringResource(moduleNameRes(bottleneck.moduleType)),
                NumberFormatter.format(bottleneck.requiredAmount, mode),
                stringResource(resourceNameRes(bottleneck.resource)),
                NumberFormatter.format(bottleneck.currentCap, mode)
            )
        }
        is Bottleneck.MissingInput ->
            stringResource(
                R.string.hint_missing_input,
                stringResource(moduleNameRes(bottleneck.consumer)),
                stringResource(resourceNameRes(bottleneck.resource)),
                stringResource(moduleNameRes(bottleneck.producer))
            )
        Bottleneck.RoutesNeedFuel -> stringResource(R.string.hint_routes_fuel)
        is Bottleneck.StorageFull ->
            stringResource(R.string.hint_storage_full, stringResource(resourceNameRes(bottleneck.resource)))
    }

@Composable
fun linkText(link: SlotLink): String {
    val textRes =
        when (link.kind) {
            LinkKind.SUPPLY -> R.string.link_supply
            LinkKind.COOLING -> R.string.link_cooling
            LinkKind.MATCHED -> R.string.link_matched
        }
    return stringResource(
        textRes,
        stringResource(moduleNameRes(link.neighborType)),
        NumberFormatter.formatPercent(link.bonus)
    )
}

/** Null when placing the module here would link to nothing. */
@Composable
fun placementText(preview: PlacementPreview): String? {
    val own = NumberFormatter.formatPercent(preview.ownBonus)
    val given = NumberFormatter.formatPercent(preview.neighborBonus)
    val hasOwn = preview.ownBonus > MIN_SHOWN_BONUS
    val hasGiven = preview.neighborBonus > MIN_SHOWN_BONUS
    return when {
        hasOwn && hasGiven -> stringResource(R.string.link_preview_both, own, given)
        hasOwn -> stringResource(R.string.link_preview_own, own)
        hasGiven -> stringResource(R.string.link_preview_neighbors, given)
        else -> null
    }
}

private const val MIN_SHOWN_BONUS = 0.001
