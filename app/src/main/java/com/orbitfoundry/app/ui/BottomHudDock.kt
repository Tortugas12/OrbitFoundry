package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.ui.theme.LocalOrbitColors

private enum class DockIconKind {
    BUILD,
    TECH,
    ROUTES,
    SOLAR_MAP,
    SETTINGS
}

@Composable
fun BottomHudDock(
    onOpenBuild: () -> Unit,
    onOpenOverlay: (ActiveOverlay) -> Unit,
    onToggleSolarMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val dockShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(OrbitTestTags.BOTTOM_DOCK)
                .background(tokens.surface.copy(alpha = 0.88f), dockShape)
                .border(width = 1.dp, color = tokens.border, shape = dockShape)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockActions(onOpenBuild, onOpenOverlay, onToggleSolarMap)
    }
}

/** Medium-width counterpart of [BottomHudDock]: the same 5 actions, docked on the side. */
@Composable
fun SideNavRail(
    onOpenBuild: () -> Unit,
    onOpenOverlay: (ActiveOverlay) -> Unit,
    onToggleSolarMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .testTag(OrbitTestTags.NAV_RAIL)
                .background(tokens.surface.copy(alpha = 0.90f))
                .border(width = 1.dp, color = tokens.border)
                .padding(horizontal = 6.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DockActions(onOpenBuild, onOpenOverlay, onToggleSolarMap)
    }
}

@Composable
private fun DockActions(
    onOpenBuild: () -> Unit,
    onOpenOverlay: (ActiveOverlay) -> Unit,
    onToggleSolarMap: () -> Unit
) {
    DockIconButton(
        icon = DockIconKind.BUILD,
        label = stringResource(R.string.nav_build),
        tag = OrbitTestTags.NAV_BUILD_BTN,
        onClick = onOpenBuild
    )
    DockIconButton(
        icon = DockIconKind.TECH,
        label = stringResource(R.string.nav_tech),
        tag = OrbitTestTags.NAV_TECH_BTN,
        onClick = { onOpenOverlay(ActiveOverlay.TECH) }
    )
    DockIconButton(
        icon = DockIconKind.ROUTES,
        label = stringResource(R.string.nav_routes),
        tag = OrbitTestTags.NAV_ROUTES_BTN,
        onClick = { onOpenOverlay(ActiveOverlay.ROUTES) }
    )
    DockIconButton(
        icon = DockIconKind.SOLAR_MAP,
        label = stringResource(R.string.nav_solar_map),
        tag = OrbitTestTags.NAV_SOLAR_MAP_BTN,
        onClick = onToggleSolarMap
    )
    DockIconButton(
        icon = DockIconKind.SETTINGS,
        label = stringResource(R.string.nav_settings),
        tag = OrbitTestTags.NAV_SETTINGS_BTN,
        onClick = { onOpenOverlay(ActiveOverlay.SETTINGS) }
    )
}

@Composable
private fun DockIconButton(
    icon: DockIconKind,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            Modifier
                .testTag(tag)
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            drawDockGlyph(icon, tokens.primaryAccent)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.onSurface
        )
    }
}

private fun DrawScope.drawDockGlyph(
    icon: DockIconKind,
    color: Color
) {
    val w = size.width
    val h = size.height
    val strokeW = w * 0.11f
    val stroke = Stroke(width = strokeW, cap = StrokeCap.Round)
    val dotR = w * 0.12f
    when (icon) {
        DockIconKind.BUILD -> {
            val mastX = w * 0.30f
            val jibY = h * 0.24f
            val hookX = w * 0.72f
            val hookBot = h * 0.56f
            val hookW = strokeW * 0.8f
            val crateTopLeft = Offset(w * 0.60f, hookBot)
            val crateSize = Size(w * 0.24f, h * 0.22f)
            val mastBot = Offset(mastX, h * 0.90f)
            val mastTop = Offset(mastX, h * 0.18f)
            val jibLeft = Offset(w * 0.14f, jibY)
            val jibRight = Offset(w * 0.88f, jibY)
            drawLine(color, mastBot, mastTop, strokeW, StrokeCap.Round)
            drawLine(color, jibLeft, jibRight, strokeW, StrokeCap.Round)
            drawLine(color, Offset(hookX, jibY), Offset(hookX, hookBot), hookW)
            drawRect(color, crateTopLeft, crateSize)
        }
        DockIconKind.TECH -> {
            val hOvalPos = Offset(w * 0.10f, h * 0.30f)
            val hOvalSize = Size(w * 0.80f, h * 0.40f)
            val vOvalPos = Offset(w * 0.30f, h * 0.10f)
            val vOvalSize = Size(w * 0.40f, h * 0.80f)
            drawOval(color, hOvalPos, hOvalSize, style = stroke)
            drawOval(color, vOvalPos, vOvalSize, style = stroke)
            drawCircle(color, dotR, center)
        }
        DockIconKind.ROUTES -> {
            val p1 = Offset(w * 0.18f, h * 0.75f)
            val p2 = Offset(w * 0.45f, h * 0.28f)
            val p3 = Offset(w * 0.82f, h * 0.62f)
            drawLine(color, p1, p2, strokeW)
            drawLine(color, p2, p3, strokeW)
            drawCircle(color, dotR, p1)
            drawCircle(color, dotR, p2)
            drawCircle(color, dotR, p3)
        }
        DockIconKind.SOLAR_MAP -> {
            val bodyR = w * 0.28f
            val ringPos = Offset(w * 0.06f, h * 0.34f)
            val ringSize = Size(w * 0.88f, h * 0.32f)
            drawCircle(color, bodyR, center, style = stroke)
            drawOval(color, ringPos, ringSize, style = stroke)
        }
        DockIconKind.SETTINGS -> {
            val gearR = w * 0.34f
            val gearW = w * 0.16f
            drawCircle(color, gearR, center, style = Stroke(width = gearW))
            drawCircle(color, dotR, center)
        }
    }
}
