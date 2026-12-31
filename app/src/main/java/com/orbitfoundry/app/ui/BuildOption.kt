package com.orbitfoundry.app.ui

import com.orbitfoundry.sim.ActionEffect
import com.orbitfoundry.sim.ActionPreview
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.Nights
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SimInputEvent

internal data class BuildOption(
    val type: ModuleType,
    val cost: Map<ResourceType, Double>,
    val affordable: Boolean,
    val fits: Boolean,
    val isSuggested: Boolean,
    val effect: ActionEffect?,
    /** The numbers are those of the day, because it does nothing in the dark. */
    val isInShade: Boolean = false
)

/** A solar panel here would make nothing right now, although it does by day. */
internal fun isInShade(
    state: GameState,
    body: BodyState,
    padIndex: Int,
    type: ModuleType?
): Boolean = type == ModuleType.SOLAR_ARRAY && Nights.sunAt(body, state, Districts.districtOf(body.id, padIndex)) <= 0.0

/** Everything that can stand on this pad. What belongs in the district comes first, and in each group the suggestion. */
internal fun buildOptions(
    state: GameState,
    bodyId: BodyId,
    padIndex: Int,
    suggested: ModuleType?
): List<BuildOption> {
    val body = state.body(bodyId)
    val current = body.pads[padIndex]
    val district = Districts.districtOf(bodyId, padIndex)
    val pool = ActionProcessor.addMaps(body.stockpiles, current.investedCost)
    return Catalog.availableModules(bodyId, state).filter { it != current.activeType }.map { type ->
        val action =
            if (current.activeType == null) {
                SimInputEvent.BuildModule(bodyId, padIndex, type)
            } else {
                SimInputEvent.SwapModule(bodyId, padIndex, type)
            }
        val cost = ActionProcessor.costOf(state, action)
        val inShade = isInShade(state, body, padIndex, type)
        BuildOption(
            type = type,
            cost = cost,
            affordable = ActionProcessor.canAfford(pool, cost),
            fits = district != null && Districts.isFit(district, type),
            isSuggested = type == suggested,
            effect = ActionPreview.of(if (inShade) Nights.byDay(state, bodyId) else state, bodyId, action),
            isInShade = inShade
        )
    }.sortedWith(compareByDescending<BuildOption> { it.fits }.thenByDescending { it.isSuggested })
}
