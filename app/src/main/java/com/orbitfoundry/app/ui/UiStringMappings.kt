package com.orbitfoundry.app.ui

import androidx.annotation.StringRes
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.StatusMessage
import com.orbitfoundry.sim.DisplaySize
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.LossWarning
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.SupplyKind
import com.orbitfoundry.sim.TemperatureUnit
import com.orbitfoundry.sim.ThemeId

private val districtTexts: Map<DistrictId, Pair<Int, Int>> =
    mapOf(
        DistrictId.EARTH_QUARRY to (R.string.district_quarry to R.string.district_quarry_desc),
        DistrictId.EARTH_FOUNDRY_ROW to (R.string.district_foundry_row to R.string.district_foundry_row_desc),
        DistrictId.EARTH_POWER_RIDGE to (R.string.district_power_ridge to R.string.district_power_ridge_desc),
        DistrictId.EARTH_SPACEPORT to (R.string.district_spaceport to R.string.district_spaceport_desc),
        DistrictId.MOON_MARE to (R.string.district_mare to R.string.district_mare_desc),
        DistrictId.MOON_WORKS to (R.string.district_works to R.string.district_works_desc),
        DistrictId.MOON_BRIGHT_RIDGE to (R.string.district_bright_ridge to R.string.district_bright_ridge_desc),
        DistrictId.MARS_DUNES to (R.string.district_dunes to R.string.district_dunes_desc),
        DistrictId.MARS_CANYON to (R.string.district_canyon to R.string.district_canyon_desc),
        DistrictId.MARS_WINDY_RIM to (R.string.district_windy_rim to R.string.district_windy_rim_desc),
        DistrictId.MARS_PORT to (R.string.district_port to R.string.district_port_desc),
        DistrictId.BELT_NEAR_ROCKS to (R.string.district_near_rocks to R.string.district_near_rocks_desc),
        DistrictId.BELT_WORKS to (R.string.district_anchor_yard to R.string.district_anchor_yard_desc),
        DistrictId.BELT_FAR_ROCKS to (R.string.district_far_rocks to R.string.district_far_rocks_desc),
        DistrictId.BELT_DOCK to (R.string.district_belt_dock to R.string.district_belt_dock_desc),
        DistrictId.EUROPA_ICE_FIELD to (R.string.district_ice_field to R.string.district_ice_field_desc),
        DistrictId.EUROPA_RIDGE to (R.string.district_ice_ridge to R.string.district_ice_ridge_desc),
        DistrictId.EUROPA_RIFT to (R.string.district_rock_rift to R.string.district_rock_rift_desc),
        DistrictId.EUROPA_HARBOR to (R.string.district_ice_harbor to R.string.district_ice_harbor_desc)
    )

@StringRes
fun districtNameRes(district: DistrictId): Int = districtTexts.getValue(district).first

@StringRes
fun districtDescRes(district: DistrictId): Int = districtTexts.getValue(district).second

@StringRes
fun resourceNameRes(resource: ResourceType): Int =
    when (resource) {
        ResourceType.ORE -> R.string.res_ore
        ResourceType.ALLOYS -> R.string.res_alloys
        ResourceType.COMPONENTS -> R.string.res_components
        ResourceType.HULLS -> R.string.res_hulls
        ResourceType.FUEL -> R.string.res_fuel
        ResourceType.HELIUM3 -> R.string.res_helium3
        ResourceType.SILICA -> R.string.res_silica
        ResourceType.TITANIUM -> R.string.res_titanium
        ResourceType.CRYO_ICE -> R.string.res_cryo_ice
    }

/** A map and not a when, because every world adds some. `TextsTest` checks that none is missing. */
private val moduleTexts: Map<ModuleType, Pair<Int, Int>> =
    mapOf(
        ModuleType.ORE_EXTRACTOR to (R.string.mod_ore_extractor to R.string.mod_ore_extractor_desc),
        ModuleType.ALLOY_SMELTER to (R.string.mod_alloy_smelter to R.string.mod_alloy_smelter_desc),
        ModuleType.COMPONENT_FAB to (R.string.mod_component_fab to R.string.mod_component_fab_desc),
        ModuleType.HULL_SHIPYARD to (R.string.mod_hull_shipyard to R.string.mod_hull_shipyard_desc),
        ModuleType.FUEL_REFINERY to (R.string.mod_fuel_refinery to R.string.mod_fuel_refinery_desc),
        ModuleType.SOLAR_ARRAY to (R.string.mod_solar_array to R.string.mod_solar_array_desc),
        ModuleType.RADIATOR_FIN to (R.string.mod_radiator_fin to R.string.mod_radiator_fin_desc),
        ModuleType.LAUNCH_PAD to (R.string.mod_launch_pad to R.string.mod_launch_pad_desc),
        ModuleType.HELIUM3_HARVESTER to (R.string.mod_helium3_harvester to R.string.mod_helium3_harvester_desc),
        ModuleType.BATTERY_BANK to (R.string.mod_battery_bank to R.string.mod_battery_bank_desc),
        ModuleType.FUSION_REACTOR to (R.string.mod_fusion_reactor to R.string.mod_fusion_reactor_desc),
        ModuleType.SILICA_SIFTER to (R.string.mod_silica_sifter to R.string.mod_silica_sifter_desc),
        ModuleType.WIND_TURBINE to (R.string.mod_wind_turbine to R.string.mod_wind_turbine_desc),
        ModuleType.ROBOT_HUB to (R.string.mod_robot_hub to R.string.mod_robot_hub_desc),
        ModuleType.TITANIUM_MINER to (R.string.mod_titanium_miner to R.string.mod_titanium_miner_desc),
        ModuleType.RECLAIMER to (R.string.mod_reclaimer to R.string.mod_reclaimer_desc),
        ModuleType.ICE_DRILL to (R.string.mod_ice_drill to R.string.mod_ice_drill_desc),
        ModuleType.SUPERCONDUCTOR to (R.string.mod_superconductor to R.string.mod_superconductor_desc)
    )

@StringRes
fun moduleNameRes(type: ModuleType): Int = moduleTexts.getValue(type).first

@StringRes
fun moduleDescRes(type: ModuleType): Int = moduleTexts.getValue(type).second

@StringRes
fun themeNameRes(themeId: ThemeId): Int =
    when (themeId) {
        ThemeId.DEEP_SPACE_INDIGO -> R.string.theme_indigo
        ThemeId.OLED_NEON -> R.string.theme_oled
        ThemeId.NASA_CERAMIC -> R.string.theme_ceramic
    }

@StringRes
fun formatNameRes(mode: NumberFormatMode): Int =
    when (mode) {
        NumberFormatMode.SHORT_SUFFIX -> R.string.format_short_suffix
        NumberFormatMode.SCIENTIFIC -> R.string.format_scientific
    }

@StringRes
fun unitNameRes(unit: TemperatureUnit): Int =
    when (unit) {
        TemperatureUnit.FAHRENHEIT -> R.string.unit_fahrenheit
        TemperatureUnit.CELSIUS -> R.string.unit_celsius
    }

@StringRes
fun displaySizeRes(size: DisplaySize): Int =
    when (size) {
        DisplaySize.SMALL -> R.string.size_small
        DisplaySize.MEDIUM -> R.string.size_medium
        DisplaySize.LARGE -> R.string.size_large
    }

@StringRes
fun lossWarningRes(warning: LossWarning): Int =
    when (warning) {
        LossWarning.ALWAYS -> R.string.loss_always
        LossWarning.TINY -> R.string.loss_tiny
        LossWarning.SMALL -> R.string.loss_small
        LossWarning.LARGE -> R.string.loss_large
        LossWarning.NEVER -> R.string.loss_never
    }

@StringRes
fun supplyKindRes(kind: SupplyKind): Int =
    when (kind) {
        SupplyKind.COMMON -> R.string.supply_common
        SupplyKind.LOADED -> R.string.supply_loaded
        SupplyKind.GOLDEN -> R.string.supply_golden
    }

private val statusMessages: Map<StatusMessage, Int> =
    mapOf(
        StatusMessage.SAVE_EXPORTED to R.string.msg_saved_exported,
        StatusMessage.SAVE_IMPORTED to R.string.msg_saved_imported,
        StatusMessage.IMPORT_FAILED to R.string.msg_import_failed,
        StatusMessage.EXPORT_FAILED to R.string.msg_export_failed,
        StatusMessage.RECOVERED_FROM_BACKUP to R.string.msg_recovered_backup,
        StatusMessage.CLOUD_SYNCED to R.string.msg_cloud_synced,
        StatusMessage.CLOUD_LOCAL_ONLY to R.string.msg_cloud_local_only,
        StatusMessage.CLOUD_SYNC_FAILED to R.string.msg_cloud_sync_failed,
        StatusMessage.SAVE_FAILED to R.string.msg_save_failed,
        StatusMessage.SAVE_UNREADABLE to R.string.msg_save_unreadable,
        StatusMessage.NOT_ENOUGH to R.string.msg_rejected_insufficient,
        StatusMessage.ACTION_REJECTED to R.string.msg_rejected_generic,
        StatusMessage.SUPPLY_CAPPED to R.string.msg_supply_capped,
        StatusMessage.LAUNCH_REACHED to R.string.msg_launch_reached,
        StatusMessage.LAUNCH_FELL_SHORT to R.string.msg_launch_short,
        StatusMessage.CODE_WORKED to R.string.msg_code_worked,
        StatusMessage.CODE_UNKNOWN to R.string.msg_code_unknown
    )

@StringRes
fun statusMessageRes(message: StatusMessage): Int = statusMessages.getValue(message)
