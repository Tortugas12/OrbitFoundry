package com.orbitfoundry.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.DistrictLinks
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.scene.BuildingView
import com.orbitfoundry.ui.scene.DistrictView
import com.orbitfoundry.ui.scene.SceneView

/** What a pad is called in tooltips and by screen readers. */
internal data class PadLabel(
    val title: String,
    val place: String,
    val hint: String
)

internal data class SceneLabels(
    val pads: List<PadLabel>,
    val districts: Map<DistrictId, String>
)

/** The names are passed in, so this stays free of Android and can be tested. */
internal fun buildSceneView(
    uiState: OrbitUiState,
    names: Map<DistrictId, String>,
    sprites: Map<ModuleType, ImageBitmap>
): SceneView {
    val body = uiState.gameState.body(uiState.selectedBody)
    val budget = ThrottleCalculator.computeBodyBudget(body, uiState.gameState)
    return SceneView(
        buildings = body.pads.map { pad -> pad.activeType?.let { buildingView(body, it, pad.level, sprites) } },
        districts =
            Districts.forBody(body.id).map { def ->
                val isHot = budget.districts[def.id]?.isHot == true
                DistrictView(
                    id = def.id,
                    name = names.getValue(def.id),
                    isOpen = def.id in body.openDistricts,
                    status = if (isHot) StatusHealth.HEAT_SOFT_THROTTLED else StatusHealth.BALANCED
                )
            },
        selectedPad = uiState.selectedPad ?: uiState.movingFromPad,
        selectedDistrict = uiState.selectedDistrict,
        links = uiState.selectedPad?.let { linksAround(body, it) }.orEmpty(),
        isMoving = uiState.movingFromPad != null
    )
}

private fun buildingView(
    body: BodyState,
    type: ModuleType,
    level: Int,
    sprites: Map<ModuleType, ImageBitmap>
): BuildingView {
    val isMax = level >= Catalog.MAX_LEVEL
    return BuildingView(
        type = type,
        level = level,
        milestones = Catalog.milestoneLevels.count { it <= level },
        affordable =
            !isMax && ActionProcessor.canAfford(body.stockpiles, Catalog.moduleCostForLevel(type, level + 1)),
        sprite = sprites[type]
    )
}

/** Both directions: who feeds this building, and whom it feeds. */
private fun linksAround(
    body: BodyState,
    padIndex: Int
) = body.pads.flatMap { DistrictLinks.linksFor(body, it.index) }
    .filter { it.padIndex == padIndex || it.supplierIndex == padIndex }

@Composable
internal fun rememberSceneView(
    uiState: OrbitUiState,
    sprites: Map<ModuleType, ImageBitmap>
): SceneView {
    val names = Districts.forBody(uiState.selectedBody).associate { it.id to stringResource(districtNameRes(it.id)) }
    return remember(uiState, sprites, names) { buildSceneView(uiState, names, sprites) }
}

@Composable
internal fun sceneLabels(body: BodyState): SceneLabels {
    val pads =
        body.pads.map { pad ->
            val type = pad.activeType
            val place = Districts.districtOf(body.id, pad.index)?.let { stringResource(districtNameRes(it)) }.orEmpty()
            if (type == null) {
                PadLabel(stringResource(R.string.pad_empty), place, stringResource(R.string.tooltip_empty_pad))
            } else {
                val title = stringResource(R.string.building_level, stringResource(moduleNameRes(type)), pad.level)
                PadLabel(title, place, stringResource(R.string.tooltip_building))
            }
        }
    val districts =
        Districts.forBody(body.id).associate { def ->
            val name = stringResource(districtNameRes(def.id))
            def.id to if (def.id in body.openDistricts) name else stringResource(R.string.district_closed_label, name)
        }
    return SceneLabels(pads, districts)
}
