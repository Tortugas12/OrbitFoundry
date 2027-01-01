package com.orbitfoundry.ui.scene

/** The rock under one pad, as it is drawn right now. */
data class RockView(
    /** What is left in it, from 0 to 1. */
    val left: Float,
    /** A miner stands on it. */
    val isDug: Boolean,
    /** How near the next rock is, from 0 to 1. Null while none is on its way. */
    val arrival: Float? = null
)
