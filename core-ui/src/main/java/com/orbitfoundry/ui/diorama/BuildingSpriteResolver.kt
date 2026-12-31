package com.orbitfoundry.ui.diorama

import android.content.Context
import com.orbitfoundry.sim.ModuleType

/**
 * Sprite-ready drawable lookup contract (`bld_<building>_t<1|2|3>`).
 * Returns 0 today so crisp procedural Canvas silhouettes render automatically;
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
}
