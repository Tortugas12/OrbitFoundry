package com.orbitfoundry.sim

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.pow

/** The one silo in the middle of a planet. Everything that is made goes through it. */
@Serializable
data class SiloState(
    /** 0 in a save from before there was a common silo. */
    val level: Int = 0,
    val version: EvolutionOption? = null,
    val refitSec: Double = 0.0,
    /** Which part of the space each resource has. What is not in here has not been unlocked yet. */
    val shares: Map<ResourceType, Double> = emptyMap(),
    /** Has been raised with Helium-3. Only in saves from before Mars, now there is [look]. */
    val isModern: Boolean = false,
    /** The world whose material it was last raised with, see [Modernization]. */
    val look: BodyId? = null
) {
    val isRefitting: Boolean
        get() = refitSec > 0.0

    val known: List<ResourceType>
        get() = ResourceType.entries.filter { it in shares }
}

/** Space is split between the resources as the player likes. It never costs anything, but less space holds less. */
object CommonSilo {
    const val START_CAPACITY = 100_000.0
    internal const val CAPACITY_GROWTH = 1.3
    internal const val CAPACITY_STEP = 10_000.0
    internal const val SHARE_TOLERANCE = 1e-6

    /** What every resource had to itself before there was a common silo. */
    private const val OLD_SPACE = 50_000.0

    private val baseCost = mapOf(ResourceType.ORE to 80.0, ResourceType.ALLOYS to 40.0)
    private val versions =
        mapOf(
            EvolutionOption.FIRST to Evolution(output = 1.6),
            EvolutionOption.SECOND to Evolution(output = 1.1, perk = EvolutionPerk.BIGGER_SUPPLIES)
        )
    private val firstResources = listOf(ResourceType.ORE, ResourceType.ALLOYS)

    val start: SiloState = SiloState(level = 1, shares = evenShares(firstResources))

    fun evenShares(resources: Collection<ResourceType>): Map<ResourceType, Double> =
        resources.associateWith { 1.0 / resources.size }

    /** All of its space together. */
    fun capacity(silo: SiloState): Double {
        val factor = if (silo.isRefitting) 1.0 else silo.version?.let { versions.getValue(it).output } ?: 1.0
        return plainCapacity(silo.level) * factor
    }

    fun spaceFor(
        silo: SiloState,
        resource: ResourceType
    ): Double = capacity(silo) * (silo.shares[resource] ?: 0.0)

    fun costForLevel(level: Int): Map<ResourceType, Double> {
        val scale = Catalog.COST_GROWTH_FACTOR.pow(level.coerceAtLeast(1) - 1)
        return baseCost.mapValues { (_, base) -> ceil(base * scale) }
    }

    /** Never given back, like that of any building. */
    val versionFee: Map<ResourceType, Double> = Evolutions.feeFrom(EvolutionTier.VERSION) { costForLevel(it) }

    fun canPickVersion(silo: SiloState): Boolean = silo.level >= EvolutionTier.VERSION.level

    fun hasPerk(
        silo: SiloState,
        perk: EvolutionPerk
    ): Boolean = !silo.isRefitting && silo.version?.let { versions.getValue(it).perk } == perk

    /**
     * What a building of the kind [type] needs space for on [body]: what nobody made before, and what has to come from
     * elsewhere. A resource that someone already makes keeps the space that the player gave it, even if that is none.
     */
    fun newGoodsOf(
        body: BodyState,
        type: ModuleType
    ): Set<ResourceType> {
        val brought =
            when (type) {
                ModuleType.LAUNCH_PAD -> setOf(ResourceType.FUEL)
                ModuleType.FUSION_REACTOR -> setOf(ResourceType.HELIUM3)
                else -> emptySet()
            }
        val made = body.builtPads().flatMap { Evolutions.workingDef(it)?.outputsPerSec?.keys.orEmpty() }
        return (Catalog.moduleDef(type).outputsPerSec.keys - made.toSet()) + brought.filter { it !in body.silo.shares }
    }

    fun withPlacesFor(
        silo: SiloState,
        resources: Collection<ResourceType>
    ): SiloState {
        val new = resources.filter { it !in silo.shares }
        return if (new.isEmpty()) silo else silo.copy(shares = silo.shares + new.associateWith { 0.0 })
    }

    /** What would no longer fit and be gone. Goods above the space of a resource that keeps its share stay. */
    fun lostWith(
        body: BodyState,
        shares: Map<ResourceType, Double>
    ): Map<ResourceType, Double> {
        val total = capacity(body.silo)
        return body.silo.shares
            .filter { (resource, share) -> (shares[resource] ?: 0.0) < share - SHARE_TOLERANCE }
            .mapValues { (resource, _) -> body.stock(resource) - total * (shares[resource] ?: 0.0) }
            .filterValues { it >= 1.0 }
    }

    /** Whether so much would be lost that the player wants to be asked first. */
    fun isWorthAsking(
        body: BodyState,
        shares: Map<ResourceType, Double>,
        warning: LossWarning
    ): Boolean = lostWith(body, shares).values.sum() > capacity(body.silo) * warning.share

    /** Gives a planet from an older save its silo, with at least the space it had before. */
    fun moveIn(body: BodyState): BodyState {
        val made = body.builtPads().flatMap { Evolutions.workingDef(it)?.outputsPerSec?.keys.orEmpty() }
        val inStock = body.stockpiles.filterValues { it > 0.0 }.keys
        val known = (firstResources + made + inStock).distinct()
        val level = (1..Catalog.MAX_LEVEL).first { plainCapacity(it) >= OLD_SPACE * known.size }
        return body.copy(silo = SiloState(level = level, shares = evenShares(known)))
    }

    fun isValid(silo: SiloState): Boolean =
        silo.level in 1..Catalog.MAX_LEVEL && silo.refitSec in 0.0..Evolutions.REFIT_SEC && isValidSplit(silo.shares)

    /** All of the space always belongs to someone. */
    internal fun isValidSplit(shares: Map<ResourceType, Double>): Boolean =
        shares.values.all { it in 0.0..1.0 } && abs(shares.values.sum() - 1.0) <= SHARE_TOLERANCE

    /** Space could once be left to nobody. It goes to the resources in step with what they have. */
    internal fun useAll(silo: SiloState): SiloState {
        val used = silo.shares.values.sum()
        return when {
            silo.shares.isEmpty() -> silo.copy(shares = evenShares(firstResources))
            used >= 1.0 - SHARE_TOLERANCE -> silo
            used <= SHARE_TOLERANCE -> silo.copy(shares = evenShares(silo.known))
            else -> silo.copy(shares = silo.shares.mapValues { (_, share) -> share / used })
        }
    }
}

private fun plainCapacity(level: Int): Double {
    val exact = CommonSilo.START_CAPACITY * CommonSilo.CAPACITY_GROWTH.pow(level.coerceAtLeast(1) - 1)
    // Rounded up to numbers that are easy to split.
    return ceil(exact / CommonSilo.CAPACITY_STEP - CommonSilo.SHARE_TOLERANCE) * CommonSilo.CAPACITY_STEP
}
