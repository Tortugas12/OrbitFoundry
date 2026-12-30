package com.orbitfoundry.sim

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

object NumberFormatter {
    private val suffixes = listOf("", "K", "M", "B", "T", "Qa", "Qi", "Sx", "Sp", "Oc", "No", "Dc")
    private const val THOUSAND = 1000.0
    private const val TEN = 10.0
    private const val HUNDRED = 100.0
    private const val SECONDS_PER_MIN = 60L
    private const val SECONDS_PER_HOUR = 3600L

    fun format(
        value: Double,
        mode: NumberFormatMode = NumberFormatMode.SHORT_SUFFIX
    ): String {
        if (value.isNaN()) return "0"
        if (value.isInfinite()) return if (value > 0.0) "∞" else "-∞"
        val sign = if (value < 0.0) "-" else ""
        val magnitude = abs(value)
        if (magnitude == 0.0) return "0"
        return when (mode) {
            NumberFormatMode.SHORT_SUFFIX -> sign + formatShortSuffix(magnitude)
            NumberFormatMode.SCIENTIFIC -> sign + formatScientific(magnitude)
        }
    }

    fun formatRate(
        ratePerSec: Double,
        mode: NumberFormatMode
    ): String {
        val prefix = if (ratePerSec > 0.0) "+" else ""
        return "$prefix${format(ratePerSec, mode)}/s"
    }

    fun formatDuration(seconds: Long): String {
        val clamped = seconds.coerceAtLeast(0L)
        val hours = clamped / SECONDS_PER_HOUR
        val minutes = (clamped % SECONDS_PER_HOUR) / SECONDS_PER_MIN
        val secs = clamped % SECONDS_PER_MIN
        return when {
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> "${minutes}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun formatPercent(fraction: Double): String {
        val clamped = (fraction.coerceIn(0.0, 1.0) * HUNDRED).roundToLong()
        return "$clamped%"
    }

    private fun formatShortSuffix(magnitude: Double): String {
        if (magnitude < THOUSAND) {
            return formatSmall(magnitude)
        }
        var scaled = magnitude
        var tier = 0
        while (scaled >= THOUSAND && tier < suffixes.lastIndex) {
            scaled /= THOUSAND
            tier += 1
        }
        if (scaled >= THOUSAND && tier == suffixes.lastIndex) {
            return formatScientific(magnitude)
        }
        val rounded = roundDecimals(scaled, if (scaled < TEN) 2 else 1)
        return "$rounded${suffixes[tier]}"
    }

    private const val SMALL_FRACTION_EPSILON = 0.01

    private fun formatSmall(magnitude: Double): String {
        val absDiff = abs(magnitude - magnitude.roundToLong().toDouble())
        return if (magnitude >= HUNDRED || absDiff < SMALL_FRACTION_EPSILON) {
            magnitude.roundToLong().toString()
        } else {
            roundDecimals(magnitude, 1)
        }
    }

    private fun formatScientific(magnitude: Double): String {
        if (magnitude < THOUSAND && magnitude >= 1.0) {
            return formatSmall(magnitude)
        }
        val exp = floor(log10(magnitude)).toInt()
        val mantissa = magnitude / TEN.pow(exp)
        return "${roundDecimals(mantissa, 2)}e$exp"
    }

    private fun roundDecimals(
        value: Double,
        decimals: Int
    ): String {
        val factor = TEN.pow(decimals)
        val scaled = (value * factor).roundToLong()
        val intPart = scaled / factor.roundToLong()
        val fracPart = abs(scaled % factor.roundToLong())
        if (fracPart == 0L) return intPart.toString()
        val rawFrac = fracPart.toString().padStart(decimals, '0').trimEnd('0')
        return if (rawFrac.isEmpty()) intPart.toString() else "$intPart.$rawFrac"
    }
}
