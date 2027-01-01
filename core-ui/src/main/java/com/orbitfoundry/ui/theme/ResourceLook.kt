package com.orbitfoundry.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.R

private val copperOrange = Color(0xFFE07A3C)
private val steelBlue = Color(0xFF6E9BD1)
private val limeGreen = Color(0xFF8BD13F)
private val pearlWhite = Color(0xFFF1EDE4)
private val hotPink = Color(0xFFFF4FA3)
private val violet = Color(0xFFA06BFF)
private val paleGold = Color(0xFFE6CC7A)
private val crimson = Color(0xFFDC3B4B)
private val iceCyan = Color(0xFF3FE0EE)

/** The color of power, wherever it shows. */
val PowerYellow = Color(0xFFFFD23F)

/** The fixed color of the heat symbol. */
val HeatRed = Color(0xFFE53935)

/** The same in every theme and everywhere in the game, so that a glance is enough. The pictures differ in shape too. */
fun resourceColor(resource: ResourceType): Color =
    when (resource) {
        ResourceType.ORE -> copperOrange
        ResourceType.ALLOYS -> steelBlue
        ResourceType.COMPONENTS -> limeGreen
        ResourceType.HULLS -> pearlWhite
        ResourceType.FUEL -> hotPink
        ResourceType.HELIUM3 -> violet
        ResourceType.SILICA -> paleGold
        ResourceType.TITANIUM -> crimson
        ResourceType.CRYO_ICE -> iceCyan
    }

@DrawableRes
fun resourcePicture(resource: ResourceType): Int =
    when (resource) {
        ResourceType.ORE -> R.drawable.res_ore
        ResourceType.ALLOYS -> R.drawable.res_alloys
        ResourceType.COMPONENTS -> R.drawable.res_components
        ResourceType.HULLS -> R.drawable.res_hulls
        ResourceType.FUEL -> R.drawable.res_fuel
        ResourceType.HELIUM3 -> R.drawable.res_helium3
        ResourceType.SILICA -> R.drawable.res_silica
        ResourceType.TITANIUM -> R.drawable.res_titanium
        ResourceType.CRYO_ICE -> R.drawable.res_cryo_ice
    }
