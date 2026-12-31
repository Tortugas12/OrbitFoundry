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
}
