package com.orbitfoundry.app.ui

import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DistrictId

object OrbitTestTags {
    const val TOP_HUD = "top_hud"
    const val POWER_METER = "power_meter"
    const val OVERDRIVE_BTN = "overdrive_btn"
    const val SUPPLY_SHUTTLE = "supply_shuttle"
    const val SUPPLY_GAIN = "supply_gain"
    const val SETTINGS_BTN = "settings_btn"
    const val SCENE = "scene"
    const val GOAL_PILL = "goal_pill"
    const val OVERVIEW_BTN = "overview_btn"
    const val DATE_SIGN = "date_sign"
    const val THERMOMETER = "thermometer"
    const val PLANET_POWER = "planet_power"
    const val SILO = "silo"
    const val SILO_PANEL = "silo_panel"
    const val SILO_EVEN_BTN = "silo_even_btn"
    const val SILO_CONFIRM_BTN = "silo_confirm_btn"
    const val SILO_CANCEL_BTN = "silo_cancel_btn"
    const val SILO_LOSS_CONFIRM_BTN = "silo_loss_confirm_btn"
    const val PAD_PANEL = "pad_panel"
    const val BUILDING_NOW = "building_now"
    const val DISTRICT_PANEL = "district_panel"
    const val BACK_BTN = "back_btn"
    const val PANEL_CLOSE_BTN = "panel_close_btn"
    const val OPEN_DISTRICT_BTN = "open_district_btn"
    const val UPGRADE_BTN = "upgrade_btn"
    const val MOVE_BTN = "move_btn"
    const val MOVE_BANNER = "move_banner"
    const val SWAP_BTN = "swap_btn"
    const val DISMANTLE_BTN = "dismantle_btn"
    const val DISMANTLE_REPORT = "dismantle_report"
    const val DISMANTLE_REFUND = "dismantle_refund"
    const val DISMANTLE_CONFIRM_BTN = "dismantle_confirm_btn"
    const val KEEP_BTN = "keep_btn"
    const val OVERLAY_BACKDROP = "overlay_backdrop"
    const val OVERLAY_CLOSE_BTN = "overlay_close_btn"
    const val SETTINGS_PANEL = "settings_panel"
    const val OFFLINE_SUMMARY_CARD = "offline_summary_card"
    const val CLOUD_CONFLICT_DIALOG = "cloud_conflict_dialog"
    const val SAVE_NOTICE_CARD = "save_notice_card"
    const val PROJECT_SITE = "project_site"
    const val SKY_CARD = "sky_card"

    fun skyTarget(name: String): String = "sky_$name"

    const val RESEARCH_SCREEN = "research_screen"
    const val SOLAR_SYSTEM_SCREEN = "solar_system_screen"
    const val CREW_MESSAGE = "crew_message"
    const val CREW_LOG = "crew_log"
    const val CREW_LOG_BTN = "crew_log_btn"
    const val CREW_SWITCH = "crew_switch"
    const val BATTERY_CHIP = "battery_chip"
    const val SHIPPING_BTN = "shipping_btn"
    const val SHIPPING_PANEL = "shipping_panel"
    const val CONVERT_BTN = "convert_btn"
    const val VOYAGE = "voyage"
    const val SPHERE_FILM = "sphere_film"
    const val TO_BE_CONTINUED = "to_be_continued"
    const val FINALE_BTN = "finale_btn"
    const val CODE_FIELD = "code_field"
    const val CODE_BTN = "code_btn"
    const val VOYAGE_SKIP_BTN = "voyage_skip_btn"
    const val ARRIVAL_BTN = "arrival_btn"
    const val DISTRICT_OVERDRIVE_BTN = "district_overdrive_btn"

    const val ROCK_NOTE = "rock_note"
    const val PLANET_POPUP = "planet_popup"
    const val PLANET_VIEW_BTN = "planet_view_btn"
    const val PLANET_TRAVEL_BTN = "planet_travel_btn"
    const val PLANET_SEND_BTN = "planet_send_btn"
    const val MISSIONS_BTN = "missions_btn"
    const val MISSIONS_DIALOG = "missions_dialog"
    const val MISSION_CANCEL_BTN = "mission_cancel_btn"
    const val SHIPMENT_DIALOG = "shipment_dialog"
    const val SHIPMENT_SAVE_BTN = "shipment_save_btn"
    const val SHIPMENT_PAUSE_BTN = "shipment_pause_btn"
    const val SHIPMENT_LAUNCH_NOW_BTN = "shipment_launch_now_btn"
    const val SHIPMENT_CLEAR_BTN = "shipment_clear_btn"
    const val DYSON_STATION_SCREEN = "dyson_station_screen"
    const val DYSON_IGNITE_BTN = "dyson_ignite_btn"
    const val DYSON_DEPLOY_BTN = "dyson_deploy_btn"
    const val DYSON_REPLAY_BTN = "dyson_replay_btn"

    fun tab(tab: GameTab): String = "tab_${tab.name}"

    fun travelButton(world: BodyId): String = "travel_${world.name}"

    fun shipmentResource(resourceName: String): String = "shipment_res_$resourceName"

    fun deliverButton(projectName: String): String = "deliver_$projectName"

    fun launchButton(projectName: String): String = "launch_$projectName"

    fun evolutionButton(
        tierName: String,
        optionName: String
    ): String = "evolution_${tierName}_$optionName"

    fun pad(index: Int): String = "pad_$index"

    fun district(id: DistrictId): String = "district_${id.name}"

    fun stockChip(resourceName: String): String = "stock_$resourceName"

    fun spaceSlider(resourceName: String): String = "space_$resourceName"

    fun buildButton(moduleName: String): String = "build_$moduleName"

    /** One of the choices in the settings. */
    fun settingButton(option: Enum<*>): String = "setting_${option.declaringJavaClass.simpleName}_${option.name}"

    fun spaceLock(resourceName: String): String = "lock_$resourceName"
}
