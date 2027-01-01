package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ModuleType
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

private const val PEAK = 4f
private const val FULL_TURN = (2.0 * PI).toFloat()
private val moonDust = Color(0xFFDDE2EC)
private val marsDust = Color(0xFFE09A66)
private val beltDust = Color(0xFFB4ABA3)
private val iceDust = Color(0xFFD8F3FF)

/** A light on a picture: where it is and how far it reaches, in shares of the picture's sides. */
private class Light(
    val x: Float,
    val y: Float,
    val reach: Float,
    val color: Color = coolLight
)

private val amberLight = Color(0xFFFFB347)
private val silicaLight = Color(0xFFFFE39A)
private val heliumLight = Color(0xFFC77DFF)
private val fuelLight = Color(0xFFFF8FC0)
private val titaniumLight = Color(0xFFFF5A4F)

private const val GRAIN = 0.011f

private val beacon = Light(0.50f, 0.13f, 0.13f)
private val moonLights: Map<ModuleType, List<Light>> =
    mapOf(
        ModuleType.ORE_EXTRACTOR to listOf(Light(0.49f, 0.29f, 0.22f)),
        ModuleType.ALLOY_SMELTER to listOf(Light(0.50f, 0.13f, 0.16f), Light(0.50f, 0.46f, 0.20f)),
        ModuleType.COMPONENT_FAB to listOf(Light(0.41f, 0.45f, 0.20f)),
        ModuleType.HULL_SHIPYARD to
            listOf(
                Light(0.41f, 0.32f, 0.08f),
                Light(0.585f, 0.33f, 0.08f),
                Light(0.425f, 0.455f, 0.08f),
                Light(0.58f, 0.445f, 0.08f),
                Light(0.425f, 0.593f, 0.08f),
                Light(0.573f, 0.598f, 0.08f)
            ),
        ModuleType.FUEL_REFINERY to
            listOf(Light(0.50f, 0.11f, 0.13f), Light(0.344f, 0.675f, 0.08f), Light(0.656f, 0.675f, 0.08f)),
        ModuleType.HELIUM3_HARVESTER to listOf(Light(0.67f, 0.275f, 0.20f, heliumLight)),
        ModuleType.BATTERY_BANK to
            listOf(
                Light(0.198f, 0.465f, 0.09f),
                Light(0.323f, 0.55f, 0.09f),
                Light(0.45f, 0.61f, 0.09f),
                Light(0.55f, 0.61f, 0.09f),
                Light(0.676f, 0.55f, 0.09f),
                Light(0.80f, 0.465f, 0.09f)
            ),
        ModuleType.FUSION_REACTOR to listOf(Light(0.50f, 0.42f, 0.26f), Light(0.50f, 0.68f, 0.14f)),
        ModuleType.SOLAR_ARRAY to listOf(Light(0.50f, 0.15f, 0.12f)),
        ModuleType.RADIATOR_FIN to listOf(Light(0.47f, 0.58f, 0.18f)),
        ModuleType.LAUNCH_PAD to
            listOf(
                Light(0.438f, 0.294f, 0.07f),
                Light(0.562f, 0.294f, 0.07f),
                Light(0.438f, 0.437f, 0.07f),
                Light(0.562f, 0.437f, 0.07f),
                Light(0.50f, 0.745f, 0.17f)
            )
    )

/** The lamps of Mars are warmer than those of the other worlds. */
private val marsLights: Map<ModuleType, List<Light>> =
    mapOf(
        ModuleType.ORE_EXTRACTOR to
            listOf(
                Light(0.310f, 0.700f, 0.09f),
                Light(0.690f, 0.625f, 0.07f),
                Light(0.280f, 0.615f, 0.07f)
            ),
        ModuleType.ALLOY_SMELTER to
            listOf(
                Light(0.570f, 0.600f, 0.17f),
                Light(0.650f, 0.735f, 0.14f),
                Light(0.675f, 0.515f, 0.08f),
                Light(0.335f, 0.555f, 0.08f)
            ),
        ModuleType.COMPONENT_FAB to
            listOf(
                Light(0.225f, 0.575f, 0.09f),
                Light(0.335f, 0.620f, 0.09f),
                Light(0.665f, 0.620f, 0.09f),
                Light(0.765f, 0.570f, 0.09f)
            ),
        ModuleType.FUSION_REACTOR to
            listOf(
                Light(0.500f, 0.540f, 0.20f),
                Light(0.425f, 0.690f, 0.12f),
                Light(0.575f, 0.690f, 0.12f),
                Light(0.265f, 0.510f, 0.09f),
                Light(0.735f, 0.510f, 0.09f)
            ),
        ModuleType.SOLAR_ARRAY to
            listOf(
                Light(0.487f, 0.367f, 0.10f),
                Light(0.310f, 0.705f, 0.07f),
                Light(0.690f, 0.705f, 0.07f)
            ),
        ModuleType.RADIATOR_FIN to
            listOf(
                Light(0.390f, 0.265f, 0.09f),
                Light(0.610f, 0.265f, 0.09f),
                Light(0.312f, 0.700f, 0.09f),
                Light(0.690f, 0.700f, 0.09f)
            ),
        ModuleType.LAUNCH_PAD to
            listOf(
                Light(0.426f, 0.342f, 0.07f),
                Light(0.579f, 0.342f, 0.07f),
                Light(0.309f, 0.715f, 0.09f),
                Light(0.695f, 0.715f, 0.09f),
                Light(0.449f, 0.829f, 0.07f),
                Light(0.554f, 0.829f, 0.07f)
            ),
        ModuleType.HELIUM3_HARVESTER to
            listOf(
                Light(0.733f, 0.382f, 0.20f, heliumLight),
                Light(0.284f, 0.568f, 0.07f),
                Light(0.468f, 0.660f, 0.07f)
            ),
        ModuleType.SILICA_SIFTER to
            listOf(Light(0.692f, 0.76f, 0.17f, silicaLight), Light(0.586f, 0.539f, 0.09f, silicaLight)),
        ModuleType.WIND_TURBINE to
            listOf(Light(0.502f, 0.166f, 0.14f), Light(0.502f, 0.297f, 0.09f), Light(0.502f, 0.458f, 0.09f)),
        ModuleType.FUEL_REFINERY to
            listOf(Light(0.699f, 0.103f, 0.12f), Light(0.348f, 0.641f, 0.09f), Light(0.522f, 0.542f, 0.09f)),
        ModuleType.BATTERY_BANK to
            listOf(
                Light(0.270f, 0.284f, 0.09f),
                Light(0.398f, 0.213f, 0.09f),
                Light(0.525f, 0.145f, 0.09f),
                Light(0.538f, 0.636f, 0.09f),
                Light(0.664f, 0.571f, 0.09f),
                Light(0.787f, 0.505f, 0.09f)
            ),
        ModuleType.HULL_SHIPYARD to
            listOf(
                Light(0.411f, 0.476f, 0.09f),
                Light(0.596f, 0.491f, 0.09f),
                Light(0.230f, 0.324f, 0.08f),
                Light(0.777f, 0.324f, 0.08f)
            ),
        ModuleType.ROBOT_HUB to
            listOf(
                Light(0.389f, 0.644f, 0.17f),
                Light(0.370f, 0.502f, 0.09f),
                Light(0.746f, 0.681f, 0.09f),
                Light(0.714f, 0.563f, 0.09f)
            )
    ).mapValues { (_, lights) -> lights.map { it.inAmber() } }

private fun Light.inAmber() = Light(x, y, reach, if (color == coolLight) amberLight else color)

private val beltLights: Map<ModuleType, List<Light>> =
    mapOf(
        ModuleType.LAUNCH_PAD to
            listOf(
                Light(0.422f, 0.353f, 0.10f),
                Light(0.578f, 0.353f, 0.10f),
                Light(0.308f, 0.693f, 0.09f),
                Light(0.69f, 0.693f, 0.09f)
            ),
        ModuleType.ORE_EXTRACTOR to
            listOf(
                Light(0.730f, 0.630f, 0.08f),
                Light(0.650f, 0.610f, 0.08f),
                Light(0.375f, 0.610f, 0.08f)
            ),
        ModuleType.ALLOY_SMELTER to
            listOf(
                Light(0.295f, 0.563f, 0.20f, amberLight),
                Light(0.510f, 0.525f, 0.09f),
                Light(0.740f, 0.460f, 0.09f)
            ),
        ModuleType.COMPONENT_FAB to
            listOf(
                Light(0.500f, 0.310f, 0.11f),
                Light(0.500f, 0.525f, 0.11f),
                Light(0.500f, 0.770f, 0.11f),
                Light(0.660f, 0.310f, 0.08f)
            ),
        ModuleType.HULL_SHIPYARD to
            listOf(
                Light(0.225f, 0.320f, 0.09f),
                Light(0.775f, 0.320f, 0.09f),
                Light(0.410f, 0.475f, 0.09f),
                Light(0.595f, 0.495f, 0.09f)
            ),
        ModuleType.FUEL_REFINERY to
            listOf(
                Light(0.563f, 0.110f, 0.12f),
                Light(0.463f, 0.725f, 0.09f),
                Light(0.258f, 0.525f, 0.08f)
            ),
        ModuleType.SOLAR_ARRAY to
            listOf(
                Light(0.495f, 0.760f, 0.09f),
                Light(0.363f, 0.750f, 0.08f),
                Light(0.625f, 0.725f, 0.08f)
            ),
        ModuleType.RADIATOR_FIN to
            listOf(
                Light(0.225f, 0.238f, 0.10f),
                Light(0.762f, 0.225f, 0.10f),
                Light(0.225f, 0.550f, 0.10f),
                Light(0.762f, 0.550f, 0.10f),
                Light(0.500f, 0.575f, 0.08f)
            ),
        ModuleType.HELIUM3_HARVESTER to
            listOf(
                Light(0.488f, 0.375f, 0.13f, heliumLight),
                Light(0.688f, 0.463f, 0.13f, heliumLight),
                Light(0.225f, 0.325f, 0.08f, amberLight),
                Light(0.780f, 0.325f, 0.08f, amberLight)
            ),
        ModuleType.BATTERY_BANK to
            listOf(
                Light(0.580f, 0.510f, 0.22f),
                Light(0.630f, 0.380f, 0.14f),
                Light(0.540f, 0.620f, 0.14f)
            ),
        ModuleType.FUSION_REACTOR to
            listOf(
                Light(0.500f, 0.463f, 0.22f),
                Light(0.500f, 0.655f, 0.14f),
                Light(0.500f, 0.250f, 0.10f)
            ),
        ModuleType.SILICA_SIFTER to
            listOf(
                Light(0.500f, 0.338f, 0.11f, silicaLight),
                Light(0.500f, 0.600f, 0.10f, silicaLight),
                Light(0.350f, 0.775f, 0.12f, silicaLight)
            ),
        ModuleType.WIND_TURBINE to
            listOf(
                Light(0.520f, 0.475f, 0.08f),
                Light(0.680f, 0.400f, 0.09f),
                Light(0.425f, 0.480f, 0.10f)
            ),
        ModuleType.ROBOT_HUB to
            listOf(
                Light(0.500f, 0.230f, 0.11f),
                Light(0.500f, 0.410f, 0.11f),
                Light(0.370f, 0.575f, 0.09f),
                Light(0.640f, 0.575f, 0.09f)
            ),
        ModuleType.TITANIUM_MINER to
            listOf(
                Light(0.240f, 0.410f, 0.17f, titaniumLight),
                Light(0.390f, 0.690f, 0.12f, titaniumLight),
                Light(0.695f, 0.588f, 0.08f)
            ),
        ModuleType.RECLAIMER to
            listOf(
                Light(0.313f, 0.410f, 0.12f),
                Light(0.500f, 0.540f, 0.13f),
                Light(0.700f, 0.410f, 0.12f),
                Light(0.230f, 0.325f, 0.08f),
                Light(0.788f, 0.325f, 0.08f)
            )
    )

private val europaLights: Map<ModuleType, List<Light>> =
    mapOf(
        ModuleType.ALLOY_SMELTER to
            listOf(
                Light(0.5f, 0.46f, 0.19f, amberLight),
                Light(0.5f, 0.65f, 0.1f, amberLight)
            ),
        ModuleType.BATTERY_BANK to
            listOf(
                Light(0.5f, 0.5f, 0.15f),
                Light(0.4f, 0.725f, 0.07f),
                Light(0.6f, 0.725f, 0.07f),
                Light(0.27f, 0.62f, 0.07f),
                Light(0.73f, 0.62f, 0.07f)
            ),
        ModuleType.COMPONENT_FAB to
            listOf(
                Light(0.32f, 0.5f, 0.1f),
                Light(0.5f, 0.58f, 0.12f),
                Light(0.68f, 0.5f, 0.1f)
            ),
        ModuleType.FUEL_REFINERY to
            listOf(
                Light(0.29f, 0.53f, 0.12f, fuelLight),
                Light(0.5f, 0.4f, 0.12f, fuelLight),
                Light(0.71f, 0.53f, 0.12f, fuelLight)
            ),
        ModuleType.FUSION_REACTOR to
            listOf(
                Light(0.5f, 0.42f, 0.2f),
                Light(0.5f, 0.58f, 0.14f)
            ),
        ModuleType.HELIUM3_HARVESTER to
            listOf(
                Light(0.5f, 0.545f, 0.16f, heliumLight)
            ),
        ModuleType.HULL_SHIPYARD to
            listOf(
                Light(0.4f, 0.42f, 0.09f),
                Light(0.6f, 0.45f, 0.09f)
            ),
        ModuleType.ICE_DRILL to
            listOf(
                Light(0.5f, 0.65f, 0.17f),
                Light(0.74f, 0.52f, 0.11f)
            ),
        ModuleType.LAUNCH_PAD to
            listOf(
                Light(0.44f, 0.3f, 0.06f),
                Light(0.56f, 0.3f, 0.06f),
                Light(0.33f, 0.7f, 0.07f),
                Light(0.67f, 0.7f, 0.07f)
            ),
        ModuleType.ORE_EXTRACTOR to
            listOf(
                Light(0.5f, 0.45f, 0.1f),
                Light(0.5f, 0.57f, 0.11f),
                Light(0.5f, 0.69f, 0.12f)
            ),
        ModuleType.RADIATOR_FIN to
            listOf(
                Light(0.565f, 0.51f, 0.13f),
                Light(0.67f, 0.77f, 0.08f)
            ),
        ModuleType.RECLAIMER to
            listOf(
                Light(0.5f, 0.35f, 0.16f)
            ),
        ModuleType.ROBOT_HUB to
            listOf(
                Light(0.38f, 0.37f, 0.07f),
                Light(0.36f, 0.54f, 0.07f),
                Light(0.655f, 0.545f, 0.07f),
                Light(0.55f, 0.745f, 0.06f)
            ),
        ModuleType.SILICA_SIFTER to
            listOf(
                Light(0.5f, 0.33f, 0.12f, silicaLight),
                Light(0.5f, 0.66f, 0.12f, silicaLight)
            ),
        ModuleType.SOLAR_ARRAY to
            listOf(
                Light(0.4f, 0.21f, 0.09f),
                Light(0.6f, 0.4f, 0.13f)
            ),
        ModuleType.SUPERCONDUCTOR to
            listOf(
                Light(0.5f, 0.2f, 0.12f),
                Light(0.5f, 0.34f, 0.15f),
                Light(0.5f, 0.58f, 0.13f)
            ),
        ModuleType.TITANIUM_MINER to
            listOf(
                Light(0.64f, 0.37f, 0.11f, titaniumLight),
                Light(0.18f, 0.69f, 0.07f),
                Light(0.37f, 0.79f, 0.07f)
            ),
        ModuleType.WIND_TURBINE to
            listOf(
                Light(0.5f, 0.17f, 0.1f),
                Light(0.48f, 0.47f, 0.06f)
            )
    )

/** A machine that a world doesn't have of its own comes from the next one that has it. */
private fun lightsOf(building: BuildingView): List<Light> {
    val own =
        when (building.look) {
            BodyId.EARTH, BodyId.MOON -> moonLights
            BodyId.MARS -> marsLights
            BodyId.BELT -> beltLights
            BodyId.EUROPA -> europaLights
        }
    val type = building.type
    return own[type] ?: marsLights[type] ?: beltLights[type] ?: europaLights[type] ?: listOf(beacon)
}

/** Where a machine throws up dust, by the world it looks like. */
private val dustyFeet: Map<Pair<BodyId, ModuleType>, Offset> =
    mapOf(
        (BodyId.MOON to ModuleType.ORE_EXTRACTOR) to Offset(0.49f, 0.80f),
        (BodyId.MOON to ModuleType.HELIUM3_HARVESTER) to Offset(0.27f, 0.80f),
        (BodyId.MARS to ModuleType.ORE_EXTRACTOR) to Offset(0.50f, 0.70f),
        (BodyId.MARS to ModuleType.HELIUM3_HARVESTER) to Offset(0.195f, 0.518f),
        (BodyId.BELT to ModuleType.ORE_EXTRACTOR) to Offset(0.50f, 0.50f),
        (BodyId.BELT to ModuleType.TITANIUM_MINER) to Offset(0.28f, 0.42f),
        (BodyId.EUROPA to ModuleType.ORE_EXTRACTOR) to Offset(0.50f, 0.69f),
        (BodyId.EUROPA to ModuleType.ICE_DRILL) to Offset(0.50f, 0.60f)
    )

private fun dustOn(look: BodyId): Color =
    when (look) {
        BodyId.EARTH, BodyId.MOON -> moonDust
        BodyId.MARS -> marsDust
        BodyId.BELT -> beltDust
        BodyId.EUROPA -> iceDust
    }

/** Without air there is no smoke, so the machines on newer worlds show with their lights that they work. */
internal fun DrawScope.drawLitWork(
    building: BuildingView,
    moment: WorkMoment,
    frame: Rect
) {
    val type = building.type
    if (type == null || moment.pace < SLOWEST_SHOWN) return
    for (light in lightsOf(building)) {
        drawBeat(frame.spot(light.x, light.y), frame, moment, light)
    }
    val foot = dustyFeet[building.look to type] ?: return
    drawThrownDust(frame.spot(foot.x, foot.y), frame, moment, dustOn(building.look))
}

private fun DrawScope.drawBeat(
    center: Offset,
    frame: Rect,
    moment: WorkMoment,
    light: Light
) {
    val beatsPerSec = 0.55f
    val beat = 0.5f + 0.5f * sin(moment.time * beatsPerSec * FULL_TURN)
    val alpha = (0.12f + 0.38f * beat) * moment.pace
    drawGlow(center, frame.width * light.reach, light.color, alpha)
}

/** Nothing slows the grains down, so each of them flies in a clean, high arc. */
private fun DrawScope.drawThrownDust(
    foot: Offset,
    frame: Rect,
    moment: WorkMoment,
    color: Color
) {
    val grains = 9
    for (nth in 0 until grains) {
        val turn = moment.time * 0.40f + nth.toFloat() / grains
        val progress = turn % 1f
        val seed = floor(turn) * 11f + nth
        val away = (noise(seed) - 0.5f) * 0.66f
        val height = 0.16f + 0.16f * noise(seed + 3f)
        val arc = PEAK * progress * (1f - progress)
        val spot = foot + Offset(away * progress * frame.width, -height * arc * frame.height)
        val alpha = 0.75f * moment.pace * (1f - progress * progress)
        drawCircle(color.copy(alpha = alpha), frame.width * GRAIN, spot)
    }
}
