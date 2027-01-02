package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** Something in Research can be done right now. */
internal fun isProjectWaiting(state: GameState): Boolean =
    ProjectId.entries.any { id ->
        val price = Projects.nextDelivery(state, id)
        val stock = state.body(Projects.def(id).district.bodyId).stockpiles
        Projects.isReadyToLaunch(state, id) || (price != null && ActionProcessor.canAfford(stock, price))
    }

/** Shows the current planet name from minute 1, alongside Solar System and Research once unlocked. */
@Composable
internal fun GameTabs(
    state: GameState,
    bodyId: BodyId,
    selected: GameTab,
    onSelect: (GameTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = GameTab.available(state)
    val tokens = LocalOrbitColors.current
    Row(
        modifier = modifier.background(tokens.surface).padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (tab in tabs) {
            val name = stringResource(tabNameRes(tab, bodyId))
            val hasNews = tab == GameTab.RESEARCH && isProjectWaiting(state)
            TabBox(
                name = name,
                description = if (hasNews) stringResource(R.string.tab_with_news, name) else name,
                isSelected = tab == selected,
                hasNews = hasNews,
                modifier = Modifier.testTag(OrbitTestTags.tab(tab))
            ) { onSelect(tab) }
        }
    }
}

@Composable
private fun TabBox(
    name: String,
    description: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    hasNews: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitColors.current
    Box(
        modifier =
            modifier
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) tokens.surfaceElevated else tokens.surface)
                .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
                .semantics { contentDescription = description }
                .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) tokens.primaryAccent else tokens.onSurfaceMuted
        )
        if (hasNews) {
            val corner = Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = 8.dp)
            Box(corner.size(7.dp).background(tokens.warningAmber, CircleShape))
        }
    }
}
