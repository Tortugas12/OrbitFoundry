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

@StringRes
fun districtNameRes(district: DistrictId): Int =
    when (district) {
        DistrictId.EARTH_QUARRY -> R.string.district_quarry
        DistrictId.EARTH_FOUNDRY_ROW -> R.string.district_foundry_row
        DistrictId.EARTH_POWER_RIDGE -> R.string.district_power_ridge
        DistrictId.EARTH_SPACEPORT -> R.string.district_spaceport
        DistrictId.MOON_MARE -> R.string.district_mare
        DistrictId.MOON_WORKS -> R.string.district_works
        DistrictId.MOON_BRIGHT_RIDGE -> R.string.district_bright_ridge
    }

@StringRes
fun districtDescRes(district: DistrictId): Int =
    when (district) {
        DistrictId.EARTH_QUARRY -> R.string.district_quarry_desc
        DistrictId.EARTH_FOUNDRY_ROW -> R.string.district_foundry_row_desc
        DistrictId.EARTH_POWER_RIDGE -> R.string.district_power_ridge_desc
        DistrictId.EARTH_SPACEPORT -> R.string.district_spaceport_desc
        DistrictId.MOON_MARE -> R.string.district_mare_desc
        DistrictId.MOON_WORKS -> R.string.district_works_desc
        DistrictId.MOON_BRIGHT_RIDGE -> R.string.district_bright_ridge_desc
    }

@StringRes
fun resourceNameRes(resource: ResourceType): Int =
    when (resource) {
        ResourceType.ORE -> R.string.res_ore
        ResourceType.ALLOYS -> R.string.res_alloys
        ResourceType.COMPONENTS -> R.string.res_components
        ResourceType.HULLS -> R.string.res_hulls
        ResourceType.FUEL -> R.string.res_fuel
        ResourceType.HELIUM3 -> R.string.res_helium3
    }

@StringRes
fun moduleNameRes(type: ModuleType): Int =
    when (type) {
        ModuleType.ORE_EXTRACTOR -> R.string.mod_ore_extractor
        ModuleType.ALLOY_SMELTER -> R.string.mod_alloy_smelter
        ModuleType.COMPONENT_FAB -> R.string.mod_component_fab
        ModuleType.HULL_SHIPYARD -> R.string.mod_hull_shipyard
        ModuleType.FUEL_REFINERY -> R.string.mod_fuel_refinery
        ModuleType.SOLAR_ARRAY -> R.string.mod_solar_array
        ModuleType.RADIATOR_FIN -> R.string.mod_radiator_fin
        ModuleType.LAUNCH_PAD -> R.string.mod_launch_pad
        ModuleType.HELIUM3_HARVESTER -> R.string.mod_helium3_harvester
        ModuleType.BATTERY_BANK -> R.string.mod_battery_bank
        ModuleType.FUSION_REACTOR -> R.string.mod_fusion_reactor
    }

@StringRes
fun moduleDescRes(type: ModuleType): Int =
    when (type) {
        ModuleType.ORE_EXTRACTOR -> R.string.mod_ore_extractor_desc
        ModuleType.ALLOY_SMELTER -> R.string.mod_alloy_smelter_desc
        ModuleType.COMPONENT_FAB -> R.string.mod_component_fab_desc
        ModuleType.HULL_SHIPYARD -> R.string.mod_hull_shipyard_desc
        ModuleType.FUEL_REFINERY -> R.string.mod_fuel_refinery_desc
        ModuleType.SOLAR_ARRAY -> R.string.mod_solar_array_desc
        ModuleType.RADIATOR_FIN -> R.string.mod_radiator_fin_desc
        ModuleType.LAUNCH_PAD -> R.string.mod_launch_pad_desc
        ModuleType.HELIUM3_HARVESTER -> R.string.mod_helium3_harvester_desc
        ModuleType.BATTERY_BANK -> R.string.mod_battery_bank_desc
        ModuleType.FUSION_REACTOR -> R.string.mod_fusion_reactor_desc
    }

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
