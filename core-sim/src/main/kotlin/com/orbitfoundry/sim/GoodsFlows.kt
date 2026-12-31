package com.orbitfoundry.sim

/** Goods on their way from the building that makes them to one that uses them. */
data class GoodsFlow(
    val fromPad: Int,
    val toPad: Int,
    val resource: ResourceType,
    /** Grows with the levels of both ends. */
    val volume: Int
)

/** Who supplies whom at this moment. Only for the eye: the stock itself is shared by the whole planet. */
object GoodsFlows {
    private const val LEVELS_PER_STEP = 5

    fun of(body: BodyState): List<GoodsFlow> =
        body.builtPads().flatMap { consumer ->
            val inputs = consumer.activeType?.let { Catalog.moduleDef(it).inputsPerSec.keys }.orEmpty()
            inputs.flatMap { resource ->
                suppliersFor(body, consumer, resource).map { supplier ->
                    val volume = 1 + minOf(supplier.level, consumer.level) / LEVELS_PER_STEP
                    GoodsFlow(supplier.index, consumer.index, resource, volume)
                }
            }
        }

    /** Neighbours in the same district first, since those give the supply bonus. Otherwise one from elsewhere. */
    private fun suppliersFor(
        body: BodyState,
        consumer: Pad,
        resource: ResourceType
    ): List<Pad> {
        val linked =
            DistrictLinks.linksFor(body, consumer.index)
                .filter { it.resource == resource }
                .map { body.pads[it.supplierIndex] }
        if (linked.isNotEmpty()) return linked
        val makers = body.builtPads().filter { isMaker(it, resource) }
        if (makers.isEmpty()) return emptyList()
        // Spreads the consumers over the makers instead of sending everyone to the same one.
        val sameKind = body.builtPads().filter { it.activeType == consumer.activeType }
        return listOf(makers[sameKind.indexOf(consumer) % makers.size])
    }

    private fun isMaker(
        pad: Pad,
        resource: ResourceType
    ): Boolean = pad.activeType?.let { resource in Catalog.moduleDef(it).outputsPerSec } == true
}
