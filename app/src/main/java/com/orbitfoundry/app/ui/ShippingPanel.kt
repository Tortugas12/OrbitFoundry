package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.CargoKey
import com.orbitfoundry.sim.CargoRequest
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.Shipping
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.components.StorageBar
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** What every world asks for, in the order it is sent, and the way from here to the other worlds. */
@Composable
internal fun ShippingPanel(
    state: GameState,
    here: BodyId,
    onAction: (SimInputEvent) -> Unit,
    onTravel: (BodyId) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val worlds = state.bodies.values.filter { it.unlocked }
    val requests = remember(state) { Shipping.requests(state) }
    Column(
        modifier =
            modifier
                .testTag(OrbitTestTags.SHIPPING_PANEL)
                .background(tokens.surface)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        for (world in worlds.filter { it.id != here }) TravelButton(world.id, onTravel)
        // The next world comes before the errands for those the crew has reached.
        val journey = state.journey
        if (journey.isKnown(ProjectId.MARS_LANDING) && !journey.isDone(ProjectId.MARS_LANDING)) {
            ProjectCard(state, ProjectId.MARS_LANDING, onAction)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.shipping_title),
                style = MaterialTheme.typography.titleLarge,
                color = tokens.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.shipping_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurfaceMuted
            )
            for (world in worlds) PadsLine(world, state.settings.numberFormatMode)
        }
        if (requests.isEmpty()) {
            Text(
                text = stringResource(R.string.shipping_nothing),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.onSurface
            )
        }
        val first = state.shipping.first.firstOrNull()
        for (request in requests) {
            RequestCard(request, request.key == first, state.settings.numberFormatMode, onAction)
        }
    }
}

@Composable
private fun TravelButton(
    world: BodyId,
    onTravel: (BodyId) -> Unit
) {
    val tokens = LocalOrbitColors.current
    Button(
        onClick = { onTravel(world) },
        shape = RoundedCornerShape(14.dp),
        colors =
            ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.background),
        modifier = Modifier.fillMaxWidth().testTag(OrbitTestTags.travelButton(world))
    ) {
        val name = stringResource(worldInTextRes(world))
        Text(stringResource(R.string.action_travel, name), style = MaterialTheme.typography.titleMedium)
    }
}

/** What the ships of one world can carry. */
@Composable
private fun PadsLine(
    world: BodyState,
    mode: NumberFormatMode
) {
    val tokens = LocalOrbitColors.current
    val pads = world.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }
    val best = pads.maxByOrNull { Shipping.cargoOf(world, it) }
    val text =
        if (best == null) {
            stringResource(R.string.shipping_no_pad, stringResource(worldInTextRes(world.id)))
        } else {
            stringResource(
                R.string.shipping_pads,
                stringResource(worldNameRes(world.id)),
                NumberFormatter.format(Shipping.cargoOf(world, best), mode),
                NumberFormatter.format(Shipping.fuelFor(world, best), mode)
            )
        }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = if (best == null) tokens.warningAmber else tokens.onSurface
    )
}

@Composable
private fun RequestCard(
    request: CargoRequest,
    isFirst: Boolean,
    mode: NumberFormatMode,
    onAction: (SimInputEvent) -> Unit
) {
    val tokens = LocalOrbitColors.current
    val cargo = request.key
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(12.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceIcon(cargo.resource)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(resourceNameRes(cargo.resource)),
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.onSurface
                )
                Text(
                    text = stringResource(R.string.shipping_to, stringResource(worldInTextRes(cargo.target))),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurfaceMuted
                )
            }
            if (request.isPaused) {
                Tag(stringResource(R.string.shipping_paused), tokens.warningAmber)
            } else if (isFirst) {
                Tag(stringResource(R.string.shipping_first), tokens.primaryAccent)
            }
        }
        StorageBar(cargo.resource, (request.have / request.wanted).toFloat(), Modifier.fillMaxWidth())
        AmountLine(request, mode)
        CargoButtons(cargo, isFirst, request.isPaused, onAction)
    }
}

@Composable
private fun AmountLine(
    request: CargoRequest,
    mode: NumberFormatMode
) {
    val tokens = LocalOrbitColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val have = NumberFormatter.format(request.have, mode)
        Text(
            text = stringResource(R.string.shipping_have, have, NumberFormatter.format(request.wanted, mode)),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.onSurface
        )
        if (request.coming > 0.0) {
            Text(
                text = stringResource(R.string.shipping_coming, NumberFormatter.format(request.coming, mode)),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.balanced
            )
        }
    }
}

@Composable
private fun CargoButtons(
    cargo: CargoKey,
    isFirst: Boolean,
    isPaused: Boolean,
    onAction: (SimInputEvent) -> Unit
) {
    val what =
        stringResource(
            R.string.shipping_row,
            stringResource(resourceNameRes(cargo.resource)),
            stringResource(worldInTextRes(cargo.target))
        )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!isFirst || isPaused) {
            CargoButton(R.string.action_send_first, what, OrbitTestTags.cargoButton("first", cargo)) {
                onAction(SimInputEvent.SendFirst(cargo))
            }
        }
        val label = if (isPaused) R.string.action_resume else R.string.action_pause
        CargoButton(label, what, OrbitTestTags.cargoButton("pause", cargo)) {
            onAction(SimInputEvent.PauseCargo(cargo, !isPaused))
        }
    }
}

/** Screen readers hear which goods the button is about. */
@Composable
private fun CargoButton(
    label: Int,
    what: String,
    tag: String,
    onClick: () -> Unit
) {
    val text = stringResource(label)
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 44.dp).testTag(tag).semantics { contentDescription = "$text: $what" }
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}
