package com.orbitfoundry.ui.scene

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/** The pictures that the buildings of one world are drawn with, by the world they look like. */
class BuildingPictures(private val sets: Map<BodyId, Map<ModuleType, ImageBitmap>> = emptyMap()) {
    /** Until the wanted look is ready, another one stands in for it. */
    fun of(
        type: ModuleType,
        look: BodyId
    ): ImageBitmap? = sets[look]?.get(type) ?: sets.values.firstNotNullOfOrNull { it[type] }
}

/** The picture for each building. */
object BuildingSprites {
    private val earth: Map<ModuleType, Int> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to R.drawable.bld_earth_ore_extractor,
            ModuleType.ALLOY_SMELTER to R.drawable.bld_earth_alloy_smelter,
            ModuleType.COMPONENT_FAB to R.drawable.bld_earth_component_fabricator,
            ModuleType.HULL_SHIPYARD to R.drawable.bld_earth_hull_shipyard,
            ModuleType.FUEL_REFINERY to R.drawable.bld_earth_fuel_refinery,
            ModuleType.SOLAR_ARRAY to R.drawable.bld_earth_solar_array,
            ModuleType.RADIATOR_FIN to R.drawable.bld_earth_radiator_fin,
            ModuleType.LAUNCH_PAD to R.drawable.bld_earth_launch_pad,
            ModuleType.FUSION_REACTOR to R.drawable.bld_moon_fusion_reactor,
            ModuleType.WIND_TURBINE to R.drawable.bld_mars_wind_turbine,
            ModuleType.ROBOT_HUB to R.drawable.bld_mars_robot_hub,
            ModuleType.RECLAIMER to R.drawable.bld_belt_reclaimer,
            ModuleType.SUPERCONDUCTOR to R.drawable.bld_europa_superconductor
        )

    private val moon: Map<ModuleType, Int> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to R.drawable.bld_moon_ore_extractor,
            ModuleType.ALLOY_SMELTER to R.drawable.bld_moon_alloy_smelter,
            ModuleType.COMPONENT_FAB to R.drawable.bld_moon_component_fabricator,
            ModuleType.HULL_SHIPYARD to R.drawable.bld_moon_hull_shipyard,
            ModuleType.FUEL_REFINERY to R.drawable.bld_moon_fuel_refinery,
            ModuleType.SOLAR_ARRAY to R.drawable.bld_moon_solar_array,
            ModuleType.RADIATOR_FIN to R.drawable.bld_moon_radiator_fin,
            ModuleType.LAUNCH_PAD to R.drawable.bld_moon_launch_pad,
            ModuleType.HELIUM3_HARVESTER to R.drawable.bld_moon_helium3_harvester,
            ModuleType.BATTERY_BANK to R.drawable.bld_moon_battery_bank,
            ModuleType.FUSION_REACTOR to R.drawable.bld_moon_fusion_reactor,
            ModuleType.WIND_TURBINE to R.drawable.bld_mars_wind_turbine,
            ModuleType.ROBOT_HUB to R.drawable.bld_mars_robot_hub,
            ModuleType.RECLAIMER to R.drawable.bld_belt_reclaimer,
            ModuleType.SUPERCONDUCTOR to R.drawable.bld_europa_superconductor
        )

    private val mars: Map<ModuleType, Int> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to R.drawable.bld_mars_ore_extractor,
            ModuleType.ALLOY_SMELTER to R.drawable.bld_mars_alloy_smelter,
            ModuleType.COMPONENT_FAB to R.drawable.bld_mars_component_fabricator,
            ModuleType.HULL_SHIPYARD to R.drawable.bld_mars_hull_shipyard,
            ModuleType.FUEL_REFINERY to R.drawable.bld_mars_fuel_refinery,
            ModuleType.SOLAR_ARRAY to R.drawable.bld_mars_solar_array,
            ModuleType.RADIATOR_FIN to R.drawable.bld_mars_radiator_fin,
            ModuleType.LAUNCH_PAD to R.drawable.bld_mars_launch_pad,
            ModuleType.HELIUM3_HARVESTER to R.drawable.bld_mars_helium3_harvester,
            ModuleType.BATTERY_BANK to R.drawable.bld_mars_battery_bank,
            ModuleType.FUSION_REACTOR to R.drawable.bld_mars_fusion_reactor,
            ModuleType.SILICA_SIFTER to R.drawable.bld_mars_silica_sifter,
            ModuleType.WIND_TURBINE to R.drawable.bld_mars_wind_turbine,
            ModuleType.ROBOT_HUB to R.drawable.bld_mars_robot_hub,
            ModuleType.RECLAIMER to R.drawable.bld_belt_reclaimer,
            ModuleType.SUPERCONDUCTOR to R.drawable.bld_europa_superconductor
        )

    private val belt: Map<ModuleType, Int> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to R.drawable.bld_belt_ore_extractor,
            ModuleType.ALLOY_SMELTER to R.drawable.bld_belt_alloy_smelter,
            ModuleType.COMPONENT_FAB to R.drawable.bld_belt_component_fabricator,
            ModuleType.HULL_SHIPYARD to R.drawable.bld_belt_hull_shipyard,
            ModuleType.FUEL_REFINERY to R.drawable.bld_belt_fuel_refinery,
            ModuleType.SOLAR_ARRAY to R.drawable.bld_belt_solar_array,
            ModuleType.RADIATOR_FIN to R.drawable.bld_belt_radiator_fin,
            ModuleType.HELIUM3_HARVESTER to R.drawable.bld_belt_helium3_harvester,
            ModuleType.BATTERY_BANK to R.drawable.bld_belt_battery_bank,
            ModuleType.FUSION_REACTOR to R.drawable.bld_belt_fusion_reactor,
            ModuleType.SILICA_SIFTER to R.drawable.bld_belt_silica_sifter,
            ModuleType.WIND_TURBINE to R.drawable.bld_belt_wind_turbine,
            ModuleType.ROBOT_HUB to R.drawable.bld_belt_robot_hub,
            ModuleType.TITANIUM_MINER to R.drawable.bld_belt_titanium_miner,
            ModuleType.RECLAIMER to R.drawable.bld_belt_reclaimer,
            ModuleType.SUPERCONDUCTOR to R.drawable.bld_europa_superconductor,
            ModuleType.LAUNCH_PAD to R.drawable.bld_belt_launch_pad
        )

    private val europa: Map<ModuleType, Int> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to R.drawable.bld_europa_ore_extractor,
            ModuleType.ALLOY_SMELTER to R.drawable.bld_europa_alloy_smelter,
            ModuleType.COMPONENT_FAB to R.drawable.bld_europa_component_fabricator,
            ModuleType.HULL_SHIPYARD to R.drawable.bld_europa_hull_shipyard,
            ModuleType.FUEL_REFINERY to R.drawable.bld_europa_fuel_refinery,
            ModuleType.SOLAR_ARRAY to R.drawable.bld_europa_solar_array,
            ModuleType.RADIATOR_FIN to R.drawable.bld_europa_radiator_fin,
            ModuleType.LAUNCH_PAD to R.drawable.bld_europa_launch_pad,
            ModuleType.HELIUM3_HARVESTER to R.drawable.bld_europa_helium3_harvester,
            ModuleType.BATTERY_BANK to R.drawable.bld_europa_battery_bank,
            ModuleType.FUSION_REACTOR to R.drawable.bld_europa_fusion_reactor,
            ModuleType.SILICA_SIFTER to R.drawable.bld_europa_silica_sifter,
            ModuleType.WIND_TURBINE to R.drawable.bld_europa_wind_turbine,
            ModuleType.ROBOT_HUB to R.drawable.bld_europa_robot_hub,
            ModuleType.TITANIUM_MINER to R.drawable.bld_europa_titanium_miner,
            ModuleType.RECLAIMER to R.drawable.bld_europa_reclaimer,
            ModuleType.ICE_DRILL to R.drawable.bld_europa_ice_drill,
            ModuleType.SUPERCONDUCTOR to R.drawable.bld_europa_superconductor
        )

    private fun picturesOf(bodyId: BodyId): Map<ModuleType, Int> =
        when (bodyId) {
            BodyId.EARTH -> earth
            BodyId.MOON -> moon
            BodyId.MARS -> mars
            BodyId.BELT -> belt
            BodyId.EUROPA -> europa
        }

    fun resIdFor(
        bodyId: BodyId,
        type: ModuleType
    ): Int = picturesOf(bodyId).getValue(type)

    fun load(
        context: Context,
        bodyId: BodyId
    ): Map<ModuleType, ImageBitmap> =
        picturesOf(bodyId).let { ids ->
            val decoded = ids.values.toSet().associateWith { ImageBitmap.imageResource(context.resources, it) }
            ids.mapValues { decoded.getValue(it.value) }
        }

    /** Kept while something still shows them, so that a world seen a moment ago is there at once. */
    internal val decoded = mutableMapOf<BodyId, WeakReference<Map<ModuleType, ImageBitmap>>>()
}

/** The pictures of every world in [looks]. Others are only loaded once something looks like them. */
@Composable
fun rememberBuildingPictures(looks: Set<BodyId>): BuildingPictures {
    val sets = looks.sorted().associateWith { look -> rememberBuildingSprites(look).value }
    return remember(sets) { BuildingPictures(sets) }
}

/** Decodes the pictures off the main thread. Empty until they are ready. */
@Composable
private fun rememberBuildingSprites(bodyId: BodyId): State<Map<ModuleType, ImageBitmap>> {
    val context = LocalContext.current
    // Another world starts anew instead of borrowing the pictures of the one before.
    return key(bodyId) {
        produceState(BuildingSprites.decoded[bodyId]?.get().orEmpty(), context) {
            val pictures = BuildingSprites.decoded[bodyId]?.get()
            value = pictures ?: withContext(Dispatchers.IO) { BuildingSprites.load(context, bodyId) }
            BuildingSprites.decoded[bodyId] = WeakReference(value)
        }
    }
}
