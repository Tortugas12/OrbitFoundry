package com.orbitfoundry.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionEffect
import com.orbitfoundry.sim.ActionPreview
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyBudget
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.BuildingReport
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.DistrictBudget
import com.orbitfoundry.sim.DistrictLinks
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.Fusion
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.GrowthChoice
import com.orbitfoundry.sim.Ice
import com.orbitfoundry.sim.Modernization
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.Nights
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Pad
import com.orbitfoundry.sim.RemovalReport
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.sim.WaitReason
import com.orbitfoundry.ui.theme.LocalOrbitColors

/**
 * For an empty pad, what can be built there. For a building, how it does and what can be done with it. The district's
 * temperature and the planet's power stay in view while the rest scrolls.
 */
@Composable
internal fun PadPanel(
    state: GameState,
    body: BodyState,
    pad: Pad,
    suggested: ModuleType?,
    onAction: (SimInputEvent) -> Unit,
    onMove: () -> Unit,
    onOpenShipping: () -> Unit,
    exits: MenuExits
) {
    val type = pad.activeType
    val districtId = Districts.districtOf(body.id, pad.index)
    val budget = remember(state) { ThrottleCalculator.computeBodyBudget(body, state) }
    val raise = SimInputEvent.UpgradeModule(body.id, pad.index)
    val effect = remember(state, pad.index) { if (type == null) null else ActionPreview.of(state, body.id, raise) }
    var isLeaving by remember(pad.index, type) { mutableStateOf(false) }
    // While a building is about to go, the bars show the planet without it.
    val removal = remember(state, pad.index, isLeaving) { if (isLeaving) removalOf(state, body, pad) else null }
    val shownEffect = removal?.effect ?: effect
    // A new selection starts at the top of its panel.
    val scroll = remember(pad.index) { ScrollState(0) }
    Column(
        modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.PAD_PANEL),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val title =
            if (type == null) {
                stringResource(R.string.pad_empty)
            } else {
                stringResource(R.string.building_level, buildingName(pad), pad.level)
            }
        val place = districtId?.let { stringResource(districtNameRes(it)) }
        PanelHeader(title, place, OrbitTestTags.PANEL_CLOSE_BTN, exits)
        budget.districts[districtId]?.let {
            val next = shownEffect?.temperature?.get(districtId)?.after
            val coldest = Ice.coldLimitNow(body, it.id, state)
            DistrictThermometer(it, state.settings.temperatureUnit, next = next, coldest = coldest)
        }
        PlanetPower(state, body, budget, next = shownEffect)
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RockNote(state, body, pad)
            if (type == null) {
                BuildMenu(state, body.id, pad.index, suggested) {
                    onAction(SimInputEvent.BuildModule(body.id, pad.index, it))
                }
            } else {
                val inShade = isInShade(state, body, pad.index, type)
                val shown = remember(state, inShade) { if (inShade) Nights.byDay(state, body.id) else state }
                val report = remember(shown, pad.index) { BuildingReport.of(shown, body.id, pad.index) }
                val next = remember(shown, pad.index) { ActionPreview.of(shown, body.id, raise) }
                WorkSummary(body, pad, type, budget, report)
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag(OrbitTestTags.BUILDING_NOW)
                            .background(LocalOrbitColors.current.surfaceElevated, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BuildingNow(state, pad, report, next)
                    if (inShade) SunlightNote()
                    if (type == ModuleType.LAUNCH_PAD) LaunchPadNote(state, body, pad, onOpenShipping)
                    UpgradeSection(state, body, pad, effect, onAction)
                }
                if (type == ModuleType.SOLAR_ARRAY) FusionSection(state, body, pad, onAction)
                EvolutionSection(state, body, pad, onAction)
                Rearrange(state, body, pad, onAction, onMove) { isLeaving = !isLeaving }
                removal?.let {
                    DismantleSection(it, state.settings, onKeep = { isLeaving = false }) {
                        onAction(SimInputEvent.DismantleModule(body.id, pad.index))
                    }
                }
            }
        }
    }
}

/** In the shade a panel is judged by what it does in the sun, like everywhere else on this screen. */
private fun removalOf(
    state: GameState,
    body: BodyState,
    pad: Pad
): RemovalReport? {
    val type = pad.activeType ?: return null
    val shown = if (isInShade(state, body, pad.index, type)) Nights.byDay(state, body.id) else state
    return RemovalReport.of(shown, body.id, pad.index)
}

/** The numbers of the building as it is, each with what the next level turns it into. */
@Composable
private fun BuildingNow(
    state: GameState,
    pad: Pad,
    report: BuildingReport?,
    effect: ActionEffect?
) {
    if (report == null) return
    val title =
        if (effect == null) stringResource(R.string.now_title) else stringResource(R.string.now_and_next, pad.level + 1)
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = LocalOrbitColors.current.onSurface,
        modifier = Modifier.semantics { heading() }
    )
    BuildingStats(report, effect?.building, state.settings)
}

/** What slows a building down the most. */
private enum class Brake { POWER, HEAT, COLD }

private fun brakeOn(
    district: DistrictBudget?,
    frost: Double,
    speed: Double
): Brake =
    when {
        frost < speed -> Brake.COLD
        (district?.thermalThrottle ?: 1.0) <= speed -> Brake.HEAT
        else -> Brake.POWER
    }

@Composable
private fun speedText(
    speed: Double,
    brake: Brake,
    waitsFor: WaitReason?
): String {
    val percent = NumberFormatter.formatPercent(speed)
    return when {
        waitsFor == WaitReason.MATERIALS -> stringResource(R.string.speed_no_materials)
        waitsFor == WaitReason.SPACE -> stringResource(R.string.speed_no_space)
        speed >= 1.0 -> stringResource(R.string.speed_full)
        else ->
            when (brake) {
                Brake.HEAT -> stringResource(R.string.speed_hot, percent)
                Brake.COLD -> stringResource(R.string.speed_frozen, percent)
                Brake.POWER -> stringResource(R.string.speed_low_power, percent)
            }
    }
}

@Composable
private fun WorkSummary(
    body: BodyState,
    pad: Pad,
    type: ModuleType,
    budget: BodyBudget,
    report: BuildingReport?
) {
    val tokens = LocalOrbitColors.current
    val district = Districts.districtOf(body.id, pad.index)
    val around = budget.districts[district]
    val running = district?.let { budget.throttleFor(it) } ?: 1.0
    val frost = Ice.workFactor(type, around)
    val speed = running * frost
    val makesThings = !pad.isRefitting && Catalog.moduleDef(type).outputsPerSec.isNotEmpty()
    if (pad.isRefitting) RefitNote(pad.refitSec)
    if (makesThings) {
        Text(
            text = speedText(speed, brakeOn(around, frost, running), report?.waitsFor),
            style = MaterialTheme.typography.bodyMedium,
            color = if (speed >= 1.0 && report?.waitsFor == null) tokens.onSurface else tokens.warningAmber
        )
    }
    LinkTags(body, pad, usesThings = makesThings && Catalog.moduleDef(type).inputsPerSec.isNotEmpty())
}

/** What the place and the neighbors do for a building. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkTags(
    body: BodyState,
    pad: Pad,
    usesThings: Boolean
) {
    val tokens = LocalOrbitColors.current
    val suppliers = DistrictLinks.linksFor(body, pad.index).mapNotNull { body.pads[it.supplierIndex].activeType }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (DistrictLinks.fitBonus(body, pad.index) > 0.0) Tag(fitText(), tokens.balanced)
        val fed = DistrictLinks.supplyBonus(body, pad.index)
        for (supplier in suppliers.distinct()) {
            val name = stringResource(moduleNameRes(supplier))
            val bonus = NumberFormatter.formatPercent(fed)
            Tag(stringResource(R.string.tag_fed_by, name, bonus), tokens.primaryAccent)
        }
        val helped = DistrictLinks.helpBonus(body, pad.index)
        if (helped > 0.0) {
            Tag(stringResource(R.string.tag_robots, NumberFormatter.formatPercent(helped)), tokens.primaryAccent)
        }
        val spared = 1.0 - DistrictLinks.powerMultiplier(body, pad.index)
        if (spared > 0.0 && pad.activeType?.let { Catalog.moduleDef(it).powerDemand > 0.0 } == true) {
            Tag(
                stringResource(R.string.tag_superconductor, NumberFormatter.formatPercent(spared)),
                tokens.primaryAccent
            )
        }
        val saved = 1.0 - DistrictLinks.inputMultiplier(body, pad.index)
        if (saved > 0.0 && usesThings) {
            Tag(stringResource(R.string.tag_reclaimer, NumberFormatter.formatPercent(saved)), tokens.primaryAccent)
        }
    }
}

@Composable
internal fun fitText(): String = stringResource(R.string.tag_fits, NumberFormatter.formatPercent(Districts.FIT_BONUS))

@Composable
private fun UpgradeSection(
    state: GameState,
    body: BodyState,
    pad: Pad,
    effect: ActionEffect?,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    if (pad.level >= Catalog.MAX_LEVEL) {
        Text(stringResource(R.string.max_level), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val action = SimInputEvent.UpgradeModule(body.id, pad.index)
    val price = Price(ActionProcessor.costOf(state, action), body.stockpiles, state.settings.numberFormatMode)
    val choice = remember(state, pad.index) { ActionPreview.growthChoice(state, body.id, pad.index) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        effect?.let { SpeedChanges(it) }
        PriceButton(
            label = stringResource(R.string.action_upgrade, pad.level + 1),
            price = price,
            enabled = price.isAffordable,
            tag = OrbitTestTags.UPGRADE_BTN,
            onClick = { onAction(action) }
        )
        val notes =
            listOfNotNull(
                if (Modernization.isWithinReach(state, action)) {
                    stringResource(R.string.note_storage).takeIf { !fitsIntoSilo(body, price.cost) }
                } else {
                    null
                },
                Catalog.nextMilestone(pad.level)?.let { stringResource(R.string.note_milestone, it) },
                when (choice) {
                    GrowthChoice.UPGRADE -> stringResource(R.string.note_upgrade_better)
                    GrowthChoice.BUILD_NEW ->
                        stringResource(
                            R.string.note_build_better,
                            stringResource(moduleNameRes(checkNotNull(pad.activeType)))
                        )
                    null -> null
                }
            )
        NewLookNote(
            state,
            action,
            look = Modernization.lookOf(pad, body.id),
            source = Modernization.sourceFor(pad.level + 1, body.id)
        )
        for (note in notes) {
            Text(text = note, style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
        }
    }
}

private fun fitsIntoSilo(
    body: BodyState,
    cost: Map<ResourceType, Double>
): Boolean = cost.all { (resource, amount) -> amount <= CommonSilo.spaceFor(body.silo, resource) }

@Composable
private fun LaunchPadNote(
    state: GameState,
    body: BodyState,
    pad: Pad,
    onOpenShipping: () -> Unit
) {
    val fuel = NumberFormatter.format(Shipping.fuelFor(body, pad), state.settings.numberFormatMode)
    Text(
        text = stringResource(R.string.note_launch_fuel, fuel),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalOrbitColors.current.onSurfaceMuted
    )
    OutlinedButton(onClick = onOpenShipping, modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.SHIPPING_BTN)) {
        Text(stringResource(R.string.action_shipping_list), style = MaterialTheme.typography.labelMedium)
    }
}

/** Offered once the crew knows how. */
@Composable
private fun FusionSection(
    state: GameState,
    body: BodyState,
    pad: Pad,
    onAction: (SimInputEvent) -> Unit
) {
    if (!Catalog.isAvailable(ModuleType.FUSION_REACTOR, body.id, state)) return
    val tokens = LocalOrbitColors.current
    val action = SimInputEvent.ConvertToFusion(body.id, pad.index)
    val effect = remember(state, pad.index) { ActionPreview.of(state, body.id, action) }
    val price = Price(Fusion.conversionCost, body.stockpiles, state.settings.numberFormatMode)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PriceButton(
            label = stringResource(R.string.action_convert),
            price = price,
            enabled = price.isAffordable,
            tag = OrbitTestTags.CONVERT_BTN,
            onClick = { onAction(action) }
        )
        effect?.let { EffectSummary(it, state.settings) }
        Text(
            text = stringResource(R.string.note_convert),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurfaceMuted
        )
    }
}

/** None of this costs anything, so there is no price to show. */
@Composable
private fun Rearrange(
    state: GameState,
    body: BodyState,
    pad: Pad,
    onAction: (SimInputEvent) -> Unit,
    onMove: () -> Unit,
    onDismantle: () -> Unit
) {
    var swapping by remember(pad.index) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = onMove, modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.MOVE_BTN)) {
            Text(stringResource(R.string.action_move), style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
            onClick = { swapping = !swapping },
            modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.SWAP_BTN)
        ) {
            Text(stringResource(R.string.action_swap), style = MaterialTheme.typography.labelMedium)
        }
        if (swapping) {
            BuildMenu(state, body.id, pad.index, suggested = null) {
                swapping = false
                onAction(SimInputEvent.SwapModule(body.id, pad.index, it))
            }
        }
        OutlinedButton(
            onClick = onDismantle,
            modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.DISMANTLE_BTN)
        ) {
            Text(stringResource(R.string.action_dismantle), style = MaterialTheme.typography.labelMedium)
        }
    }
}
