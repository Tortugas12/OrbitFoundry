package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

/** The rock under one pad of the Belt. */
@Serializable
data class Rock(
    /** What is left in it, 1 for a new one. */
    val left: Double = 1.0,
    /** How long a new one has been on its way. It only comes closer while nobody digs here. */
    val driftSec: Double = 0.0
)

/**
 * The rocks of the Belt. Miners do best on a new one and get less and less out of it, but never nothing. Once nobody
 * digs in a rock any more, a new one drifts in to replace it. So it pays to move the miners around, which is free, and
 * whoever doesn't still has a factory that runs.
 */
object Deposits {
    /** How long a new rock lasts under a miner at full speed, whatever its level. */
    const val DIG_SEC = 3_600.0

    const val RICH_WORK = 1.4
    const val POOR_WORK = 0.6

    /** A rock this empty is worth a word. */
    const val NEARLY_EMPTY = 0.1

    private const val DRIFT_SEC = 1_800.0

    /** With a prospector probe the crew finds the next rock sooner. */
    private const val PROBE_DRIFT_SEC = 900.0
    private const val HALF_EMPTY = 0.5

    private val untouched = Rock()
    private val miners = setOf(ModuleType.ORE_EXTRACTOR, ModuleType.TITANIUM_MINER)

    fun isMiner(type: ModuleType?): Boolean = type in miners

    fun hasRock(
        bodyId: BodyId,
        padIndex: Int
    ): Boolean = Districts.districtOf(bodyId, padIndex)?.let { Districts.def(it).hasRocks } == true

    /** Null where there is only ground. */
    fun rockAt(
        body: BodyState,
        padIndex: Int
    ): Rock? = if (hasRock(body.id, padIndex)) body.rocks[padIndex] ?: untouched else null

    /** How the rock below changes the work of a building. Away from the rocks there is only gravel to dig in. */
    fun workFactor(
        type: ModuleType?,
        body: BodyState,
        padIndex: Int
    ): Double =
        if (!isMiner(type) || !Catalog.bodyDef(body.id).hasRocks) {
            1.0
        } else {
            POOR_WORK + (RICH_WORK - POOR_WORK) * leftAt(body, padIndex)
        }

    /** Until a new rock is there, or null while this one is new or somebody digs in it. */
    fun arrivesInSec(
        body: BodyState,
        state: GameState,
        padIndex: Int
    ): Double? {
        val rock = rockAt(body, padIndex)
        val rests = rock != null && rock.left < 1.0 && !isMiner(body.pads[padIndex].activeType)
        return if (rests) (driftSec(state) - checkNotNull(rock).driftSec).coerceAtLeast(0.0) else null
    }

    /** How near the next rock is, from 0 to 1. Null where none is on its way. */
    fun arrival(
        body: BodyState,
        state: GameState,
        padIndex: Int
    ): Double? = arrivesInSec(body, state, padIndex)?.let { 1.0 - it / driftSec(state) }

    /** True once a miner has got half of a rock out, so everybody has seen what that does. */
    fun hasSeenOldRock(body: BodyState): Boolean = body.unlocked && body.rocks.values.any { it.left <= HALF_EMPTY }

    /** The emptiest rock somebody still digs in. Whoever has miners on all of them has made their choice. */
    internal fun problemOf(body: BodyState): Problem.EmptyRock? {
        if (freshPads(body).isEmpty()) return null
        val worst = body.builtPads().filter { isMiner(it.activeType) }.minByOrNull { leftAt(body, it.index) }
        val miner = worst?.activeType
        return if (miner == null || leftAt(body, worst.index) > NEARLY_EMPTY) {
            null
        } else {
            Problem.EmptyRock(
                worst.index,
                miner
            )
        }
    }

    /** How much more of its own product a miner gets after a move, or nothing if that overheats a district. */
    internal fun gainOf(
        effect: ActionEffect,
        miner: ModuleType
    ): Double {
        val product = Catalog.moduleDef(miner).outputsPerSec.keys.first()
        val isCool = effect.heat.values.all { it.after >= minOf(it.before, 1.0) }
        return if (isCool) effect.rates[product] ?: 0.0 else 0.0
    }

    /** Miners away from the rocks have nothing to lose. */
    private fun leftAt(
        body: BodyState,
        padIndex: Int
    ): Double = rockAt(body, padIndex)?.left ?: 0.0

    /** Pads with a rock that is as good as new and that nobody digs in. */
    fun freshPads(body: BodyState): List<Pad> =
        body.pads.filter { pad ->
            leftAt(body, pad.index) > 1.0 - NEARLY_EMPTY && body.isPadOpen(pad.index) && !isMiner(pad.activeType)
        }

    /** [worked] says how long each building has worked at full speed. */
    internal fun advance(
        body: BodyState,
        state: GameState,
        deltaSec: Double,
        worked: Map<Int, Double>
    ): Map<Int, Rock> {
        if (!Catalog.bodyDef(body.id).hasRocks) return body.rocks
        val rocks = mutableMapOf<Int, Rock>()
        for (pad in body.pads) {
            val rock = rockAt(body, pad.index) ?: continue
            val next =
                when {
                    isMiner(pad.activeType) -> dug(rock, worked[pad.index] ?: 0.0)
                    rock.left >= 1.0 || rock.driftSec + deltaSec >= driftSec(state) -> untouched
                    else -> rock.copy(driftSec = rock.driftSec + deltaSec)
                }
            if (next != untouched) rocks[pad.index] = next
        }
        return rocks
    }

    private fun dug(
        rock: Rock,
        sec: Double
    ): Rock = rock.copy(left = (rock.left - sec / DIG_SEC).coerceAtLeast(0.0))

    private fun driftSec(state: GameState): Double =
        if (state.journey.isDone(ProjectId.PROSPECTOR)) PROBE_DRIFT_SEC else DRIFT_SEC
}
