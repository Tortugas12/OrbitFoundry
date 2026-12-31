package com.orbitfoundry.ui.diorama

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

/**
 * Resolves Art Pack v1 planet horizon backdrops (`bg_<planet>_horizon`) and transparent
 * building sprites (`bld_<planet>_<building>`) with a safe fallback to `bld_earth_<building>`
 * and then procedural vector Canvas silhouettes when no bitmap is available.
 */
object BuildingSpriteResolver {
    private val backdropResIds: Map<BodyId, Int> =
        mapOf(
            BodyId.EARTH to R.drawable.bg_earth_horizon,
            BodyId.MOON to R.drawable.bg_moon_horizon,
            BodyId.MARS to R.drawable.bg_mars_horizon,
            BodyId.ASTEROID_BELT to R.drawable.bg_belt_horizon,
            BodyId.EUROPA to R.drawable.bg_europa_horizon
        )

    private val spriteResIds: Map<String, Int> =
        mapOf(
            "bld_earth_ore_extractor" to R.drawable.bld_earth_ore_extractor,
            "bld_earth_alloy_smelter" to R.drawable.bld_earth_alloy_smelter,
            "bld_earth_component_fabricator" to R.drawable.bld_earth_component_fabricator,
            "bld_earth_solar_array" to R.drawable.bld_earth_solar_array,
            "bld_earth_launch_pad" to R.drawable.bld_earth_launch_pad,
            "bld_earth_fusion_reactor" to R.drawable.bld_earth_fusion_reactor,
            "bld_earth_radiator_fin" to R.drawable.bld_earth_radiator_fin,
            "bld_earth_cryo_sink" to R.drawable.bld_earth_cryo_sink,
            "bld_earth_cargo_silo" to R.drawable.bld_earth_cargo_silo,
            "bld_moon_ore_extractor" to R.drawable.bld_moon_ore_extractor,
            "bld_moon_alloy_smelter" to R.drawable.bld_moon_alloy_smelter,
            "bld_moon_component_fabricator" to R.drawable.bld_moon_component_fabricator,
            "bld_moon_solar_array" to R.drawable.bld_moon_solar_array,
            "bld_moon_launch_pad" to R.drawable.bld_moon_launch_pad,
            "bld_moon_fusion_reactor" to R.drawable.bld_moon_fusion_reactor,
            "bld_moon_radiator_fin" to R.drawable.bld_moon_radiator_fin,
            "bld_moon_cryo_sink" to R.drawable.bld_moon_cryo_sink,
            "bld_moon_cargo_silo" to R.drawable.bld_moon_cargo_silo,
            "bld_mars_ore_extractor" to R.drawable.bld_mars_ore_extractor,
            "bld_mars_alloy_smelter" to R.drawable.bld_mars_alloy_smelter,
            "bld_mars_component_fabricator" to R.drawable.bld_mars_component_fabricator,
            "bld_mars_solar_array" to R.drawable.bld_mars_solar_array,
            "bld_mars_launch_pad" to R.drawable.bld_mars_launch_pad,
            "bld_mars_fusion_reactor" to R.drawable.bld_mars_fusion_reactor,
            "bld_mars_radiator_fin" to R.drawable.bld_mars_radiator_fin,
            "bld_mars_cryo_sink" to R.drawable.bld_mars_cryo_sink,
            "bld_mars_cargo_silo" to R.drawable.bld_mars_cargo_silo,
            "bld_belt_ore_extractor" to R.drawable.bld_belt_ore_extractor,
            "bld_belt_alloy_smelter" to R.drawable.bld_belt_alloy_smelter,
            "bld_belt_component_fabricator" to R.drawable.bld_belt_component_fabricator,
            "bld_belt_solar_array" to R.drawable.bld_belt_solar_array,
            "bld_belt_launch_pad" to R.drawable.bld_belt_launch_pad,
            "bld_belt_fusion_reactor" to R.drawable.bld_belt_fusion_reactor,
            "bld_belt_radiator_fin" to R.drawable.bld_belt_radiator_fin,
            "bld_belt_cryo_sink" to R.drawable.bld_belt_cryo_sink,
            "bld_belt_cargo_silo" to R.drawable.bld_belt_cargo_silo,
            "bld_europa_ore_extractor" to R.drawable.bld_europa_ore_extractor,
            "bld_europa_alloy_smelter" to R.drawable.bld_europa_alloy_smelter,
            "bld_europa_component_fabricator" to R.drawable.bld_europa_component_fabricator,
            "bld_europa_solar_array" to R.drawable.bld_europa_solar_array,
            "bld_europa_launch_pad" to R.drawable.bld_europa_launch_pad,
            "bld_europa_fusion_reactor" to R.drawable.bld_europa_fusion_reactor,
            "bld_europa_radiator_fin" to R.drawable.bld_europa_radiator_fin,
            "bld_europa_cryo_sink" to R.drawable.bld_europa_cryo_sink,
            "bld_europa_cargo_silo" to R.drawable.bld_europa_cargo_silo
        )

    fun planetKey(bodyId: BodyId): String =
        when (bodyId) {
            BodyId.EARTH -> "earth"
            BodyId.MOON -> "moon"
            BodyId.MARS -> "mars"
            BodyId.ASTEROID_BELT -> "belt"
            BodyId.EUROPA -> "europa"
        }

    fun backdropKey(bodyId: BodyId): String = "bg_${planetKey(bodyId)}_horizon"

    fun backdropResId(bodyId: BodyId): Int = backdropResIds[bodyId] ?: 0

    fun spriteBuildingKey(moduleType: ModuleType): String =
        when (moduleType) {
            ModuleType.ORE_EXTRACTOR,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.TITANIUM_MINER,
            ModuleType.CRYO_EXTRACTOR -> "ore_extractor"
            ModuleType.ALLOY_SMELTER,
            ModuleType.SILICA_REFINERY,
            ModuleType.FUEL_REFINERY -> "alloy_smelter"
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD -> "component_fabricator"
            ModuleType.SOLAR_ARRAY -> "solar_array"
            ModuleType.FUSION_REACTOR -> "fusion_reactor"
            ModuleType.CARGO_SILO -> "cargo_silo"
            ModuleType.RADIATOR_FIN -> "radiator_fin"
            ModuleType.CRYO_SINK -> "cryo_sink"
            ModuleType.LAUNCH_PAD -> "launch_pad"
        }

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
        bodyId: BodyId,
        moduleType: ModuleType
    ): String = "bld_${planetKey(bodyId)}_${spriteBuildingKey(moduleType)}"

    fun fallbackDrawableKey(moduleType: ModuleType): String =
        "bld_${planetKey(BodyId.EARTH)}_${spriteBuildingKey(moduleType)}"

    fun drawableKey(
        moduleType: ModuleType,
        tier: BuildingTier
    ): String = "bld_${buildingKey(moduleType)}_t${tier.tierNumber}"

    fun resolveDrawableResId(
        bodyId: BodyId,
        moduleType: ModuleType
    ): Int =
        spriteResIds[drawableKey(bodyId, moduleType)]
            ?: spriteResIds[fallbackDrawableKey(moduleType)]
            ?: 0

    fun resolveSprite(
        sprites: Map<String, ImageBitmap>,
        bodyId: BodyId,
        moduleType: ModuleType
    ): ImageBitmap? =
        sprites[drawableKey(bodyId, moduleType)]
            ?: sprites[fallbackDrawableKey(moduleType)]

    /** Decodes the planet horizon backdrop off the main thread. */
    fun loadBackdrop(
        context: Context,
        bodyId: BodyId
    ): ImageBitmap? {
        val resId = backdropResId(bodyId)
        if (resId == 0) return null
        return ImageBitmap.imageResource(context.resources, resId)
    }

    /** Decodes the building sprites for [bodyId] (with Earth fallback) off the main thread. */
    fun loadForBody(
        context: Context,
        bodyId: BodyId
    ): Map<String, ImageBitmap> {
        val sprites = mutableMapOf<String, ImageBitmap>()
        for (moduleType in ModuleType.entries) {
            val primaryKey = drawableKey(bodyId, moduleType)
            val fallbackKey = fallbackDrawableKey(moduleType)
            val (key, resId) =
                when {
                    spriteResIds[primaryKey] != null -> primaryKey to spriteResIds.getValue(primaryKey)
                    spriteResIds[fallbackKey] != null -> fallbackKey to spriteResIds.getValue(fallbackKey)
                    else -> "" to 0
                }
            if (resId != 0 && key !in sprites) {
                sprites[key] = ImageBitmap.imageResource(context.resources, resId)
            }
        }
        return sprites
    }
}

/** Loads the planet horizon backdrop off the main thread; procedural art renders until ready. */
@Composable
fun rememberPlanetBackdrop(bodyId: BodyId): State<ImageBitmap?> {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, context, bodyId) {
        value = withContext(Dispatchers.IO) { BuildingSpriteResolver.loadBackdrop(context, bodyId) }
    }
}

/** Loads planet-tuned building sprites off the main thread; procedural silhouettes stand in until ready. */
@Composable
fun rememberBuildingSprites(bodyId: BodyId): State<Map<String, ImageBitmap>> {
    val context = LocalContext.current
    return produceState(emptyMap(), context, bodyId) {
        value = withContext(Dispatchers.IO) { BuildingSpriteResolver.loadForBody(context, bodyId) }
    }
}
