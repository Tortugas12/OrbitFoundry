package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** The worlds beyond the Moon with the project that leads to each. */
internal val farLandings =
    mapOf(
        BodyId.MARS to ProjectId.MARS_LANDING,
        BodyId.BELT to ProjectId.BELT_LANDING,
        BodyId.EUROPA to ProjectId.EUROPA_LANDING
    )

/** Full-screen Solar System map. Tapping any planet opens its detail popup with stats, travel, and shipping. */
@Composable
internal fun SolarSystemScreen(
    state: GameState,
    here: BodyId,
    onAction: (SimInputEvent) -> Unit,
    onTravel: (BodyId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    atDysonStation: Boolean = false,
    onTravelToStation: () -> Unit = {}
) {
    val tokens = LocalOrbitColors.current
    Box(modifier = modifier.background(tokens.background).testTag(OrbitTestTags.SOLAR_SYSTEM_SCREEN)) {
        SolarMap(
            state = state,
            here = here,
            onAction = onAction,
            onTravel = onTravel,
            onBack = onBack,
            atDysonStation = atDysonStation,
            onTravelToStation = onTravelToStation,
            modifier = Modifier.fillMaxSize()
        )
    }
}
