package com.orbitfoundry.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
fun HoverTooltipCard(
    title: String,
    subtitle: String,
    detailLine: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    Column(
        modifier =
            modifier
                .widthIn(max = 260.dp)
                .background(color = tokens.surfaceElevated.copy(alpha = 0.96f), shape = RoundedCornerShape(10.dp))
                .border(width = 1.dp, color = tokens.border, shape = RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = title, style = MaterialTheme.typography.labelMedium, color = tokens.onSurface)
        Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = tokens.primaryAccent)
        if (detailLine.isNotEmpty()) {
            Text(text = detailLine, style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
        }
    }
}

@Composable
fun BudgetMeterBar(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val clamped = fraction.coerceIn(0f, 1f)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = tokens.onSurfaceMuted)
            Text(text = valueText, style = MaterialTheme.typography.labelSmall, color = tokens.onSurface)
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(tokens.background)
                    .border(width = 1.dp, color = tokens.border, shape = RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(clamped)
                        .fillMaxHeight()
                        .background(barColor)
            )
        }
    }
}
