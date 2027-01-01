package com.orbitfoundry.sim

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

object NumberFormatter {
    private val suffixes = listOf("", "K", "M", "B", "T", "Qa", "Qi", "Sx", "Sp", "Oc", "No", "Dc")
    private val powerUnits = listOf("MW", "GW", "TW", "PW", "EW")
    private const val THOUSAND = 1000.0
    private const val TEN = 10.0
    private const val HUNDRED = 100.0
    private const val ROLLED_OVER = "1000"
    private const val SECONDS_PER_MIN = 60L
    private const val SECONDS_PER_HOUR = 3600L

    fun format(
        value: Double,
        mode: NumberFormatMode = NumberFormatMode.SHORT_SUFFIX
    ): String {
        if (value.isNaN()) return "0"
        if (value.isInfinite()) return if (value > 0.0) "∞" else "-∞"
        val magnitude = abs(value)
        if (magnitude == 0.0) return "0"
        val text =
            when (mode) {
                NumberFormatMode.SHORT_SUFFIX -> formatShortSuffix(magnitude)
                NumberFormatMode.SCIENTIFIC -> formatScientific(magnitude)
            }
        return if (value < 0.0 && text != "0") "-$text" else text
    }

    fun formatRate(
        ratePerSec: Double,
        mode: NumberFormatMode
    ): String {
        val text = format(ratePerSec, mode)
        val prefix = if (ratePerSec > 0.0 && text != "0") "+" else ""
        return "$prefix$text/s"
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

    /** Bonuses can be above 100%. */
    fun formatPercent(fraction: Double): String {
        val percent = (fraction.coerceAtLeast(0.0) * HUNDRED).roundToLong()
        return "$percent%"
    }

    /** Megawatts with one decimal, so that a change on a card and the total in the top bar always add up. */
    fun formatPower(
        megawatts: Double,
        mode: NumberFormatMode
    ): String {
        val shown = shownPower(megawatts)
        val sign =
            if (shown > 0.0) {
                "+"
            } else if (shown < 0.0) {
                "-"
            } else {
                ""
            }
        var scaled = abs(shown)
        var unit = 0
        while (mode == NumberFormatMode.SHORT_SUFFIX && scaled >= THOUSAND && unit < powerUnits.lastIndex) {
            scaled /= THOUSAND
            unit += 1
        }
        val decimals = if (unit == 0) 1 else 2
        val number = if (scaled < THOUSAND) roundDecimals(scaled, decimals) else format(scaled, mode)
        return "$sign$number ${powerUnits[unit]}"
    }

    /** An amount of power that is there, as opposed to one that is added or taken. */
    fun formatPowerTotal(
        megawatts: Double,
        mode: NumberFormatMode
    ): String = formatPower(megawatts, mode).removePrefix("+")

    /** The power a change adds or takes, as the difference of the two totals that are shown. */
    fun shownPowerChange(change: Change): Double = shownPower(shownPower(change.after) - shownPower(change.before))

    private fun shownPower(megawatts: Double): Double =
        if (megawatts.isFinite()) (megawatts * TEN).roundToLong() / TEN else 0.0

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
        // 999,960 rounds up to "1000K"; carry it into the next tier instead.
        return if (rounded == ROLLED_OVER && tier < suffixes.lastIndex) {
            "1${suffixes[tier + 1]}"
        } else {
            "$rounded${suffixes[tier]}"
        }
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
        val mantissa = roundDecimals(magnitude / TEN.pow(exp), 2)
        return if (mantissa == "10") "1e${exp + 1}" else "${mantissa}e$exp"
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
