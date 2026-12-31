package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.PlacementPreview
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.theme.LocalOrbitColors

@Composable
internal fun ModuleCatalogList(
    modules: List<ModuleType>,
    pool: Map<ResourceType, Double>,
    mode: NumberFormatMode,
    buttonLabel: String,
    previewOf: (ModuleType) -> PlacementPreview,
    onAction: (ModuleType) -> Unit
) {
    val tokens = LocalOrbitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (moduleType in modules) {
            val cost = Catalog.moduleCostForLevel(moduleType, 1)
            val affordable = cost.all { (res, amt) -> (pool[res] ?: 0.0) >= amt }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(tokens.surfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(moduleNameRes(moduleType)),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.onSurface
                    )
                    Text(
                        text = formatCostMap(cost, mode),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onSurfaceMuted
                    )
                    placementText(previewOf(moduleType))?.let { bonus ->
                        Text(
                            text = bonus,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.primaryAccent,
                            modifier = Modifier.testTag(OrbitTestTags.linkPreview(moduleType.name))
                        )
                    }
                }
                Button(
                    onClick = { onAction(moduleType) },
                    enabled = affordable,
                    modifier = Modifier.testTag(OrbitTestTags.buildButton(moduleType.name))
                ) {
                    Text(text = buttonLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
