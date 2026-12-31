package com.orbitfoundry.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.ActionPreview
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SiloInputEvent
import com.orbitfoundry.sim.SiloState
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.resourceColor
import kotlin.math.floor

private const val EMPTY_TRACK = 0.25f

/** Named after its version once it has one. */
@Composable
internal fun siloName(silo: SiloState): String =
    stringResource(silo.version?.let { siloVersionText(it).name } ?: R.string.silo_name)

/** Works out a new split while one slider moves. Free of Android, so it can be tested. */
internal object SpaceSplit {
    /** [resource] gets [share]. Unused space goes first, then the others give way, each in step with what it has. */
    fun moved(
        shares: Map<ResourceType, Double>,
        resource: ResourceType,
        share: Double
    ): Map<ResourceType, Double> {
        val wanted = share.coerceIn(0.0, 1.0)
        val others = shares - resource
        val taken = others.values.sum()
        val left = 1.0 - wanted
        val squeeze = if (taken > left && taken > 0.0) left / taken else 1.0
        return shares.mapValues { (other, old) -> if (other == resource) wanted else old * squeeze }
    }
}

/** How the space of the common silo is split, and how there can be more of it. */
@Composable
internal fun SiloPanel(
    state: GameState,
    body: BodyState,
    onAction: (SimInputEvent) -> Unit,
    onClose: () -> Unit
) {
    val silo = body.silo
    val tokens = LocalOrbitColors.current
    val mode = state.settings.numberFormatMode
    Column(
        modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.SILO_PANEL),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val room = stringResource(R.string.silo_capacity, NumberFormatter.format(CommonSilo.capacity(silo), mode))
        val title = stringResource(R.string.building_level, siloName(silo), silo.level)
        PanelHeader(title, room, OrbitTestTags.PANEL_CLOSE_BTN, onClose)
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
            SpaceSection(body, mode, onAction)
            SiloVersion(state, body, onAction)
            SiloUpgrade(state, body, onAction)
        }
    }
}

/** A split takes effect when the slider is let go. If goods would be lost, the player is asked first. */
@Composable
private fun SpaceSection(
    body: BodyState,
    mode: NumberFormatMode,
    onAction: (SimInputEvent) -> Unit
) {
    val silo = body.silo
    val latestBody by rememberUpdatedState(body)
    val latestAction by rememberUpdatedState(onAction)
    var draft by remember(silo.shares) { mutableStateOf(silo.shares) }
    var asking by remember(silo.shares) { mutableStateOf(false) }

    fun settle() {
        if (draft == latestBody.silo.shares) return
        if (CommonSilo.lostWith(latestBody, draft).isEmpty()) {
            latestAction(SiloInputEvent.AssignSpace(latestBody.id, draft))
        } else {
            asking = true
        }
    }
    val total = CommonSilo.capacity(silo)
    for (resource in silo.known) {
        SpaceSlider(
            resource = resource,
            stock = body.stock(resource),
            space = total * draft.getValue(resource),
            share = draft.getValue(resource).toFloat(),
            mode = mode,
            onMove = { draft = SpaceSplit.moved(draft, resource, it.toDouble()) },
            onLetGo = ::settle
        )
    }
    val unused = total * (1.0 - draft.values.sum())
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.silo_unused, NumberFormatter.format(floor(unused.coerceAtLeast(0.0)), mode)),
            style = MaterialTheme.typography.labelMedium,
            color = LocalOrbitColors.current.onSurfaceMuted,
            modifier = Modifier.weight(1f)
        )
        OutlinedButton(
            onClick = {
                draft = CommonSilo.evenShares(silo.known)
                settle()
            },
            modifier = Modifier.testTag(OrbitTestTags.SILO_EVEN_BTN)
        ) {
            Text(stringResource(R.string.silo_even), style = MaterialTheme.typography.labelMedium)
        }
    }
    if (asking) {
        LossDialog(
            lost = CommonSilo.lostWith(body, draft),
            mode = mode,
            onConfirm = {
                asking = false
                latestAction(SiloInputEvent.AssignSpace(latestBody.id, draft))
            },
            onCancel = {
                asking = false
                draft = latestBody.silo.shares
            }
        )
    }
}

@Composable
private fun SpaceSlider(
    resource: ResourceType,
    stock: Double,
    space: Double,
    share: Float,
    mode: NumberFormatMode,
    onMove: (Float) -> Unit,
    onLetGo: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val name = stringResource(resourceNameRes(resource))
    val label = stringResource(R.string.silo_slider, name)
    Column {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceIcon(resource, size = 24.dp)
            Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            val held = NumberFormatter.format(floor(stock), mode)
            Text(
                text = stringResource(R.string.silo_stock, held, NumberFormatter.format(space, mode)),
                style = MaterialTheme.typography.labelLarge,
                color = if (stock > space + 1.0) tokens.warningAmber else tokens.onSurface
            )
        }
        Slider(
            value = share,
            onValueChange = onMove,
            onValueChangeFinished = onLetGo,
            colors =
                SliderDefaults.colors(
                    thumbColor = tokens.primaryAccent,
                    activeTrackColor = resourceColor(resource),
                    inactiveTrackColor = tokens.onSurfaceMuted.copy(alpha = EMPTY_TRACK)
                ),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag(OrbitTestTags.spaceSlider(resource.name))
                    .semantics { contentDescription = label }
        )
    }
}

@Composable
private fun LossDialog(
    lost: Map<ResourceType, Double>,
    mode: NumberFormatMode,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val goods =
        lost.map { (resource, amount) ->
            "${NumberFormatter.format(floor(amount), mode)} ${stringResource(resourceNameRes(resource))}"
        }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = tokens.surface,
        title = { Text(stringResource(R.string.silo_loss_title)) },
        text = {
            Text(
                text = stringResource(R.string.silo_loss, goods.joinToString(stringResource(R.string.list_separator))),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag(OrbitTestTags.SILO_LOSS_CONFIRM_BTN)) {
                Text(stringResource(R.string.silo_loss_confirm), color = tokens.warningAmber)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.silo_loss_cancel)) }
        }
    )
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
        effect?.let { EffectSummary(effectLines(it, state.settings)) }
        PriceButton(
            label = stringResource(R.string.action_upgrade, body.silo.level + 1),
            price = price,
            enabled = price.isAffordable,
            tag = OrbitTestTags.UPGRADE_BTN,
            onClick = { onAction(action) }
        )
    }
}
