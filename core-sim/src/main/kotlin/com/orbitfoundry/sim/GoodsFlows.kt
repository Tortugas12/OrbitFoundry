package com.orbitfoundry.sim

/** Goods on the belt between a building and the common silo. */
data class GoodsFlow(
    val padIndex: Int,
    val resource: ResourceType,
    /** False for goods the building fetches. */
    val toSilo: Boolean
)

/** Everything that is made goes to the silo first, and from there to whoever needs it. */
object GoodsFlows {
    fun of(body: BodyState): List<GoodsFlow> =
        body.builtPads().flatMap { pad ->
            val def = Evolutions.workingDef(pad)
            val brought = def?.outputsPerSec?.keys.orEmpty().map { GoodsFlow(pad.index, it, toSilo = true) }
            val fetched = def?.inputsPerSec?.keys.orEmpty().map { GoodsFlow(pad.index, it, toSilo = false) }
            brought + fetched
        }
}
