package com.orbitfoundry.sim

import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

@Serializable
enum class TemperatureUnit {
    FAHRENHEIT,
    CELSIUS
}

/**
 * Heat and cooling as a temperature. A district with nothing in it is as warm as its world, and one whose cooling is
 * used up exactly stands at the top of the target zone. Everything is worked out in °F and only shown in °C.
 */
object Temperature {
    /** From the temperature of the world to the top of the target zone. */
    const val ZONE_SPAN = 50.0
    private const val FREEZING_F = 32.0
    private const val F_PER_C = 1.8

    fun zoneTop(bodyId: BodyId): Double = Catalog.bodyDef(bodyId).baseTemperature + ZONE_SPAN

    fun of(
        bodyId: BodyId,
        heat: Double,
        cooling: Double
    ): Double {
        val load = if (cooling > 0.0) heat.coerceAtLeast(0.0) / cooling else 0.0
        return Catalog.bodyDef(bodyId).baseTemperature + ZONE_SPAN * load
    }

    /** The whole number that is shown for a temperature. A shown change is the difference of two of these. */
    fun degrees(
        fahrenheit: Double,
        unit: TemperatureUnit
    ): Long =
        when (unit) {
            TemperatureUnit.FAHRENHEIT -> fahrenheit.roundToLong()
            TemperatureUnit.CELSIUS -> ((fahrenheit - FREEZING_F) / F_PER_C).roundToLong()
        }
}
