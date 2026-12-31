package com.orbitfoundry.app.ui

import androidx.annotation.StringRes
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.StatusMessage
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DysonMilestone
import com.orbitfoundry.sim.FtlBlueprintPerkId
import com.orbitfoundry.sim.FtueStep
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.sim.RetroUpgradeId
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.sim.TechChoiceId
import com.orbitfoundry.sim.TechPairId
import com.orbitfoundry.sim.ThemeId

@StringRes
fun bodyNameRes(bodyId: BodyId): Int =
    when (bodyId) {
        BodyId.EARTH -> R.string.body_earth
        BodyId.MOON -> R.string.body_moon
        BodyId.MARS -> R.string.body_mars
        BodyId.ASTEROID_BELT -> R.string.body_asteroid_belt
        BodyId.EUROPA -> R.string.body_europa
    }

@StringRes
fun bodyDescRes(bodyId: BodyId): Int =
    when (bodyId) {
        BodyId.EARTH -> R.string.body_earth_desc
        BodyId.MOON -> R.string.body_moon_desc
        BodyId.MARS -> R.string.body_mars_desc
        BodyId.ASTEROID_BELT -> R.string.body_belt_desc
        BodyId.EUROPA -> R.string.body_europa_desc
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
        ResourceType.SILICA -> R.string.res_silica
        ResourceType.TITANIUM -> R.string.res_titanium
        ResourceType.CRYO_ICE -> R.string.res_cryo_ice
    }

private val moduleNameMap: Map<ModuleType, Int> =
    mapOf(
        ModuleType.SOLAR_ARRAY to R.string.mod_solar_array,
        ModuleType.FUSION_REACTOR to R.string.mod_fusion_reactor,
        ModuleType.RADIATOR_FIN to R.string.mod_radiator_fin,
        ModuleType.CRYO_SINK to R.string.mod_cryo_sink,
        ModuleType.ORE_EXTRACTOR to R.string.mod_ore_extractor,
        ModuleType.ALLOY_SMELTER to R.string.mod_alloy_smelter,
        ModuleType.COMPONENT_FAB to R.string.mod_component_fab,
        ModuleType.HULL_SHIPYARD to R.string.mod_hull_shipyard,
        ModuleType.FUEL_REFINERY to R.string.mod_fuel_refinery,
        ModuleType.HELIUM3_HARVESTER to R.string.mod_helium3_harvester,
        ModuleType.SILICA_REFINERY to R.string.mod_silica_refinery,
        ModuleType.TITANIUM_MINER to R.string.mod_titanium_miner,
        ModuleType.CRYO_EXTRACTOR to R.string.mod_cryo_extractor,
        ModuleType.CARGO_SILO to R.string.mod_cargo_silo,
        ModuleType.LAUNCH_PAD to R.string.mod_launch_pad
    )

@StringRes
fun moduleNameRes(type: ModuleType): Int = moduleNameMap.getValue(type)

private val moduleShortNameMap: Map<ModuleType, Int> =
    mapOf(
        ModuleType.SOLAR_ARRAY to R.string.mod_short_solar_array,
        ModuleType.FUSION_REACTOR to R.string.mod_short_fusion_reactor,
        ModuleType.RADIATOR_FIN to R.string.mod_short_radiator_fin,
        ModuleType.CRYO_SINK to R.string.mod_short_cryo_sink,
        ModuleType.ORE_EXTRACTOR to R.string.mod_short_ore_extractor,
        ModuleType.ALLOY_SMELTER to R.string.mod_short_alloy_smelter,
        ModuleType.COMPONENT_FAB to R.string.mod_short_component_fab,
        ModuleType.HULL_SHIPYARD to R.string.mod_short_hull_shipyard,
        ModuleType.FUEL_REFINERY to R.string.mod_short_fuel_refinery,
        ModuleType.HELIUM3_HARVESTER to R.string.mod_short_helium3_harvester,
        ModuleType.SILICA_REFINERY to R.string.mod_short_silica_refinery,
        ModuleType.TITANIUM_MINER to R.string.mod_short_titanium_miner,
        ModuleType.CRYO_EXTRACTOR to R.string.mod_short_cryo_extractor,
        ModuleType.CARGO_SILO to R.string.mod_short_cargo_silo,
        ModuleType.LAUNCH_PAD to R.string.mod_short_launch_pad
    )

@StringRes
fun moduleShortNameRes(type: ModuleType): Int = moduleShortNameMap.getValue(type)

@StringRes
fun statusNameRes(status: StatusHealth): Int =
    when (status) {
        StatusHealth.BALANCED -> R.string.status_balanced
        StatusHealth.POWER_SOFT_THROTTLED -> R.string.status_power_throttled
        StatusHealth.HEAT_SOFT_THROTTLED -> R.string.status_heat_throttled
        StatusHealth.BOTH_THROTTLED -> R.string.status_both_throttled
        StatusHealth.HOLDING_CARGO -> R.string.status_holding_cargo
    }

@StringRes
fun milestoneNameRes(milestone: DysonMilestone): Int =
    when (milestone) {
        DysonMilestone.FIRST_LIGHT -> R.string.milestone_first_light
        DysonMilestone.POWER_BEAMS -> R.string.milestone_power_beams
        DysonMilestone.HALF_SHELL -> R.string.milestone_half_shell
        DysonMilestone.STELLAR_FURNACE -> R.string.milestone_stellar_furnace
    }

@StringRes
fun milestoneDescRes(milestone: DysonMilestone): Int =
    when (milestone) {
        DysonMilestone.FIRST_LIGHT -> R.string.milestone_first_light_desc
        DysonMilestone.POWER_BEAMS -> R.string.milestone_power_beams_desc
        DysonMilestone.HALF_SHELL -> R.string.milestone_half_shell_desc
        DysonMilestone.STELLAR_FURNACE -> R.string.milestone_stellar_furnace_desc
    }

@StringRes
fun retroUpgradeNameRes(id: RetroUpgradeId): Int =
    when (id) {
        RetroUpgradeId.COMPACT_FUSION -> R.string.retro_compact_fusion
        RetroUpgradeId.MASS_ASSISTED_LAUNCHES -> R.string.retro_mass_assisted_launches
        RetroUpgradeId.HIGH_OUTPUT_SOLAR_GLASS -> R.string.retro_high_output_solar_glass
        RetroUpgradeId.SHORT_HOP_MASS_DRIVERS -> R.string.retro_short_hop_mass_drivers
        RetroUpgradeId.EXPANDED_RING_FRAMES -> R.string.retro_expanded_ring_frames
        RetroUpgradeId.HEAVY_FREIGHTERS -> R.string.retro_heavy_freighters
        RetroUpgradeId.SUPERCOOLED_RADIATORS -> R.string.retro_supercooled_radiators
    }

@StringRes
fun retroUpgradeDescRes(id: RetroUpgradeId): Int =
    when (id) {
        RetroUpgradeId.COMPACT_FUSION -> R.string.retro_compact_fusion_desc
        RetroUpgradeId.MASS_ASSISTED_LAUNCHES -> R.string.retro_mass_assisted_launches_desc
        RetroUpgradeId.HIGH_OUTPUT_SOLAR_GLASS -> R.string.retro_high_output_solar_glass_desc
        RetroUpgradeId.SHORT_HOP_MASS_DRIVERS -> R.string.retro_short_hop_mass_drivers_desc
        RetroUpgradeId.EXPANDED_RING_FRAMES -> R.string.retro_expanded_ring_frames_desc
        RetroUpgradeId.HEAVY_FREIGHTERS -> R.string.retro_heavy_freighters_desc
        RetroUpgradeId.SUPERCOOLED_RADIATORS -> R.string.retro_supercooled_radiators_desc
    }

@StringRes
fun ftlPerkNameRes(id: FtlBlueprintPerkId): Int =
    when (id) {
        FtlBlueprintPerkId.ORBITAL_HEAD_START -> R.string.perk_orbital_head_start
        FtlBlueprintPerkId.EXPRESS_TRANSIT -> R.string.perk_express_transit
        FtlBlueprintPerkId.ZERO_WASTE_REFINERIES -> R.string.perk_zero_waste_refineries
        FtlBlueprintPerkId.SOLAR_SYNERGY -> R.string.perk_solar_synergy
        FtlBlueprintPerkId.MULTIPLICATIVE_RELIC_SCALING -> R.string.perk_multiplicative_relic_scaling
    }

@StringRes
fun ftlPerkDescRes(id: FtlBlueprintPerkId): Int =
    when (id) {
        FtlBlueprintPerkId.ORBITAL_HEAD_START -> R.string.perk_orbital_head_start_desc
        FtlBlueprintPerkId.EXPRESS_TRANSIT -> R.string.perk_express_transit_desc
        FtlBlueprintPerkId.ZERO_WASTE_REFINERIES -> R.string.perk_zero_waste_refineries_desc
        FtlBlueprintPerkId.SOLAR_SYNERGY -> R.string.perk_solar_synergy_desc
        FtlBlueprintPerkId.MULTIPLICATIVE_RELIC_SCALING -> R.string.perk_multiplicative_relic_scaling_desc
    }

@StringRes
fun techPairRes(pairId: TechPairId): Int =
    when (pairId) {
        TechPairId.ENERGY_DOCTRINE -> R.string.tech_pair_energy
        TechPairId.EXPANSION_DOCTRINE -> R.string.tech_pair_expansion
    }

@StringRes
fun techNameRes(tech: TechChoiceId): Int =
    when (tech) {
        TechChoiceId.SOLAR_SUPERCONDUCTORS -> R.string.tech_solar_superconductors
        TechChoiceId.MAGNETIC_CONFINEMENT -> R.string.tech_magnetic_confinement
        TechChoiceId.MASS_DRIVER_NETWORK -> R.string.tech_mass_driver
        TechChoiceId.ORBITAL_NANOFAB -> R.string.tech_orbital_nanofab
    }

@StringRes
fun techDescRes(tech: TechChoiceId): Int =
    when (tech) {
        TechChoiceId.SOLAR_SUPERCONDUCTORS -> R.string.tech_solar_superconductors_desc
        TechChoiceId.MAGNETIC_CONFINEMENT -> R.string.tech_magnetic_confinement_desc
        TechChoiceId.MASS_DRIVER_NETWORK -> R.string.tech_mass_driver_desc
        TechChoiceId.ORBITAL_NANOFAB -> R.string.tech_orbital_nanofab_desc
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
fun ftueHintRes(step: FtueStep): Int? =
    when (step) {
        FtueStep.BUILD_ORE_EXTRACTOR -> R.string.ftue_build_ore
        FtueStep.BUILD_ALLOY_SMELTER -> R.string.ftue_build_alloy
        FtueStep.EXPAND_PRODUCTION -> R.string.ftue_expand
        FtueStep.ZOOM_OUT_SOLAR_SYSTEM -> R.string.ftue_zoom_out
        FtueStep.COMPLETE -> null
    }

@StringRes
fun statusMessageRes(message: StatusMessage.Simple): Int =
    when (message) {
        StatusMessage.SavedExported -> R.string.msg_saved_exported
        StatusMessage.SavedImported -> R.string.msg_saved_imported
        StatusMessage.ImportFailed -> R.string.msg_import_failed
        StatusMessage.ExportFailed -> R.string.msg_export_failed
        StatusMessage.RecoveredFromBackup -> R.string.msg_recovered_backup
        StatusMessage.CloudSynced -> R.string.msg_cloud_synced
        StatusMessage.CloudLocalOnly -> R.string.msg_cloud_local_only
        StatusMessage.CloudSyncFailed -> R.string.msg_cloud_sync_failed
        StatusMessage.SaveFailed -> R.string.msg_save_failed
        StatusMessage.SaveUnreadable -> R.string.msg_save_unreadable
        StatusMessage.InsufficientResources -> R.string.msg_rejected_insufficient
        StatusMessage.ActionRejected -> R.string.msg_rejected_generic
        StatusMessage.BoostCapped -> R.string.msg_boost_capped
    }
