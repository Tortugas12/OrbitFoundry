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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.RingSlot
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.BudgetMeterBar
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun SlotInspectorPanel(
    body: BodyState,
    gameState: GameState,
    selectedSlotIndex: Int?,
    onBuild: (ModuleType) -> Unit,
    onUpgrade: () -> Unit,
    onDismantle: () -> Unit,
    onSwap: (ModuleType) -> Unit,
    onExpandSlot: () -> Unit,
    onUnlockBody: () -> Unit,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val budget = ThrottleCalculator.computeBodyBudget(body, gameState)
    val mode = gameState.settings.numberFormatMode
    Column(
        modifier =
            modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .testTag(OrbitTestTags.INSPECTOR_PANEL)
                .background(tokens.surface, RoundedCornerShape(12.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(12.dp))
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorHeader(body = body, onClose = onClose)
        Text(
            text = stringResource(bodyDescRes(body.id)),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        if (!body.unlocked) {
            LockedBodySection(body = body, gameState = gameState, mode = mode, onUnlockBody = onUnlockBody)
            return@Column
        }
        BudgetMeterBar(
            label = stringResource(R.string.hud_power_label),
            valueText =
                "${NumberFormatter.format(budget.powerProduced, mode)}/" +
                    NumberFormatter.format(budget.powerDemand, mode),
            fraction = budget.powerRatio.toFloat(),
            barColor = if (budget.powerRatio < 1.0) tokens.warningAmber else tokens.balanced
        )
        BudgetMeterBar(
            label = stringResource(R.string.hud_heat_label),
            valueText =
                "${NumberFormatter.format(budget.coolingCapacity, mode)}/" +
                    NumberFormatter.format(budget.heatGenerated, mode),
            fraction = budget.thermalRatio.toFloat(),
            barColor = if (budget.thermalRatio < 1.0) tokens.heatAlert else tokens.primaryAccent
        )
        ExpandSlotControl(body = body, mode = mode, onExpandSlot = onExpandSlot)
        val slot = selectedSlotIndex?.let { body.slots.getOrNull(it) }
        if (slot == null) {
            Text(
                text = stringResource(R.string.inspector_pick_slot),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
        } else {
            SlotActionSection(
                body = body,
                slot = slot,
                mode = mode,
                onBuild = onBuild,
                onUpgrade = onUpgrade,
                onDismantle = onDismantle,
                onSwap = onSwap
            )
        }
    }
}

@Composable
private fun InspectorHeader(
    body: BodyState,
    onClose: (() -> Unit)?
) {
    val tokens = LocalOrbitColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(bodyNameRes(body.id)),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface
        )
        if (onClose != null) {
            TextButton(onClick = onClose, modifier = Modifier.testTag(OrbitTestTags.OVERLAY_CLOSE_BTN)) {
                Text(text = stringResource(R.string.action_close), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun LockedBodySection(
    body: BodyState,
    gameState: GameState,
    mode: NumberFormatMode,
    onUnlockBody: () -> Unit
) {
    val cost = Catalog.bodyDef(body.id).unlockCost
    val combined = ActionProcessor.combinedStockpiles(gameState)
    val affordable = cost.all { (res, amt) -> (combined[res] ?: 0.0) >= amt }
    val costText = formatCostMap(cost, mode)
    Text(
        text = stringResource(R.string.inspector_cost_label, costText),
        style = MaterialTheme.typography.bodyMedium
    )
    Button(onClick = onUnlockBody, enabled = affordable, modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.inspector_unlock_body, stringResource(bodyNameRes(body.id))))
    }
}

@Composable
private fun ExpandSlotControl(
    body: BodyState,
    mode: NumberFormatMode,
    onExpandSlot: () -> Unit
) {
    val maxSlots = Catalog.bodyDef(body.id).maxSlots
    if (body.slotCount >= maxSlots) return
    val cost = Catalog.expandSlotCost(body.id, body.slotCount)
    val affordable = cost.all { (res, amt) -> (body.stockpiles[res] ?: 0.0) >= amt }
    OutlinedButton(onClick = onExpandSlot, enabled = affordable, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "${stringResource(R.string.inspector_expand_slot)} (${formatCostMap(cost, mode)})",
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun SlotActionSection(
    body: BodyState,
    slot: RingSlot,
    mode: NumberFormatMode,
    onBuild: (ModuleType) -> Unit,
    onUpgrade: () -> Unit,
    onDismantle: () -> Unit,
    onSwap: (ModuleType) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val allowed = Catalog.allowedModulesForBody(body.id)
    Text(
        text = stringResource(R.string.inspector_title, slot.index + 1),
        style = MaterialTheme.typography.titleMedium,
        color = tokens.primaryAccent
    )
    val currentType = slot.moduleType
    if (currentType == null) {
        Text(
            text = stringResource(R.string.inspector_empty),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
        ModuleCatalogList(
            modules = allowed,
            pool = body.stockpiles,
            mode = mode,
            buttonLabel = stringResource(R.string.inspector_build),
            onAction = onBuild
        )
    } else {
        OccupiedSlotControls(
            body = body,
            slot = slot,
            currentType = currentType,
            mode = mode,
            onUpgrade = onUpgrade,
            onDismantle = onDismantle
        )
        Text(
            text = stringResource(R.string.inspector_swap),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurfaceMuted
        )
        val refundPool = mergeCostPools(body.stockpiles, slot.investedCost)
        ModuleCatalogList(
            modules = allowed.filter { it != currentType },
            pool = refundPool,
            mode = mode,
            buttonLabel = stringResource(R.string.inspector_swap),
            onAction = onSwap
        )
    }
}

@Composable
private fun OccupiedSlotControls(
    body: BodyState,
    slot: RingSlot,
    currentType: ModuleType,
    mode: NumberFormatMode,
    onUpgrade: () -> Unit,
    onDismantle: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val maxLevel = Catalog.moduleDef(currentType).maxLevel
    val modName = stringResource(moduleNameRes(currentType))
    val lvlLabel = stringResource(R.string.inspector_level, slot.level)
    Text(
        text = "$modName • $lvlLabel",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.onSurface
    )
    Text(
        text = stringResource(R.string.inspector_refund_label, formatCostMap(slot.investedCost, mode)),
        style = MaterialTheme.typography.labelSmall,
        color = tokens.balanced
    )
    if (slot.level < maxLevel) {
        val upgradeCost = Catalog.moduleCostForLevel(currentType, slot.level + 1)
        val canUpgrade = upgradeCost.all { (res, amt) -> (body.stockpiles[res] ?: 0.0) >= amt }
        Button(onClick = onUpgrade, enabled = canUpgrade, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "${stringResource(R.string.inspector_upgrade)} (${formatCostMap(upgradeCost, mode)})",
                style = MaterialTheme.typography.labelSmall
            )
        }
    } else {
        Text(
            text = stringResource(R.string.inspector_max_level),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    }
    OutlinedButton(
        onClick = onDismantle,
        modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.DISMANTLE_BTN),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.warningAmber)
    ) {
        Text(text = stringResource(R.string.inspector_dismantle), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ModuleCatalogList(
    modules: List<ModuleType>,
    pool: Map<ResourceType, Double>,
    mode: NumberFormatMode,
    buttonLabel: String,
    onAction: (ModuleType) -> Unit
) {
    val tokens = LocalOrbitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (moduleType in modules) {
            val cost = Catalog.moduleCostForLevel(moduleType, 1)
            val affordable = cost.all { (res, amt) -> (pool[res] ?: 0.0) >= amt }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(moduleNameRes(moduleType)),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.onSurface
                    )
                    Text(
                        text = formatCostMap(cost, mode),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onSurfaceMuted
                    )
                }
                Button(
                    onClick = { onAction(moduleType) },
                    enabled = affordable,
                    modifier = Modifier.testTag(OrbitTestTags.buildButton(moduleType.name))
                ) {
                    Text(text = buttonLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun formatCostMap(
    cost: Map<ResourceType, Double>,
    mode: NumberFormatMode
): String {
    val entries = cost.entries.toList()
    val parts = mutableListOf<String>()
    for ((res, amt) in entries) {
        parts.add("${NumberFormatter.format(amt, mode)} ${stringResource(resourceNameRes(res))}")
    }
    return parts.joinToString(" · ")
}

private fun mergeCostPools(
    base: Map<ResourceType, Double>,
    addition: Map<ResourceType, Double>
): Map<ResourceType, Double> {
    val merged = base.toMutableMap()
    for ((res, amt) in addition) {
        merged[res] = (merged[res] ?: 0.0) + amt
    }
    return merged
}
