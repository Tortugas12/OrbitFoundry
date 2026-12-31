package com.orbitfoundry.app.ui

import com.orbitfoundry.sim.DistrictId

object OrbitTestTags {
    const val TOP_HUD = "top_hud"
    const val OVERDRIVE_BTN = "overdrive_btn"
    const val SUPPLY_SHUTTLE = "supply_shuttle"
    const val SUPPLY_GAIN = "supply_gain"
    const val SETTINGS_BTN = "settings_btn"
    const val SCENE = "scene"
    const val GOAL_PILL = "goal_pill"
    const val OVERVIEW_BTN = "overview_btn"
    const val THERMOMETER = "thermometer"
    const val PAD_PANEL = "pad_panel"
    const val DISTRICT_PANEL = "district_panel"
    const val PANEL_CLOSE_BTN = "panel_close_btn"
    const val OPEN_DISTRICT_BTN = "open_district_btn"
    const val UPGRADE_BTN = "upgrade_btn"
    const val MOVE_BTN = "move_btn"
    const val MOVE_BANNER = "move_banner"
    const val SWAP_BTN = "swap_btn"
    const val DISMANTLE_BTN = "dismantle_btn"
    const val OVERLAY_BACKDROP = "overlay_backdrop"
    const val OVERLAY_CLOSE_BTN = "overlay_close_btn"
    const val SETTINGS_PANEL = "settings_panel"
    const val OFFLINE_SUMMARY_CARD = "offline_summary_card"
    const val CLOUD_CONFLICT_DIALOG = "cloud_conflict_dialog"
    const val SAVE_NOTICE_CARD = "save_notice_card"

    fun pad(index: Int): String = "pad_$index"

    fun district(id: DistrictId): String = "district_${id.name}"

    fun buildButton(moduleName: String): String = "build_$moduleName"

    fun themeButton(themeName: String): String = "theme_$themeName"

    fun unitButton(unitName: String): String = "unit_$unitName"

    fun sizeButton(sizeName: String): String = "size_$sizeName"

    fun formatButton(formatName: String): String = "format_$formatName"
}
