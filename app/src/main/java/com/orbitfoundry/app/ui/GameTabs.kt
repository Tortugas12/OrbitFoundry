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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.TabEntry
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.ui.theme.LocalOrbitColors

private const val MOST_WORLD_TABS = 3

/** Something in Research can be done right now. */
internal fun isProjectWaiting(state: GameState): Boolean =
    ProjectId.entries.any { id ->
        val price = Projects.nextDelivery(state, id)
        val stock = state.body(Projects.def(id).district.bodyId).stockpiles
        Projects.isReadyToLaunch(state, id) || (price != null && ActionProcessor.canAfford(stock, price))
    }

/** Nothing at all while there is only the factory. */
@Composable
internal fun GameTabs(
    state: GameState,
    bodyId: BodyId,
    selected: GameTab,
    onSelect: (TabEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = TabEntry.available(state)
    if (tabs.size < 2) return
    val tokens = LocalOrbitColors.current
    // More names than this would push everything else out of the bar.
    val worlds = tabs.mapNotNull { it.world }
    val shown = if (worlds.size > MOST_WORLD_TABS) tabs.filter { it.world == null } else tabs
    Row(
        modifier = modifier.background(tokens.surface).padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (shown.size < tabs.size) {
            WorldSwitch(worlds, bodyId, isSelected = selected == GameTab.FACTORY) {
                onSelect(TabEntry(GameTab.FACTORY, it))
            }
        }
        for (entry in shown) {
            val name = stringResource(tabNameRes(entry))
            val hasNews = entry.tab == GameTab.RESEARCH && isProjectWaiting(state)
            TabBox(
                name = name,
                description = if (hasNews) stringResource(R.string.tab_with_news, name) else name,
                isSelected = entry.tab == selected && (entry.world == null || entry.world == bodyId),
                hasNews = hasNews,
                modifier = Modifier.testTag(OrbitTestTags.tab(entry))
            ) { onSelect(entry) }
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

/** One tab for all worlds. It has the name of the one the player is on and opens the list of the others. */
@Composable
private fun WorldSwitch(
    worlds: List<BodyId>,
    here: BodyId,
    isSelected: Boolean,
    onSelect: (BodyId) -> Unit
) {
    val tokens = LocalOrbitColors.current
    var isOpen by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    Box {
        val name = stringResource(worldNameRes(here))
        TabBox(
            name = stringResource(R.string.tab_worlds_name, name),
            description = stringResource(R.string.tab_worlds, name),
            isSelected = isSelected,
            modifier = Modifier.testTag(OrbitTestTags.WORLD_SWITCH)
        ) { isOpen = true }
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            containerColor = tokens.surfaceElevated
        ) {
            // A window of its own doesn't know yet how large the game is shown.
            CompositionLocalProvider(LocalDensity provides density) {
                for (world in worlds) {
                    val isHere = world == here && isSelected
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(worldNameRes(world)),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (world == here) tokens.primaryAccent else tokens.onSurface
                            )
                        },
                        onClick = {
                            isOpen = false
                            if (!isHere) onSelect(world)
                        },
                        modifier =
                            Modifier
                                .testTag(OrbitTestTags.tab(TabEntry(GameTab.FACTORY, world)))
                                .semantics { this.selected = world == here }
                    )
                }
            }
        }
    }
}
