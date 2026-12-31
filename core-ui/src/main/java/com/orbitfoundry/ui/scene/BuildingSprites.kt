package com.orbitfoundry.ui.scene

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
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

/** The pictures that the buildings of one world are drawn with. Those raised with Helium-3 have [modern] ones. */
class BuildingPictures(
    private val own: Map<ModuleType, ImageBitmap> = emptyMap(),
    private val modern: Map<ModuleType, ImageBitmap> = own
) {
    fun of(
        type: ModuleType,
        isModern: Boolean
    ): ImageBitmap? = if (isModern) modern[type] ?: own[type] else own[type]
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
            ModuleType.FUSION_REACTOR to R.drawable.bld_moon_fusion_reactor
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
            ModuleType.FUSION_REACTOR to R.drawable.bld_moon_fusion_reactor
        )

    private fun picturesOf(bodyId: BodyId): Map<ModuleType, Int> =
        when (bodyId) {
            BodyId.EARTH -> earth
            BodyId.MOON -> moon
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

/** The pictures for one world. The modern ones are only loaded once something on Earth looks like that. */
@Composable
fun rememberBuildingPictures(
    bodyId: BodyId,
    hasModern: Boolean
): BuildingPictures {
    val own by rememberBuildingSprites(bodyId)
    if (bodyId == BodyId.MOON || !hasModern) return remember(own) { BuildingPictures(own) }
    val modern by rememberBuildingSprites(BodyId.MOON)
    return remember(own, modern) { BuildingPictures(own, modern) }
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
