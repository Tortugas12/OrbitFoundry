package com.orbitfoundry.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.BodyId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

data class SolarBodyNode(
    val bodyId: BodyId,
    val orbitRadius: Float,
    val nodeRadius: Float,
    val center: Offset
)

data class SolarSystemLayout(
    val sunCenter: Offset,
    val sunRadius: Float,
    val nodes: List<SolarBodyNode>
)

object SolarSystemGeometry {
    private const val SUN_RATIO = 0.068f
    private const val MIN_ORBIT_RATIO = 0.16f
    private const val MAX_ORBIT_RATIO = 0.44f
    private const val HIT_PADDING = 1.6f
    private const val DEGREES_TO_RAD = PI / 180.0

    private val bodyAnglesDeg =
        mapOf(
            BodyId.EARTH to -30.0,
            BodyId.MOON to 28.0,
            BodyId.MARS to 135.0,
            BodyId.ASTEROID_BELT to 212.0,
            BodyId.EUROPA to -115.0
        )

    private val bodySizeRatios =
        mapOf(
            BodyId.EARTH to 0.044f,
            BodyId.MOON to 0.032f,
            BodyId.MARS to 0.039f,
            BodyId.ASTEROID_BELT to 0.036f,
            BodyId.EUROPA to 0.041f
        )

    fun computeLayout(size: Size): SolarSystemLayout {
        val minDim = min(size.width, size.height)
        val sunCenter = Offset(size.width / 2f, size.height / 2f)
        val sunRadius = minDim * SUN_RATIO
        val count = BodyId.entries.size
        val nodes =
            BodyId.entries.mapIndexed { idx, bodyId ->
                val progress = idx.toFloat() / (count - 1).coerceAtLeast(1)
                val orbitRatio = MIN_ORBIT_RATIO + (MAX_ORBIT_RATIO - MIN_ORBIT_RATIO) * progress
                val orbitRadius = minDim * orbitRatio
                val angle = (bodyAnglesDeg[bodyId] ?: 0.0) * DEGREES_TO_RAD
                val nodeCenter =
                    Offset(
                        x = sunCenter.x + (cos(angle) * orbitRadius).toFloat(),
                        y = sunCenter.y + (sin(angle) * orbitRadius).toFloat()
                    )
                SolarBodyNode(
                    bodyId = bodyId,
                    orbitRadius = orbitRadius,
                    nodeRadius = minDim * (bodySizeRatios[bodyId] ?: 0.036f),
                    center = nodeCenter
                )
            }
        return SolarSystemLayout(sunCenter = sunCenter, sunRadius = sunRadius, nodes = nodes)
    }

    fun hitTestBody(
        layout: SolarSystemLayout,
        pointer: Offset
    ): BodyId? {
        var bestBody: BodyId? = null
        var bestDist = Float.MAX_VALUE
        for (node in layout.nodes) {
            val threshold = node.nodeRadius * HIT_PADDING
            val dist = hypot(pointer.x - node.center.x, pointer.y - node.center.y)
            if (dist <= threshold && dist < bestDist) {
                bestDist = dist
                bestBody = node.bodyId
            }
        }
        return bestBody
    }
}
