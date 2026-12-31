package com.orbitfoundry.app.ui

object OrbitTestTags {
    const val TOP_HUD = "top_hud"
    const val FTUE_BANNER = "ftue_banner"
    const val BOTTOM_DOCK = "bottom_dock"
    const val ZOOM_TOGGLE_BTN = "zoom_toggle_btn"
    const val OVERDRIVE_BTN = "overdrive_btn"
    const val NAV_BUILD_BTN = "nav_build_btn"
    const val NAV_ROUTES_BTN = "nav_routes_btn"
    const val NAV_TECH_BTN = "nav_tech_btn"
    const val NAV_SOLAR_MAP_BTN = "nav_solar_map_btn"
    const val NAV_DYSON_BTN = "nav_dyson_btn"
    const val NAV_SETTINGS_BTN = "nav_settings_btn"
    const val PLANET_RING_VIEW = "planet_ring_view"
    const val PLANET_RING_CANVAS = "planet_ring_canvas"
    const val SOLAR_SYSTEM_CANVAS = "solar_system_canvas"
    const val NAV_RAIL = "nav_rail"
    const val BOOST_BTN = "boost_btn"
    const val OVERLAY_BACKDROP = "overlay_backdrop"
    const val SOLAR_SYSTEM_VIEW = "solar_system_view"
    const val INSPECTOR_PANEL = "inspector_panel"
    const val SETTINGS_PANEL = "settings_panel"
    const val DYSON_MILESTONES = "dyson_milestones"
    const val MOVE_BTN = "move_btn"
    const val MOVE_BANNER = "move_banner"
    const val RING_HINT = "ring_hint"
    const val STORM_FORECAST = "storm_forecast"
    const val DISMANTLE_BTN = "dismantle_btn"
    const val OVERLAY_CLOSE_BTN = "overlay_close_btn"
    const val OFFLINE_SUMMARY_CARD = "offline_summary_card"
    const val CLOUD_CONFLICT_DIALOG = "cloud_conflict_dialog"
    const val BREAKTHROUGH_LIST = "breakthrough_list"
    const val FTL_PERK_PICKER_DIALOG = "ftl_perk_picker_dialog"
    const val RETRO_CUE_CHIP = "retro_cue_chip"

    fun slotChip(index: Int): String = "slot_chip_$index"

    fun buildButton(moduleName: String): String = "build_$moduleName"

    fun linkPreview(moduleName: String): String = "link_preview_$moduleName"

    fun bodyChip(bodyName: String): String = "body_chip_$bodyName"

    fun themeButton(themeName: String): String = "theme_$themeName"

    fun formatButton(formatName: String): String = "format_$formatName"
}
