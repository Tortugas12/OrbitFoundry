package com.orbitfoundry.app.ui

import com.orbitfoundry.sim.ResourceType

/** Works out a new split while one slider moves. All of the space always belongs to someone. */
internal object SpaceSplit {
    private const val ENOUGH_TO_SEE = 1e-9

    /**
     * [resource] gets [wanted], or as much as those that aren't [locked] have together. The others give up empty space
     * first, and only then the space that [filled] says they use. When there is more for them, they grow in step.
     */
    fun moved(
        shares: Map<ResourceType, Double>,
        filled: Map<ResourceType, Double>,
        resource: ResourceType,
        wanted: Double,
        locked: Set<ResourceType> = emptySet()
    ): Map<ResourceType, Double> {
        val others = shares.filterKeys { it != resource && it !in locked }
        if (others.isEmpty() || resource in locked) return shares
        val old = shares.getValue(resource)
        val pool = old + others.values.sum()
        val new = wanted.coerceIn(0.0, pool)
        val left = pool - new
        val changed =
            if (new >= old) {
                val used = others.mapValues { (other, share) -> minOf(share, filled[other] ?: 0.0) }
                val inUse = used.values.sum()
                if (left <= inUse) {
                    scaled(used, left)
                } else {
                    val unused = others.mapValues { (other, share) -> share - used.getValue(other) }
                    val empty = scaled(unused, left - inUse)
                    used.mapValues { (other, share) -> share + empty.getValue(other) }
                }
            } else {
                scaled(others, left)
            }
        return shares + changed.mapValues { it.value.coerceIn(0.0, 1.0) } + (resource to new)
    }

    /** Splits what the unlocked ones have evenly between them. */
    fun evened(
        shares: Map<ResourceType, Double>,
        locked: Set<ResourceType>
    ): Map<ResourceType, Double> {
        val free = shares - locked
        return shares + scaled(free.mapValues { 1.0 }, free.values.sum())
    }

    private fun scaled(
        parts: Map<ResourceType, Double>,
        total: Double
    ): Map<ResourceType, Double> {
        val sum = parts.values.sum()
        return if (sum <= ENOUGH_TO_SEE) {
            parts.mapValues { total / parts.size }
        } else {
            parts.mapValues { (_, part) -> part * total / sum }
        }
    }
}
