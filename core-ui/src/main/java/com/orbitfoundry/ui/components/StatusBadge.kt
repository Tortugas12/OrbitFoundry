package com.orbitfoundry.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
        StatusHealth.FROZEN -> tokens.primaryAccent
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
