package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.canvas.ShipOnMap
import com.orbitfoundry.ui.canvas.SkyNews
import com.orbitfoundry.ui.canvas.SkyPlace
import com.orbitfoundry.ui.canvas.drawSolarSystem
import com.orbitfoundry.ui.canvas.rememberSceneClock
import com.orbitfoundry.ui.scene.rememberJourneyArt
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.resourceColor

private const val CARD_SHARE = 0.5f

/** The worlds beyond the Moon with the project that leads to each. */
internal val farLandings = mapOf(BodyId.MARS to ProjectId.MARS_LANDING, BodyId.BELT to ProjectId.BELT_LANDING)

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
            ShippingPanel(state, here, onAction, onTravel, it)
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
                SolarMap(state, onBack, Modifier.weight(1f).fillMaxHeight())
                card(Modifier.width(side))
            }
        } else {
            val cardHeight = maxHeight * CARD_SHARE
            Column(modifier = Modifier.fillMaxSize()) {
                SolarMap(state, onBack, Modifier.weight(1f).fillMaxWidth())
                card(Modifier.heightIn(max = cardHeight))
            }
        }
    }
}

@Composable
private fun SolarMap(
    state: GameState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val clock = rememberSceneClock(emptyList())
    val art by rememberJourneyArt()
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium
    val names =
        mapOf(
            SkyPlace.EARTH to stringResource(R.string.world_earth),
            SkyPlace.MOON to stringResource(R.string.world_moon),
            SkyPlace.MARS to stringResource(R.string.world_mars),
            SkyPlace.BELT to stringResource(R.string.world_belt),
            SkyPlace.UNKNOWN to stringResource(R.string.world_unknown)
        )
    val news =
        SkyNews(
            landed = state.bodies.values.filter { it.unlocked && it.id != BodyId.EARTH }.map { it.id }.toSet(),
            known = farLandings.filterValues { state.journey.isKnown(it) }.keys,
            ships = state.shuttles.map { shipOnMap(it) }
        )
    val description =
        stringResource(
            when (news.known.maxOrNull()) {
                BodyId.BELT -> R.string.solar_map_description_belt
                BodyId.MARS -> R.string.solar_map_description_mars
                else -> R.string.solar_map_description
            }
        )
    Box(modifier = modifier.clipToBounds()) {
        Canvas(modifier = Modifier.fillMaxSize().semantics { contentDescription = description }) {
            drawSolarSystem(art, clock.seconds, news, tokens) { place, spot ->
                val text =
                    measurer.measure(
                        text = names.getValue(place),
                        style = style,
                        softWrap = false
                    )
                val color = if (place == SkyPlace.UNKNOWN) tokens.onSurfaceMuted else tokens.onBackground
                val half = text.size.width / 2f
                val x = (spot.x - half).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                drawText(text, color, Offset(x, spot.y))
            }
        }
        Row(
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BackButton(onBack)
            Text(
                text = stringResource(R.string.solar_title),
                style = MaterialTheme.typography.titleLarge,
                color = tokens.onBackground
            )
        }
    }
}

private fun shipOnMap(shuttle: ShuttleInFlight): ShipOnMap {
    val flown = (1.0 - shuttle.remainingSec / shuttle.totalSec).toFloat()
    return ShipOnMap(shuttle.source, shuttle.target, flown, resourceColor(shuttle.resource))
}
