package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.orbitfoundry.sim.BodyId

/** The sun is small out here, but the ice throws its light back. The giant planet never moves from its place. */
data object EuropaLight : SceneLight {
    override val brightness: Float
        get() = 1f

    override val glow: Float
        get() = 0f

    override val tint: Color
        get() = Color.White

    override val sun: Offset
        get() = Offset(0.30f, 0.26f)

    override val neighbor: Offset?
        get() = null

    override val neighborWorld: BodyId
        get() = BodyId.EARTH

    override val sky: SkyColors?
        get() = null

    override val giant: Offset
        get() = Offset(0.85f, 0.62f)
}
