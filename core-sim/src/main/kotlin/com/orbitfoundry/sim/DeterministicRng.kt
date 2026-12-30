package com.orbitfoundry.sim

object DeterministicRng {
    private const val INCREMENT = -7046029254386353131L // 0x9E3779B97F4A7C15
    private const val MIX_A = -4658895280553007687L // 0xBF58476D1CE4E5B9
    private const val MIX_B = -7723592293110705685L // 0x94D049BB133111EB
    private const val SHIFT_A = 30
    private const val SHIFT_B = 27
    private const val SHIFT_C = 31
    private const val DOUBLE_SHIFT = 11
    private const val DOUBLE_SCALE = 1.0 / (1L shl 53).toDouble()

    private const val SOLAR_BONUS_RANGE = 0.35
    private const val RICHNESS_BONUS_RANGE = 0.40
    private const val ROMAN_MIN_OFFSET = 1
    private const val ROMAN_MOD = 9

    private val starPrefixes =
        listOf(
            "Aurelia",
            "Vespera",
            "Caelum",
            "Helios",
            "Lyra",
            "Cygnus",
            "Kepler",
            "Draconis",
            "Altair",
            "Solara",
            "Vega",
            "Orionis"
        )

    private val starSuffixes =
        listOf(
            "Prime",
            "Reach",
            "Drift",
            "Beacon",
            "Haven",
            "Forge",
            "Cradle",
            "Arc"
        )

    private val spectralClasses = listOf("G2V", "K1V", "F5V", "A3V", "M0V")

    fun nextLong(state: Long): Pair<Long, Long> {
        val nextState = state + INCREMENT
        var z = nextState
        z = (z xor (z ushr SHIFT_A)) * MIX_A
        z = (z xor (z ushr SHIFT_B)) * MIX_B
        z = z xor (z ushr SHIFT_C)
        return z to nextState
    }

    fun nextDouble(state: Long): Pair<Double, Long> {
        val (value, nextState) = nextLong(state)
        val unit = (value ushr DOUBLE_SHIFT).toDouble() * DOUBLE_SCALE
        return unit to nextState
    }

    fun generateStarSystem(
        seed: Long,
        systemIndex: Int
    ): StarSystemInfo {
        if (systemIndex <= 0) {
            return StarSystemInfo(
                index = 0,
                name = "Sol",
                spectralClass = "G2V",
                solarBonus = 1.0,
                resourceRichnessBonus = 1.0,
                seed = seed
            )
        }
        val baseState = seed xor (systemIndex.toLong() * MIX_A)
        val (prefixRoll, state1) = nextLong(baseState)
        val (suffixRoll, state2) = nextLong(state1)
        val (classRoll, state3) = nextLong(state2)
        val (solarRoll, state4) = nextDouble(state3)
        val (richnessRoll, _) = nextDouble(state4)

        val prefix = starPrefixes[positiveMod(prefixRoll, starPrefixes.size)]
        val suffix = starSuffixes[positiveMod(suffixRoll, starSuffixes.size)]
        val spectral = spectralClasses[positiveMod(classRoll, spectralClasses.size)]
        val designation = positiveMod(prefixRoll xor suffixRoll, ROMAN_MOD) + ROMAN_MIN_OFFSET

        return StarSystemInfo(
            index = systemIndex,
            name = "$prefix $suffix-$designation",
            spectralClass = spectral,
            solarBonus = 1.0 + solarRoll * SOLAR_BONUS_RANGE,
            resourceRichnessBonus = 1.0 + richnessRoll * RICHNESS_BONUS_RANGE,
            seed = baseState
        )
    }

    private fun positiveMod(
        value: Long,
        mod: Int
    ): Int {
        val rem = (value % mod.toLong()).toInt()
        return if (rem < 0) rem + mod else rem
    }
}
