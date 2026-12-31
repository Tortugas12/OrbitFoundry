package com.orbitfoundry.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyProductionStep
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SiloInputEvent
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.components.SpaceBar
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private const val PERCENT = 100
private const val SAME = 1e-6
private const val MIN_SHOWN_RATE = 0.05

/** Half the width of the slider's thumb. The bar has to start and end where the middle of the thumb can go. */
private val thumbInset = 2.dp

/** A split the player is trying out. It counts only once they confirm it. */
@Stable
internal class SpaceDraft(private val saved: Map<ResourceType, Double>) {
    var shares by mutableStateOf(saved)
        private set

    var locked by mutableStateOf(emptySet<ResourceType>())
        private set

    /** Where the others were when the finger went down, so that going back and forth changes nothing. */
    private var before = saved

    val isChanged: Boolean
        get() = shares.any { (resource, share) -> abs(share - saved.getValue(resource)) > SAME }

    fun move(
        resource: ResourceType,
        share: Double,
        filled: Map<ResourceType, Double>
    ) {
        shares = SpaceSplit.moved(before, filled, resource, share, locked)
    }

    fun letGo() {
        before = shares
    }

    fun splitEvenly() {
        shares = SpaceSplit.evened(shares, locked)
        letGo()
    }

    fun toggleLock(resource: ResourceType) {
        locked = if (resource in locked) locked - resource else locked + resource
    }

    fun restore() {
        shares = saved
        letGo()
    }
}

@Composable
internal fun SpaceSection(
    state: GameState,
    body: BodyState,
    draft: SpaceDraft
) {
    val total = CommonSilo.capacity(body.silo)
    val rates = remember(state) { BodyProductionStep.observedRatesPerSec(body, state) }
    val filled = body.silo.known.associateWith { body.stock(it) / total }
    for (resource in body.silo.known) {
        SpaceSlider(
            resource = resource,
            held = heldText(body.stock(resource), rates[resource] ?: 0.0, state.settings.numberFormatMode),
            filled = filled.getValue(resource).toFloat(),
            total = total,
            draft = draft,
            mode = state.settings.numberFormatMode,
            onMove = { draft.move(resource, it.toDouble(), filled) }
        )
    }
    OutlinedButton(onClick = draft::splitEvenly, modifier = Modifier.testTag(OrbitTestTags.SILO_EVEN_BTN)) {
        Text(stringResource(R.string.silo_even), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun heldText(
    stock: Double,
    rate: Double,
    mode: NumberFormatMode
): String {
    val held = NumberFormatter.format(floor(stock), mode)
    return if (abs(rate) < MIN_SHOWN_RATE) {
        held
    } else {
        stringResource(R.string.silo_held, held, NumberFormatter.formatRate(rate, mode))
    }
}

@Composable
private fun SpaceSlider(
    resource: ResourceType,
    held: String,
    filled: Float,
    total: Double,
    draft: SpaceDraft,
    mode: NumberFormatMode,
    onMove: (Float) -> Unit
) {
    val style = MaterialTheme.typography.labelLarge
    val name = stringResource(resourceNameRes(resource))
    val label = stringResource(R.string.silo_slider, name)
    val share = draft.shares.getValue(resource)
    val isLocked = resource in draft.locked
    val space =
        stringResource(
            R.string.silo_space,
            NumberFormatter.format(total * share, mode),
            NumberFormatter.format(total, mode),
            (share * PERCENT).roundToInt()
        )
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ResourceIcon(resource, size = 24.dp)
            Text(held, style = style, modifier = Modifier.weight(1f))
            Text(space, style = style)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                SpaceBar(resource, share.toFloat(), filled, Modifier.fillMaxWidth().padding(horizontal = thumbInset))
                Slider(
                    value = share.toFloat(),
                    onValueChange = onMove,
                    onValueChangeFinished = draft::letGo,
                    enabled = !isLocked,
                    colors = thumbOnly(),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag(OrbitTestTags.spaceSlider(resource.name))
                            .semantics {
                                contentDescription = label
                                stateDescription = space
                            }
                )
            }
            SpaceLock(resource, name, isLocked) { draft.toggleLock(resource) }
        }
    }
}

/** The bar behind the slider shows everything else. */
@Composable
private fun thumbOnly() =
    SliderDefaults.colors(
        thumbColor = LocalOrbitColors.current.primaryAccent,
        activeTrackColor = Color.Transparent,
        inactiveTrackColor = Color.Transparent,
        disabledThumbColor = LocalOrbitColors.current.onSurfaceMuted,
        disabledActiveTrackColor = Color.Transparent,
        disabledInactiveTrackColor = Color.Transparent
    )

/** A locked resource keeps its space while the others change. */
@Composable
private fun SpaceLock(
    resource: ResourceType,
    name: String,
    isLocked: Boolean,
    onToggle: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    IconToggleButton(
        checked = isLocked,
        onCheckedChange = { onToggle() },
        modifier = Modifier.testTag(OrbitTestTags.spaceLock(resource.name))
    ) {
        Icon(
            imageVector = if (isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
            contentDescription = stringResource(R.string.silo_lock, name),
            tint = if (isLocked) tokens.primaryAccent else tokens.onSurfaceMuted
        )
    }
}

/** Below the sliders, wherever they are scrolled to. Only a loss that is worth it brings up a question. */
@Composable
internal fun SpaceDecision(
    state: GameState,
    body: BodyState,
    draft: SpaceDraft,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    var asking by remember(draft) { mutableStateOf(false) }
    val confirm = { onAction(SiloInputEvent.AssignSpace(body.id, draft.shares)) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = draft::restore,
            modifier = Modifier.weight(1f).testTag(OrbitTestTags.SILO_CANCEL_BTN)
        ) {
            Text(stringResource(R.string.silo_cancel), style = MaterialTheme.typography.labelLarge)
        }
        Button(
            onClick = {
                val isLoss = CommonSilo.isWorthAsking(body, draft.shares, state.settings.lossWarning)
                if (isLoss) asking = true else confirm()
            },
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryAccent,
                    contentColor = tokens.background
                ),
            modifier = Modifier.weight(1f).testTag(OrbitTestTags.SILO_CONFIRM_BTN)
        ) {
            Text(stringResource(R.string.silo_confirm), style = MaterialTheme.typography.labelLarge)
        }
    }
    if (asking) {
        LossDialog(
            lost = CommonSilo.lostWith(body, draft.shares),
            mode = state.settings.numberFormatMode,
            onConfirm = {
                asking = false
                confirm()
            },
            onBack = { asking = false }
        )
    }
}

@Composable
private fun LossDialog(
    lost: Map<ResourceType, Double>,
    mode: NumberFormatMode,
    onConfirm: () -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val goods =
        lost.map { (resource, amount) ->
            "${NumberFormatter.format(floor(amount), mode)} ${stringResource(resourceNameRes(resource))}"
        }
    AlertDialog(
        onDismissRequest = onBack,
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
            TextButton(onClick = onBack) { Text(stringResource(R.string.silo_loss_cancel)) }
        }
    )
}
