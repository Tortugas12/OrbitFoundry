package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.orbitfoundry.sim.BodyId

/** In the Belt the sun is small and never sets, and there is nothing around the rocks but stars. */
data object BeltLight : SceneLight {
    override val brightness: Float
        get() = 1f

    override val glow: Float
        get() = 0f

    override val tint: Color
        get() = Color.White

    override val sun: Offset
        get() = Offset(0.90f, 0.22f)

    override val neighbor: Offset?
        get() = null

    override val neighborWorld: BodyId
        get() = BodyId.EARTH

    override val sky: SkyColors?
        get() = null

    override val isInSpace: Boolean
        get() = true
}
