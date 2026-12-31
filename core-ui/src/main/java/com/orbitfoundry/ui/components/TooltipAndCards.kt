package com.orbitfoundry.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
