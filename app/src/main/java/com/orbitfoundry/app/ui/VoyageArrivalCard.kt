package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.GameClock
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.JourneyState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.floor

private const val LOW_WINDOW = 480f
private const val LOW_CARD_SHARE = 0.48f

private fun JourneyState.launches(): Int =
    projects.filterKeys { Projects.def(it).hasLaunch }.values.sumOf { it.shortFlights + if (it.isDone) 1 else 0 }

@Composable
internal fun Arrival(
    state: GameState,
    world: BodyId,
    onStart: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // In a low window the card stands beside the lander instead of in front of it.
        val isLow = maxHeight.value < LOW_WINDOW && maxWidth > maxHeight
        val place = if (isLow) Alignment.CenterEnd else Alignment.BottomCenter
        val width = if (isLow) maxWidth * LOW_CARD_SHARE else 492.dp
        ArrivalCard(state, world, onStart, Modifier.align(place).widthIn(max = width))
    }
}

/** What it took to get here, and what the crew has brought along. */
@Composable
private fun ArrivalCard(
    state: GameState,
    world: BodyId,
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(20.dp)
    val name = stringResource(worldInTextRes(world))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        modifier =
            modifier
                .padding(16.dp)
                .background(tokens.surface.copy(alpha = 0.94f), shape)
                .border(2.dp, tokens.warningAmber, shape)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.arrival_title, name),
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.onSurface,
            textAlign = TextAlign.Center,
            modifier =
                Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                }
        )
        ArrivalText(stringResource(R.string.arrival_text))
        ArrivalText(journeyStats(state))
        ArrivalText(cargoText(state, state.body(world)))
        Button(
            onClick = onStart,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = tokens.warningAmber, contentColor = tokens.onWarm),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(OrbitTestTags.ARRIVAL_BTN)
        ) {
            Text(stringResource(R.string.arrival_start), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun journeyStats(state: GameState): String {
    val buildings = state.bodies.values.flatMap { it.pads }.filter { it.activeType != null }
    val day = GameClock.of(state.simTimeSec).day
    return stringResource(R.string.arrival_stats, day, buildings.sumOf { it.level }, state.journey.launches())
}

@Composable
internal fun ArrivalText(text: String) =
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalOrbitColors.current.onSurface,
        textAlign = TextAlign.Center
    )

@Composable
private fun cargoText(
    state: GameState,
    body: BodyState
): String {
    val mode = state.settings.numberFormatMode
    val goods =
        body.stockpiles.filterValues { it >= 1.0 }.map { (resource, amount) ->
            "${NumberFormatter.format(floor(amount), mode)} ${stringResource(resourceNameRes(resource))}"
        }
    val list = goods.joinToString(stringResource(R.string.list_separator))
    return stringResource(R.string.arrival_cargo, list, stringResource(moduleNameRes(ModuleType.SOLAR_ARRAY)))
}
