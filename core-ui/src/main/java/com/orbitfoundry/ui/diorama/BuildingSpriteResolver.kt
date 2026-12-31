package com.orbitfoundry.ui.diorama

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import com.orbitfoundry.sim.ModuleType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Sprite-ready drawable lookup contract (`bld_<building>_t<1|2|3>`).
 * No sprites ship today, so crisp procedural Canvas silhouettes render automatically;
 * dropping transparent PNG sprites into `res/drawable/` matching the canonical key
 * overrides the procedural fallback with zero layout or hitbox changes.
 */
object BuildingSpriteResolver {
    fun buildingKey(moduleType: ModuleType): String =
        when (moduleType) {
            ModuleType.ORE_EXTRACTOR,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.TITANIUM_MINER,
            ModuleType.CRYO_EXTRACTOR -> "extractor"
            ModuleType.ALLOY_SMELTER,
            ModuleType.SILICA_REFINERY,
            ModuleType.FUEL_REFINERY -> "smelter"
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD -> "fabricator"
            ModuleType.SOLAR_ARRAY -> "solar"
            ModuleType.FUSION_REACTOR -> "fusion"
            ModuleType.CARGO_SILO -> "silo"
            ModuleType.RADIATOR_FIN,
            ModuleType.CRYO_SINK -> "radiator"
            ModuleType.LAUNCH_PAD -> "launch_pad"
        }

    fun drawableKey(
        moduleType: ModuleType,
        tier: BuildingTier
    ): String = "bld_${buildingKey(moduleType)}_t${tier.tierNumber}"

    fun resolveDrawableResId(
        context: Context,
        moduleType: ModuleType,
        tier: BuildingTier
    ): Int {
        val key = drawableKey(moduleType, tier)
        return context.resources.getIdentifier(key, "drawable", context.packageName)
    }

    /** Every bundled building sprite by its [drawableKey]. Looks resources up and decodes them, so call it off main. */
    fun loadAll(context: Context): Map<String, ImageBitmap> {
        val sprites = mutableMapOf<String, ImageBitmap>()
        for (moduleType in ModuleType.entries) {
            for (tier in BuildingTier.entries) {
                val key = drawableKey(moduleType, tier)
                val resId = if (key in sprites) 0 else resolveDrawableResId(context, moduleType, tier)
                if (resId != 0) sprites[key] = ImageBitmap.imageResource(context.resources, resId)
            }
        }
        return sprites
    }
}

/** Empty until the sprites are loaded, and for good when none are bundled; the procedural art stands in for them. */
@Composable
fun rememberBuildingSprites(): State<Map<String, ImageBitmap>> {
    val context = LocalContext.current
    return produceState(emptyMap(), context) {
        value = withContext(Dispatchers.IO) { BuildingSpriteResolver.loadAll(context) }
    }
}
