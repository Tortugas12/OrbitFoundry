package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors

private const val CARD_SHARE = 0.5f

/** The worlds beyond the Moon with the project that leads to each. */
internal val farLandings =
    mapOf(
        BodyId.MARS to ProjectId.MARS_LANDING,
        BodyId.BELT to ProjectId.BELT_LANDING,
        BodyId.EUROPA to ProjectId.EUROPA_LANDING
    )

/** What the satellite sees: home, the worlds the crew knows, and those that are still out of reach. */
@Composable
internal fun SolarSystemScreen(
    state: GameState,
    here: BodyId,
    onAction: (SimInputEvent) -> Unit,
    onTravel: (BodyId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val card: @Composable (Modifier) -> Unit = {
        if (state.journey.isDone(ProjectId.MOON_LANDING)) {
            ShippingPanel(state, onAction, it)
        } else {
            Column(modifier = it.verticalScroll(rememberScrollState()).padding(12.dp)) {
                ProjectCard(state, ProjectId.MOON_LANDING, onAction)
            }
        }
    }
    BoxWithConstraints(modifier = modifier.background(tokens.background).testTag(OrbitTestTags.SOLAR_SYSTEM_SCREEN)) {
        if (WindowLayout.forWidth(maxWidth) == WindowLayout.SIDE_PANEL) {
            val side = WindowLayout.sidePanelWidth(maxWidth)
            Row(modifier = Modifier.fillMaxSize()) {
                SolarMap(state, here, onTravel, onBack, Modifier.weight(1f).fillMaxHeight())
                card(Modifier.width(side))
            }
        } else {
            val cardHeight = maxHeight * CARD_SHARE
            Column(modifier = Modifier.fillMaxSize()) {
                SolarMap(state, here, onTravel, onBack, Modifier.weight(1f).fillMaxWidth())
                card(Modifier.heightIn(max = cardHeight))
            }
        }
    }
}
