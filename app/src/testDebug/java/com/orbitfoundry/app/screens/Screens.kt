package com.orbitfoundry.app.screens

import com.orbitfoundry.app.viewmodel.ActiveOverlay
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.OrbitViewModel

/** One screen to picture: the game it starts from, and what the player then opens. */
class Screen(
    val name: String,
    val code: String?,
    val open: (OrbitViewModel) -> Unit = {}
)

/** Add every new screen, panel and popup here, so that it is pictured and checked. */
val screens =
    listOf(
        Screen("01-new-game", code = null),
        Screen("02-earth", code = "EUROPA"),
        Screen("03-pad-panel", code = "EUROPA") { it.navigation.selectPad(1) },
        Screen("04-silo", code = "EUROPA") { it.navigation.selectSilo() },
        Screen("05-landing-pad", code = "EUROPA") { it.navigation.selectLandingPad() },
        Screen("06-solar-system", code = "EUROPA") { it.navigation.selectTab(GameTab.SOLAR_SYSTEM) },
        Screen("07-research", code = "EUROPA") { it.navigation.selectTab(GameTab.RESEARCH) },
        Screen("08-settings", code = "EUROPA") { it.openOverlay(ActiveOverlay.SETTINGS) },
        Screen("09-crew-log", code = "EUROPA") { it.openOverlay(ActiveOverlay.CREW_LOG) },
        Screen("10-dyson-station", code = "STATION") { it.navigation.travelToStation() },
        Screen("11-dyson-assembly", code = "SAIL")
    )

/** A window to draw in. [qualifiers] is an Android resource qualifier string. */
class Device(
    private val name: String,
    val qualifiers: String,
    val fontScale: Float = 1f
) {
    override fun toString(): String = name
}

val devices =
    listOf(
        Device("small-phone", "w320dp-h568dp-port-xhdpi"),
        Device("phone", "w411dp-h891dp-port-xhdpi"),
        Device("phone-large-text", "w411dp-h891dp-port-xhdpi", fontScale = 1.5f),
        Device("tablet", "w1280dp-h800dp-land-mdpi"),
        Device("desktop", "w1920dp-h1080dp-land-mdpi")
    )
