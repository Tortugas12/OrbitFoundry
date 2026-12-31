package com.orbitfoundry.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.OrbitUiState
import com.orbitfoundry.sim.ActionProcessor
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyProductionStep
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GoodsFlows
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.Pad
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.ThermometerReading
import com.orbitfoundry.ui.scene.BuildingView
import com.orbitfoundry.ui.scene.DistrictView
import com.orbitfoundry.ui.scene.SceneView
import com.orbitfoundry.ui.scene.SignTemperature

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
    temperatures: Map<DistrictId, String>,
    sprites: Map<ModuleType, ImageBitmap>
): SceneView {
    val body = uiState.gameState.body(uiState.selectedBody)
    val budget = ThrottleCalculator.computeBodyBudget(body, uiState.gameState)
    val activity = BodyProductionStep.activity(body, uiState.gameState)
    return SceneView(
        buildings =
            body.pads.map { pad ->
                pad.activeType?.let { buildingView(body, pad, sprites[it], activity[pad.index] ?: 0.0) }
            },
        districts =
            Districts.forBody(body.id).map { def ->
                val district = budget.districts[def.id]
                val isHot = district?.isHot == true
                DistrictView(
                    id = def.id,
                    name = names.getValue(def.id),
                    isOpen = def.id in body.openDistricts,
                    status = if (isHot) StatusHealth.HEAT_SOFT_THROTTLED else StatusHealth.BALANCED,
                    temperature =
                        district?.let {
                            val text = temperatures[def.id].orEmpty()
                            SignTemperature(text, ThermometerReading.of(body.id, it.temperature))
                        }
                )
            },
        selectedPad = uiState.selectedPad ?: uiState.movingFromPad,
        selectedDistrict = uiState.selectedDistrict,
        flows = GoodsFlows.of(body),
        isMoving = uiState.movingFromPad != null
    )
}

private fun buildingView(
    body: BodyState,
    pad: Pad,
    sprite: ImageBitmap?,
    activity: Double
): BuildingView {
    val type = checkNotNull(pad.activeType)
    val isMax = pad.level >= Catalog.MAX_LEVEL
    return BuildingView(
        type = type,
        level = pad.level,
        milestones = Catalog.milestoneLevels.count { it <= pad.level },
        affordable =
            !isMax && ActionProcessor.canAfford(body.stockpiles, Catalog.moduleCostForLevel(type, pad.level + 1)),
        activity = activity.toFloat(),
        sprite = sprite,
        isAnimated = body.id == BodyId.EARTH
    )
}

@Composable
internal fun rememberSceneView(
    uiState: OrbitUiState,
    sprites: Map<ModuleType, ImageBitmap>
): SceneView {
    val names = Districts.forBody(uiState.selectedBody).associate { it.id to stringResource(districtNameRes(it.id)) }
    val state = uiState.gameState
    val body = state.body(uiState.selectedBody)
    val budget = remember(state, body.id) { ThrottleCalculator.computeBodyBudget(body, state) }
    val unit = state.settings.temperatureUnit
    val temperatures = budget.districts.mapValues { temperatureText(it.value.temperature, unit) }
    return remember(uiState, sprites, names, temperatures) { buildSceneView(uiState, names, temperatures, sprites) }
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
