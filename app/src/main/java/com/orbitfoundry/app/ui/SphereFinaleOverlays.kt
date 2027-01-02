package com.orbitfoundry.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.ui.scene.FinaleAct
import com.orbitfoundry.ui.scene.SphereMoment
import com.orbitfoundry.ui.theme.LocalOrbitColors

private val hudBg = Color(0xCC060918)
private val hudText = Color(0xFFF6F2E9)
private val goldAccent = Color(0xFFFFCF6E)
private val overloadColor = Color(0xFFFF5E7E)
private val riftCyan = Color(0xFF4BE2FF)

/** HUD overlays for the 3-act Ignition Finale: pre-ignition button, live telemetry, crew beats & anomaly badges. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FinaleStageOverlay(
    part: ProjectId,
    isLast: Boolean,
    moment: SphereMoment,
    timeSec: Float,
    waitingForIgnite: Boolean,
    onIgnite: () -> Unit,
    onSkip: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        if (isLast && moment.act in setOf(FinaleAct.TRIUMPH, FinaleAct.SURGE, FinaleAct.RIFT)) {
            FinaleTelemetryBar(moment, Modifier.align(Alignment.TopCenter))
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isLast && moment.act == FinaleAct.RIFT) {
                AnomalyReadingsRow()
            }
            if (waitingForIgnite) {
                IgniteCallToAction(onIgnite)
            } else {
                val caption = finaleCaptionFor(part, isLast, moment, timeSec)
                if (caption.isNotEmpty()) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.titleMedium,
                        color = hudText,
                        textAlign = TextAlign.Center,
                        modifier =
                            Modifier
                                .background(hudBg, RoundedCornerShape(16.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
            TextButton(
                onClick = onSkip,
                colors = ButtonDefaults.textButtonColors(containerColor = hudBg, contentColor = hudText),
                modifier = Modifier.testTag(OrbitTestTags.VOYAGE_SKIP_BTN)
            ) {
                Text(stringResource(R.string.voyage_skip), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun FinaleTelemetryBar(
    moment: SphereMoment,
    modifier: Modifier = Modifier
) {
    val (text, color) =
        when (moment.act) {
            FinaleAct.TRIUMPH -> stringResource(R.string.finale_telemetry_nominal, moment.powerPercent) to goldAccent
            FinaleAct.SURGE -> stringResource(R.string.finale_telemetry_overload, moment.powerPercent) to overloadColor
            FinaleAct.RIFT -> stringResource(R.string.finale_telemetry_lost) to riftCyan
            else -> "" to hudText
        }
    if (text.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = hudBg,
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun IgniteCallToAction(onIgnite: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = hudBg,
        border = BorderStroke(1.5.dp, goldAccent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.finale_ignite_prompt),
                style = MaterialTheme.typography.bodyLarge,
                color = hudText,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onIgnite,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = goldAccent, contentColor = Color(0xFF141008)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(OrbitTestTags.DYSON_IGNITE_BTN)
            ) {
                Text(stringResource(R.string.finale_ignite_btn), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnomalyReadingsRow() {
    val badges =
        listOf(
            R.string.finale_anomaly_gravity to overloadColor,
            R.string.finale_anomaly_flux to riftCyan,
            R.string.finale_anomaly_thermal to goldAccent,
            R.string.finale_unknown_signal to Color(0xFFE08BFF)
        )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for ((res, color) in badges) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = hudBg,
                border = BorderStroke(1.dp, color.copy(alpha = 0.7f))
            ) {
                Text(
                    text = stringResource(res),
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun finaleCaptionFor(
    part: ProjectId,
    isLast: Boolean,
    moment: SphereMoment,
    timeSec: Float
): String {
    if (!isLast) {
        val name = stringResource(projectNameRes(part))
        return if (moment.way >= 1f) {
            "$name: ${stringResource(projectRewardRes(part))}"
        } else {
            stringResource(R.string.sphere_part_flies, name)
        }
    }
    return when (moment.act) {
        FinaleAct.APPROACH -> stringResource(R.string.sphere_part_flies, stringResource(projectNameRes(part)))
        FinaleAct.READY_TO_IGNITE -> stringResource(R.string.finale_ignite_prompt)
        FinaleAct.TRIUMPH ->
            stringResource(if (timeSec < 10.5f) R.string.finale_act1_dot else R.string.finale_act1_ellis)
        FinaleAct.SURGE ->
            stringResource(if (timeSec < 20.0f) R.string.finale_act2_ellis else R.string.finale_act2_dot)
        FinaleAct.RIFT -> stringResource(R.string.finale_act3_dot)
    }
}

/** Upgraded End of Act I cliffhanger recap card. Everything the player built stays safe behind it. */
@Composable
internal fun ToBeContinuedCard(
    state: GameState,
    onDone: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(20.dp)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AnimatedVisibility(visible = true) {
        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.BottomCenter) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 500.dp)
                        .padding(16.dp)
                        .background(tokens.surface.copy(alpha = 0.95f), shape)
                        .border(2.dp, tokens.warningAmber, shape)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                        .testTag(OrbitTestTags.TO_BE_CONTINUED),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = tokens.warningAmber.copy(alpha = 0.18f)) {
                    Text(
                        text = stringResource(R.string.finale_act1_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.warningAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.finale_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.onSurface,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        }
                )
                ArrivalText(stringResource(R.string.finale_cliffhanger_body))
                ArrivalText(journeyStats(state))
                ArrivalText(stringResource(R.string.dyson_perk_core))
                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(14.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = tokens.warningAmber,
                            contentColor = tokens.onWarm
                        ),
                    modifier =
                        Modifier
                            .heightIn(min = 48.dp)
                            .fillMaxWidth()
                            .focusRequester(focus)
                            .testTag(OrbitTestTags.FINALE_BTN)
                ) {
                    Text(stringResource(R.string.finale_back), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
