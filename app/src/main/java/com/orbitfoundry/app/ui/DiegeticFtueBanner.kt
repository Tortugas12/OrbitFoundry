package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.FtueStep
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun DiegeticFtueBanner(
    step: FtueStep,
    modifier: Modifier = Modifier
) {
    val hintRes = ftueHintRes(step) ?: return
    val tokens = LocalOrbitColors.current
    val hintText = stringResource(hintRes)
    Row(
        modifier =
            modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .testTag(OrbitTestTags.FTUE_BANNER)
                .background(tokens.surfaceElevated.copy(alpha = 0.94f), RoundedCornerShape(10.dp))
                .border(
                    width = 1.dp,
                    color = tokens.primaryAccent.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatusBadgeDot(status = StatusHealth.BALANCED, contentDescriptionText = hintText, size = 12.dp)
        Text(text = hintText, style = MaterialTheme.typography.bodyMedium, color = tokens.onSurface)
    }
}
