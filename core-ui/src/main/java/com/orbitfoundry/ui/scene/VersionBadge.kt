package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.canvas.drawStatusShapeOnCanvas
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.sin

private const val BADGE_RADIUS = 9f

/** A round mark beside the building: dots while it is changed, a plus for an open choice, or the picked version. */
internal fun DrawScope.drawVersionBadge(
    center: Offset,
    radius: Float,
    building: BuildingView,
    seconds: Float,
    tokens: OrbitColorTokens
) {
    if (!building.isRefitting && !building.hasOpenChoice && building.version == null) return
    val spot = center + Offset(radius * 0.74f, -radius * 0.62f)
    val inner = BADGE_RADIUS * 0.5f
    val pulse = if (building.hasOpenChoice) 1f + 0.1f * sin(seconds * 3f) else 1f
    val rim = if (building.hasOpenChoice) tokens.primaryAccent else tokens.border
    val thick = 2.2f
    val dot = 1.7f
    drawCircle(tokens.surface, BADGE_RADIUS * pulse, spot)
    drawCircle(rim, BADGE_RADIUS * pulse, spot, style = Stroke(if (building.hasOpenChoice) 2f else 1f))
    when {
        building.isRefitting ->
            for (nth in -1..1) drawCircle(tokens.warningAmber, dot, spot + Offset(nth * inner, 0f))
        building.hasOpenChoice -> {
            drawLine(rim, spot - Offset(inner, 0f), spot + Offset(inner, 0f), thick, StrokeCap.Round)
            drawLine(rim, spot - Offset(0f, inner), spot + Offset(0f, inner), thick, StrokeCap.Round)
        }
        // Told apart by shape as well as by color.
        building.version == EvolutionOption.FIRST ->
            drawStatusShapeOnCanvas(StatusHealth.POWER_SOFT_THROTTLED, spot, inner, tokens.heatAlert)
        else -> drawStatusShapeOnCanvas(StatusHealth.BOTH_THROTTLED, spot, inner, tokens.holdingCargo)
    }
}
