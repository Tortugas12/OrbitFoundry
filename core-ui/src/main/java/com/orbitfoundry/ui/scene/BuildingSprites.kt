package com.orbitfoundry.ui.scene

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The picture for each building. The refinery and shipyard borrow one until their own arrives (docs/art-list.md). */
object BuildingSprites {
    private val earth: Map<ModuleType, Int> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to R.drawable.bld_earth_ore_extractor,
            ModuleType.ALLOY_SMELTER to R.drawable.bld_earth_alloy_smelter,
            ModuleType.COMPONENT_FAB to R.drawable.bld_earth_component_fabricator,
            ModuleType.HULL_SHIPYARD to R.drawable.bld_earth_fusion_reactor,
            ModuleType.FUEL_REFINERY to R.drawable.bld_earth_cryo_sink,
            ModuleType.SOLAR_ARRAY to R.drawable.bld_earth_solar_array,
            ModuleType.RADIATOR_FIN to R.drawable.bld_earth_radiator_fin,
            ModuleType.CARGO_SILO to R.drawable.bld_earth_cargo_silo,
            ModuleType.LAUNCH_PAD to R.drawable.bld_earth_launch_pad
        )

    private val moon: Map<ModuleType, Int> =
        mapOf(
            ModuleType.ORE_EXTRACTOR to R.drawable.bld_moon_ore_extractor,
            ModuleType.ALLOY_SMELTER to R.drawable.bld_moon_alloy_smelter,
            ModuleType.COMPONENT_FAB to R.drawable.bld_moon_component_fabricator,
            ModuleType.HULL_SHIPYARD to R.drawable.bld_moon_fusion_reactor,
            ModuleType.FUEL_REFINERY to R.drawable.bld_moon_cryo_sink,
            ModuleType.SOLAR_ARRAY to R.drawable.bld_moon_solar_array,
            ModuleType.RADIATOR_FIN to R.drawable.bld_moon_radiator_fin,
            ModuleType.CARGO_SILO to R.drawable.bld_moon_cargo_silo,
            ModuleType.LAUNCH_PAD to R.drawable.bld_moon_launch_pad
        )

    fun resIdFor(
        bodyId: BodyId,
        type: ModuleType
    ): Int =
        when (bodyId) {
            BodyId.EARTH -> earth.getValue(type)
            BodyId.MOON -> moon.getValue(type)
        }

    fun load(
        context: Context,
        bodyId: BodyId
    ): Map<ModuleType, ImageBitmap> =
        ModuleType.entries.associateWith { ImageBitmap.imageResource(context.resources, resIdFor(bodyId, it)) }
}

/** Decodes the pictures off the main thread. Empty until they are ready. */
@Composable
fun rememberBuildingSprites(bodyId: BodyId): State<Map<ModuleType, ImageBitmap>> {
    val context = LocalContext.current
    return produceState(emptyMap(), context, bodyId) {
        value = withContext(Dispatchers.IO) { BuildingSprites.load(context, bodyId) }
    }
}
