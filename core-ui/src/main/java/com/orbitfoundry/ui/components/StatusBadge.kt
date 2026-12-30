package com.orbitfoundry.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.OrbitColorTokens

fun colorForStatus(
    status: StatusHealth,
    tokens: OrbitColorTokens
): Color =
    when (status) {
        StatusHealth.BALANCED -> tokens.balanced
        StatusHealth.POWER_SOFT_THROTTLED -> tokens.warningAmber
        StatusHealth.HEAT_SOFT_THROTTLED -> tokens.heatAlert
        StatusHealth.BOTH_THROTTLED -> tokens.heatAlert
        StatusHealth.HOLDING_CARGO -> tokens.holdingCargo
    }

@Composable
fun StatusBadgeDot(
    status: StatusHealth,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp
) {
    val tokens = LocalOrbitColors.current
    val tint = colorForStatus(status, tokens)
    Canvas(
        modifier =
            modifier
                .size(size)
                .semantics { contentDescription = contentDescriptionText }
    ) {
        drawStatusShapeOnCanvas(
            status = status,
            center = Offset(this.size.width / 2f, this.size.height / 2f),
            radius = this.size.minDimension * 0.42f,
            color = tint
        )
    }
}

@Composable
fun StatusBadgePill(
    status: StatusHealth,
    label: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val tint = colorForStatus(status, tokens)
    Row(
        modifier =
            modifier
                .background(color = tokens.surfaceElevated, shape = RoundedCornerShape(12.dp))
                .border(width = 1.dp, color = tint.copy(alpha = 0.65f), shape = RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatusBadgeDot(status = status, contentDescriptionText = label, size = 12.dp)
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurface
        )
    }
}
