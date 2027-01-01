package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Test

class NumberFormatterTest {
    @Test
    fun formatsShortSuffixAndScientificModes() {
        assertEquals("0", NumberFormatter.format(0.0, NumberFormatMode.SHORT_SUFFIX))
        assertEquals("42", NumberFormatter.format(42.0, NumberFormatMode.SHORT_SUFFIX))
        assertEquals("1.25K", NumberFormatter.format(1_250.0, NumberFormatMode.SHORT_SUFFIX))
        assertEquals("3.4M", NumberFormatter.format(3_400_000.0, NumberFormatMode.SHORT_SUFFIX))
        assertEquals("1.25e3", NumberFormatter.format(1_250.0, NumberFormatMode.SCIENTIFIC))
        assertEquals("3.4e6", NumberFormatter.format(3_400_000.0, NumberFormatMode.SCIENTIFIC))
        assertEquals("+1.5K/s", NumberFormatter.formatRate(1_500.0, NumberFormatMode.SHORT_SUFFIX))
        assertEquals("2h 5m", NumberFormatter.formatDuration(7_500L))
        assertEquals("45s", NumberFormatter.formatDuration(45L))
    }

    @Test
    fun sanitizesNonFiniteValues() {
        assertEquals("0", NumberFormatter.format(Double.NaN, NumberFormatMode.SHORT_SUFFIX))
        assertEquals("∞", NumberFormatter.format(Double.POSITIVE_INFINITY, NumberFormatMode.SHORT_SUFFIX))
    }

    @Test
    fun `a percentage may be above a hundred but never below zero`() {
        assertEquals("140%", NumberFormatter.formatPercent(1.4))
        assertEquals("25%", NumberFormatter.formatPercent(0.25))
        assertEquals("0%", NumberFormatter.formatPercent(-0.2))
    }
}
