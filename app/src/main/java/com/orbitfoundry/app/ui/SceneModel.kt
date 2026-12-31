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
import com.orbitfoundry.sim.CommonSilo
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.Evolutions
import com.orbitfoundry.sim.GameClock
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.GameTime
import com.orbitfoundry.sim.GoodsFlows
import com.orbitfoundry.sim.Modernization
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.Nights
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Overdrive
import com.orbitfoundry.sim.Pad
import com.orbitfoundry.sim.ProjectId
import com.orbitfoundry.sim.Projects
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.ThrottleCalculator
import com.orbitfoundry.ui.components.ThermometerReading
import com.orbitfoundry.ui.scene.BuildingPictures
import com.orbitfoundry.ui.scene.BuildingView
import com.orbitfoundry.ui.scene.CargoFlight
import com.orbitfoundry.ui.scene.DayLight
import com.orbitfoundry.ui.scene.DistrictView
import com.orbitfoundry.ui.scene.LunarLight
import com.orbitfoundry.ui.scene.ProjectSite
import com.orbitfoundry.ui.scene.SceneLight
import com.orbitfoundry.ui.scene.SceneView
import com.orbitfoundry.ui.scene.ShipView
import com.orbitfoundry.ui.scene.SignTemperature
import com.orbitfoundry.ui.scene.rememberBuildingPictures
import kotlin.math.ceil

private const val TEN = 10
private const val SECONDS_PER_MINUTE = 60.0
private const val TENS_PER_HOUR = 6

/** What a pad is called in tooltips and by screen readers. */
internal data class PadLabel(
    val title: String,
    val place: String,
    val hint: String
)

internal data class SceneLabels(
    val pads: List<PadLabel>,
    val districts: Map<DistrictId, String>,
    val silo: PadLabel,
    /** Null while nothing is being built on the horizon. */
    val site: String?
)

/** The names are passed in, so this stays free of Android and can be tested. */
internal fun buildSceneView(
    uiState: OrbitUiState,
    names: Map<DistrictId, String>,
    temperatures: Map<DistrictId, String>,
    pictures: BuildingPictures
): SceneView {
    val body = uiState.gameState.body(uiState.selectedBody)
    val budget = ThrottleCalculator.computeBodyBudget(body, uiState.gameState)
    val activity = BodyProductionStep.activity(body, uiState.gameState)
    return SceneView(
        world = body.id,
        light = sceneLight(body, uiState.gameState),
        buildings =
            body.pads.map { pad ->
                pad.activeType?.let {
                    buildingView(
                        uiState.gameState,
                        body,
                        pad,
                        pictures.of(it, Modernization.isModern(pad, body.id)),
                        activity[pad.index] ?: 0.0
                    )
                }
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
                        },
                    isPushed = Overdrive.isOn(uiState.gameState, def.id)
                )
            },
        selectedPad = uiState.selectedPad ?: uiState.movingFromPad,
        selectedDistrict = uiState.selectedDistrict,
        silo = siloView(body),
        isSiloSelected = uiState.isSiloSelected,
        routes = GoodsFlows.of(body, uiState.gameState),
        connectedPads = GoodsFlows.connectedPads(body),
        isMoving = uiState.movingFromPad != null,
        site = projectSite(uiState.gameState).takeIf { body.id == BodyId.EARTH },
        ships = shipsNear(body, uiState.gameState),
        hasLander = body.id != BodyId.EARTH
    )
}

/** The road to the Moon comes first. A side project stands there while the road waits for an idea. */
internal fun projectSite(state: GameState): ProjectSite? {
    val open = ProjectId.entries.filter { state.journey.isKnown(it) && !state.journey.isDone(it) }
    val shown = Projects.current(state) ?: open.firstOrNull() ?: return null
    return ProjectSite(shown, state.journey.projects.getValue(shown).delivered)
}

private fun isAffordable(
    body: BodyState,
    cost: Map<ResourceType, Double>
): Boolean = ActionProcessor.canAfford(body.stockpiles, cost)

private fun siloView(body: BodyState): BuildingView {
    val silo = body.silo
    val canGrow = silo.level < Catalog.MAX_LEVEL
    return BuildingView(
        type = null,
        level = silo.level,
        milestones = Catalog.milestoneLevels.count { it <= silo.level },
        affordable =
            canGrow && isAffordable(body, Modernization.siloCostForLevel(silo.level + 1, body.id)),
        activity = 1f,
        sprite = null,
        version = silo.version,
        hasOpenChoice = CommonSilo.canPickVersion(silo) && silo.version == null,
        isRefitting = silo.isRefitting,
        isModern = Modernization.isModern(body)
    )
}

private fun buildingView(
    state: GameState,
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
            !isMax && isAffordable(body, Modernization.costForLevel(type, pad.level + 1, body.id)),
        activity = activity.toFloat(),
        sprite = sprite,
        version = pad.version,
        hasOpenChoice = Evolutions.openChoice(state, pad) != null,
        isRefitting = pad.isRefitting,
        isModern = Modernization.isModern(pad, body.id)
    )
}

@Composable
internal fun rememberSceneView(
    uiState: OrbitUiState,
    pictures: BuildingPictures
): SceneView {
    val names = Districts.forBody(uiState.selectedBody).associate { it.id to stringResource(districtNameRes(it.id)) }
    val state = uiState.gameState
    val body = state.body(uiState.selectedBody)
    val budget = remember(state, body.id) { ThrottleCalculator.computeBodyBudget(body, state) }
    val unit = state.settings.temperatureUnit
    val temperatures = budget.districts.mapValues { temperatureText(it.value.temperature, unit) }
    val view =
        remember(uiState, pictures, names, temperatures) { buildSceneView(uiState, names, temperatures, pictures) }
    val hasNights = Catalog.bodyDef(body.id).hasNights
    val sign = if (hasNights) sunText(body, state) else dateText(GameClock.of(state.simTimeSec))
    return view.copy(dateText = sign)
}

private fun sceneLight(
    body: BodyState,
    state: GameState
): SceneLight =
    if (Catalog.bodyDef(body.id).hasNights) {
        LunarLight((Nights.phaseSec(body, state) / Nights.CYCLE_SEC).toFloat())
    } else {
        DayLight(GameClock.of(state.simTimeSec).hour.toFloat())
    }

/** The ships that have just left this world and those that are about to land. Each keeps to one Launch Pad. */
internal fun shipsNear(
    body: BodyState,
    state: GameState
): List<ShipView> {
    val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }.map { it.index }
    return state.shuttles.mapIndexedNotNull { nth, shuttle ->
        val isLeaving = shuttle.source == body.id
        val sec = if (isLeaving) shuttle.totalSec - shuttle.remainingSec else shuttle.remainingSec
        if ((!isLeaving && shuttle.target != body.id) || sec > CargoFlight.SHOWN_SEC) return@mapIndexedNotNull null
        val number = shuttle.id.substringAfterLast('_').toIntOrNull() ?: nth
        val pad = if (pads.isEmpty()) null else pads[number % pads.size]
        ShipView(shuttle.id, shuttle.resource, shuttle.source, isLeaving, pad, sec.toFloat())
    }
}

/** On a world with nights it matters more how long the light lasts than what day it is on Earth. */
@Composable
private fun sunText(
    body: BodyState,
    state: GameState
): String {
    val minutes = ceil(Nights.changesInSec(body, state) / SECONDS_PER_MINUTE).toInt()
    return stringResource(if (Nights.isDark(body, state)) R.string.sunrise_in else R.string.sunset_in, minutes)
}

/** The minutes go by in tens, so that the sign doesn't flicker. */
@Composable
internal fun dateText(now: GameTime): String {
    val hour = now.hour.toInt()
    val minutes = ((now.hour - hour) * TENS_PER_HOUR).toInt() * TEN
    val half = GameClock.HOURS_PER_DAY.toInt() / 2
    val onDial = if (hour % half == 0) half else hour % half
    val time = stringResource(if (hour < half) R.string.time_morning else R.string.time_afternoon, onDial, minutes)
    return stringResource(R.string.day_and_time, now.day, time)
}

@Composable
internal fun sceneLabels(
    state: GameState,
    body: BodyState
): SceneLabels {
    val pads =
        body.pads.map { pad ->
            val type = pad.activeType
            val place = Districts.districtOf(body.id, pad.index)?.let { stringResource(districtNameRes(it)) }.orEmpty()
            if (type == null) {
                PadLabel(stringResource(R.string.pad_empty), place, stringResource(R.string.tooltip_empty_pad))
            } else {
                val title = stringResource(R.string.building_level, buildingName(pad), pad.level)
                PadLabel(title, place, stringResource(R.string.tooltip_building))
            }
        }
    val districts =
        Districts.forBody(body.id).associate { def ->
            val name = stringResource(districtNameRes(def.id))
            def.id to if (def.id in body.openDistricts) name else stringResource(R.string.district_closed_label, name)
        }
    val site =
        projectSite(state)?.takeIf { body.id == BodyId.EARTH }?.let {
            val name = stringResource(projectNameRes(it.project))
            stringResource(R.string.project_site, name, it.delivered, Projects.def(it.project).deliveries.size)
        }
    val siloTitle = stringResource(R.string.building_level, siloName(body.silo), body.silo.level)
    val siloRoom =
        stringResource(
            R.string.silo_capacity,
            NumberFormatter.format(CommonSilo.capacity(body.silo), state.settings.numberFormatMode)
        )
    val silo = PadLabel(siloTitle, siloRoom, stringResource(R.string.tooltip_building))
    return SceneLabels(pads, districts, silo, site)
}

/** The pictures that a world needs as it is now. */
@Composable
internal fun rememberPictures(body: BodyState): BuildingPictures =
    rememberBuildingPictures(body.id, body.pads.any { Modernization.isModern(it, body.id) })
