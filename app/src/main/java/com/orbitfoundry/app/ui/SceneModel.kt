package com.orbitfoundry.app.ui

import androidx.annotation.StringRes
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
import com.orbitfoundry.sim.Deposits
import com.orbitfoundry.sim.DistrictBudget
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.DysonSphere
import com.orbitfoundry.sim.Evolutions
import com.orbitfoundry.sim.GameClock
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.GameTime
import com.orbitfoundry.sim.GoodsFlows
import com.orbitfoundry.sim.Ice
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
import com.orbitfoundry.sim.Weather
import com.orbitfoundry.ui.components.ThermometerReading
import com.orbitfoundry.ui.scene.BeltLight
import com.orbitfoundry.ui.scene.BuildingPictures
import com.orbitfoundry.ui.scene.BuildingView
import com.orbitfoundry.ui.scene.Camp
import com.orbitfoundry.ui.scene.CargoFlight
import com.orbitfoundry.ui.scene.DayLight
import com.orbitfoundry.ui.scene.DistrictView
import com.orbitfoundry.ui.scene.EuropaLight
import com.orbitfoundry.ui.scene.LunarLight
import com.orbitfoundry.ui.scene.MarsLight
import com.orbitfoundry.ui.scene.ProjectSite
import com.orbitfoundry.ui.scene.RockView
import com.orbitfoundry.ui.scene.SceneLight
import com.orbitfoundry.ui.scene.SceneView
import com.orbitfoundry.ui.scene.ShipView
import com.orbitfoundry.ui.scene.SignTemperature
import com.orbitfoundry.ui.scene.rememberBuildingPictures
import kotlin.math.ceil

private const val TEN = 10
private const val SECONDS_PER_MINUTE = 60.0
private const val TENS_PER_HOUR = 6
private const val GATHERING_SEC = 25.0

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
                        pictures.of(it, Modernization.lookOf(pad, body.id)),
                        activity[pad.index] ?: 0.0
                    )
                }
            },
        districts =
            Districts.forBody(body.id).map { def ->
                val district = budget.districts[def.id]
                val coldest = Ice.coldLimitNow(body, def.id, uiState.gameState)
                DistrictView(
                    id = def.id,
                    name = names.getValue(def.id),
                    isOpen = def.id in body.openDistricts,
                    status = districtStatus(district, coldest),
                    temperature =
                        district?.let {
                            val text = temperatures[def.id].orEmpty()
                            SignTemperature(text, ThermometerReading.of(body.id, it.temperature, coldest = coldest))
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
        site = projectSite(uiState.gameState, body.id),
        ships = shipsNear(body, uiState.gameState),
        camp = campOn(body.id, uiState.gameState),
        rocks = rocksOf(body, uiState.gameState)
    )
}

private fun rocksOf(
    body: BodyState,
    state: GameState
): Map<Int, RockView> =
    body.pads
        .filter { body.isPadOpen(it.index) }
        .mapNotNull { pad ->
            Deposits.rockAt(body, pad.index)?.let { rock ->
                val arrival = Deposits.arrival(body, state, pad.index)?.toFloat()
                pad.index to RockView(rock.left.toFloat(), Deposits.isMiner(pad.activeType), arrival)
            }
        }.toMap()

/** What the crew builds next to its lander. */
private val campProjects =
    mapOf(
        BodyId.MARS to ProjectId.WEATHER_MAST,
        BodyId.BELT to ProjectId.PROSPECTOR,
        BodyId.EUROPA to ProjectId.SUBMARINE
    )

private fun campOn(
    world: BodyId,
    state: GameState
): Camp? {
    val newest = newestWorld(state)
    // At home the lander stands where the projects do, once there is room and the crew has been anywhere.
    if (world == BodyId.EARTH) {
        return Camp(world).copy(newest = newest).takeIf {
            newest != world && projectSite(state)?.isInOrbit != false
        }
    }
    val project = campProjects[world]
    val progress = state.journey.projects[project]
    if (project == null || progress == null) return Camp(world, newest = newest)
    return Camp(world, project, progress.delivered.toFloat() / Projects.def(project).deliveries.size, newest)
}

/** The farthest world the crew has reached. Its rocket and its lander are the best there are. */
internal fun newestWorld(state: GameState): BodyId = state.bodies.values.filter { it.unlocked }.maxOf { it.id }

/**
 * The road into space comes first. A side project stands there while the road waits for an idea. Other worlds only show
 * their part of the Dyson Sphere this way, because what else is built there stands beside the lander.
 */
internal fun projectSite(
    state: GameState,
    world: BodyId = BodyId.EARTH
): ProjectSite? {
    val open =
        ProjectId.entries.filter {
            Projects.def(it).district.bodyId == world && state.journey.isKnown(it) && !state.journey.isDone(it)
        }
    val onRoad = Projects.current(state, world).takeIf { world == BodyId.EARTH }
    val shown = onRoad ?: open.firstOrNull { world == BodyId.EARTH || it in DysonSphere.parts } ?: return null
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
        look = Modernization.lookOf(body)
    )
}

private fun districtStatus(
    district: DistrictBudget?,
    coldest: Double?
): StatusHealth =
    when {
        district == null -> StatusHealth.BALANCED
        district.isHot -> StatusHealth.HEAT_SOFT_THROTTLED
        district.isCold && coldest != null -> StatusHealth.FROZEN
        else -> StatusHealth.BALANCED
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
        look = Modernization.lookOf(pad, body.id)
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
    val sign =
        when {
            Catalog.bodyDef(body.id).hasNights -> sunText(body, state)
            Weather.isStorm(body, state) -> stormText(R.string.storm_ends_in, body, state)
            Catalog.bodyDef(body.id).hasStorms && Weather.hasForecast(state) ->
                stormText(R.string.storm_in, body, state)
            else -> dateText(GameClock.of(state.simTimeSec))
        }
    return view.copy(dateText = sign)
}

internal fun sceneLight(
    body: BodyState,
    state: GameState
): SceneLight {
    val hour = GameClock.of(state.simTimeSec).hour.toFloat()
    return when (body.id) {
        BodyId.EARTH -> DayLight(hour)
        BodyId.MOON -> LunarLight((Nights.phaseSec(body, state) / Nights.CYCLE_SEC).toFloat())
        BodyId.MARS -> MarsLight(hour, haze = dustIn(body, state))
        BodyId.BELT -> BeltLight
        BodyId.EUROPA -> EuropaLight
    }
}

/** A storm gathers and settles again within a few seconds. */
private fun dustIn(
    body: BodyState,
    state: GameState
): Float {
    if (!Weather.isStorm(body, state)) return 0f
    val left = Weather.changesInSec(body, state)
    return (minOf(left, Weather.STORM_SEC - left) / GATHERING_SEC).coerceIn(0.0, 1.0).toFloat()
}

/** Parked/loading ships on Launch Pads, ships taking off, arriving outbound ships, and returning ships landing home. */
internal fun shipsNear(
    body: BodyState,
    state: GameState
): List<ShipView> {
    val pads = body.pads.filter { it.activeType == ModuleType.LAUNCH_PAD }.map { it.index }
    val awayPads = state.shuttles.filter { it.source == body.id }.mapNotNull { it.padIndex }.toSet()
    val flying =
        state.shuttles.mapIndexedNotNull { nth, shuttle ->
            val isLeaving = !shuttle.isReturning && shuttle.source == body.id
            val isReturningHome = shuttle.isReturning && shuttle.source == body.id
            val isArrivingDest = !shuttle.isReturning && shuttle.target == body.id
            if (!isLeaving && !isReturningHome && !isArrivingDest) return@mapIndexedNotNull null
            val sec = if (isLeaving) shuttle.totalSec - shuttle.remainingSec else shuttle.remainingSec
            if (sec > CargoFlight.SHOWN_SEC) return@mapIndexedNotNull null
            val number = shuttle.id.substringAfterLast('_').toIntOrNull() ?: nth
            val pad =
                when {
                    (isLeaving || isReturningHome) && shuttle.padIndex != null && shuttle.padIndex in pads ->
                        shuttle.padIndex
                    isArrivingDest -> pads.firstOrNull { it in awayPads } ?: pads.getOrNull(number % pads.size.coerceAtLeast(1))
                    else -> null
                }
            val cargo = if (shuttle.isReturning) null else shuttle.primaryResource
            ShipView(shuttle.id, cargo, shuttle.source, isLeaving, pad, sec.toFloat())
        }
    return dockedShips(body, state, pads, awayPads) + flying
}

private fun dockedShips(
    body: BodyState,
    state: GameState,
    pads: List<Int>,
    awayPads: Set<Int>
): List<ShipView> =
    pads.filter { it !in awayPads }.map { padIndex ->
        val shipment = com.orbitfoundry.sim.Shipping.shipmentAt(state, body.id, padIndex)
        val pad = body.pads[padIndex]
        val progress =
            if (shipment != null && !shipment.isCancelling && shipment.manifest.isNotEmpty()) {
                val fuelNeeded = com.orbitfoundry.sim.Shipping.fuelFor(body, pad)
                val totalTarget = (shipment.tripTargetTotal + fuelNeeded).coerceAtLeast(1.0)
                ((shipment.loadedTotal + shipment.fuelLoaded) / totalTarget).toFloat().coerceIn(0f, 1f)
            } else {
                null
            }
        val primary =
            shipment?.takeIf { !it.isCancelling }?.let { s ->
                (s.tripTarget.ifEmpty { s.manifest }).maxByOrNull { it.value }?.key
            }
        ShipView(
            id = "docked_${body.id.name}_$padIndex",
            cargo = primary,
            from = body.id,
            isLeaving = false,
            pad = padIndex,
            sec = 0f,
            isDocked = true,
            loadProgress = progress
        )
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

@Composable
private fun stormText(
    @StringRes text: Int,
    body: BodyState,
    state: GameState
): String = stringResource(text, ceil(Weather.changesInSec(body, state) / SECONDS_PER_MINUTE).toInt())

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
            val district =
                Districts.districtOf(
                    body.id,
                    pad.index
                )?.let { stringResource(districtNameRes(it)) }.orEmpty()
            val place =
                Deposits.rockAt(body, pad.index)?.let {
                    stringResource(R.string.rock_label, district, NumberFormatter.formatPercent(it.left))
                } ?: district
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
        projectSite(state, body.id)?.let {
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
    rememberBuildingPictures(body.pads.map { Modernization.lookOf(it, body.id) }.toSet() + body.id)
