package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.DysonMilestone
import com.orbitfoundry.sim.DysonMilestones
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.ui.canvas.DysonShellGeometry
import com.orbitfoundry.ui.canvas.drawSunAndDysonShell
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
internal fun DysonShellPicture(gameState: GameState) {
    val tokens = LocalOrbitColors.current
    val dyson = gameState.dyson
    val panels = remember(dyson.totalSegments) { DysonShellGeometry.panels(dyson.totalSegments) }
    val description = stringResource(R.string.dyson_picture_desc, NumberFormatter.formatPercent(dyson.progressFraction))
    Canvas(modifier = Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = description }) {
        drawSunAndDysonShell(
            center = center,
            sunRadius = size.minDimension * 0.31f,
            panels = panels,
            completed = dyson.segmentsCompleted,
            tokens = tokens
        )
    }
}

@Composable
internal fun DysonMilestoneSection(gameState: GameState) {
    val tokens = LocalOrbitColors.current
    val next = DysonMilestones.next(gameState.dyson)
    Text(
        text = stringResource(R.string.milestones_title),
        style = MaterialTheme.typography.titleMedium,
        color = tokens.onSurface
    )
    Text(
        text = stringResource(R.string.milestones_desc),
        style = MaterialTheme.typography.bodySmall,
        color = tokens.onSurfaceMuted
    )
    Column(
        modifier = Modifier.testTag(OrbitTestTags.DYSON_MILESTONES),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (milestone in DysonMilestone.entries) {
            MilestoneRow(
                milestone = milestone,
                reached = milestone.isReached(gameState.dyson),
                isNext = milestone == next
            )
        }
    }
}

@Composable
private fun MilestoneRow(
    milestone: DysonMilestone,
    reached: Boolean,
    isNext: Boolean
) {
    val tokens = LocalOrbitColors.current
    val statusText =
        when {
            reached -> stringResource(R.string.milestone_active)
            isNext -> stringResource(R.string.milestone_next, milestone.percent)
            else -> stringResource(R.string.milestone_later, milestone.percent)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(milestoneNameRes(milestone)),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onSurface
            )
            Text(
                text = stringResource(milestoneDescRes(milestone)),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onSurfaceMuted
            )
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium,
            color =
                when {
                    reached -> tokens.balanced
                    isNext -> tokens.primaryAccent
                    else -> tokens.onSurfaceMuted
                }
        )
    }
}
