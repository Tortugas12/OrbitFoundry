package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ShuttleInFlight
import com.orbitfoundry.ui.canvas.SkyView
import com.orbitfoundry.ui.theme.LocalOrbitColors
import kotlin.math.roundToInt

private const val BUTTON_STEP = 1.7f
private const val TOUCH_SIDE = 48f

@Composable
internal fun WorldTarget(
    sky: SkyState,
    state: GameState,
    world: BodyId,
    here: BodyId,
    isKnown: Boolean,
    onClick: () -> Unit
) {
    val name = stringResource(worldInTextRes(world))
    val text =
        when {
            !isKnown -> stringResource(R.string.world_unknown)
            world == here -> stringResource(R.string.sky_here, name)
            state.body(world).unlocked -> stringResource(R.string.action_travel, name)
            else -> name
        }
    SkyTarget(text, OrbitTestTags.travelButton(world), sky, { it.center(world) to it.radius(world, isKnown) }, onClick)
}

/** An invisible button over something on the map. It moves along, and can be reached with the keyboard. */
@Composable
internal fun SkyTarget(
    text: String,
    tag: String,
    sky: SkyState,
    place: (SkyView) -> Pair<Offset, Float>,
    onClick: () -> Unit
) {
    val side = TOUCH_SIDE.dp
    Box(
        modifier =
            Modifier
                .offset {
                    val (center, _) = place(sky.view)
                    val corner = center - Offset(TOUCH_SIDE / 2f, TOUCH_SIDE / 2f)
                    IntOffset((corner.x * density).roundToInt(), (corner.y * density).roundToInt())
                }.size(side)
                .clip(CircleShape)
                .testTag(tag)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = text }
    )
}

@Composable
internal fun MapTitle(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BackButton(onBack)
        Text(
            text = stringResource(R.string.solar_title),
            style = MaterialTheme.typography.titleLarge,
            color = LocalOrbitColors.current.onBackground
        )
    }
}

@Composable
internal fun ZoomButtons(
    sky: SkyState,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ZoomButton(R.string.sky_zoom_all_sign, R.string.sky_zoom_all, "all") { sky.showAll() }
        ZoomButton(R.string.sky_zoom_out_sign, R.string.sky_zoom_out, "out") { sky.zoom(1f / BUTTON_STEP) }
        ZoomButton(R.string.sky_zoom_in_sign, R.string.sky_zoom_in, "in") { sky.zoom(BUTTON_STEP) }
    }
}

@Composable
private fun ZoomButton(
    sign: Int,
    label: Int,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val text = stringResource(label)
    Box(
        modifier =
            Modifier
                .size(TOUCH_SIDE.dp)
                .clip(CircleShape)
                .background(tokens.surfaceElevated)
                .border(1.dp, tokens.ringLine, CircleShape)
                .testTag(OrbitTestTags.skyTarget("zoom_$tag"))
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = text },
        contentAlignment = Alignment.Center
    ) {
        Text(stringResource(sign), style = MaterialTheme.typography.titleLarge, color = tokens.onSurface)
    }
}

@Composable
internal fun shipName(shuttle: ShuttleInFlight): String =
    stringResource(
        R.string.sky_ship,
        stringResource(resourceNameRes(shuttle.primaryResource)),
        stringResource(worldInTextRes(shuttle.source)),
        stringResource(worldInTextRes(shuttle.target))
    )
