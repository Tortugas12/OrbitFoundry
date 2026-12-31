package com.orbitfoundry.sim

import kotlinx.serialization.Serializable
import kotlin.math.ceil
import kotlin.math.pow

@Serializable
enum class FtlBlueprintPerkId(val maxRank: Int) {
    ORBITAL_HEAD_START(3),
    EXPRESS_TRANSIT(3),
    ZERO_WASTE_REFINERIES(5),
    SOLAR_SYNERGY(5),
    MULTIPLICATIVE_RELIC_SCALING(5)
}

data class FtlRelicBreakdown(
    val baseRelics: Int,
    val retroUpgradeBonus: Int,
    val allBodiesPeakBonus: Int,
    val overflowPerkBonus: Int,
    val perkMultiplier: Double,
    val totalRelics: Int
)

object FtlPrestige {
    const val HEAD_START_SLOTS_PER_RANK = 2
    const val ZERO_WASTE_OUTPUT_PER_RANK = 0.35
    const val SOLAR_SYNERGY_PER_RANK = 0.40
    const val RELIC_SCALING_PER_RANK = 1.5

    private const val BASE_RELICS_START = 2
    private const val BASE_RELICS_PER_JUMP = 2
    private const val RELICS_PER_RETRO_UPGRADE = 2
    private const val ALL_BODIES_PEAK_BONUS = 4
    private const val ALL_PERKS_MAXED_BONUS = 10
    private const val PEAK_THROTTLE_THRESHOLD = 0.95

    fun rankOf(
        state: GameState,
        perkId: FtlBlueprintPerkId
    ): Int = (state.ftlBlueprintPerksUnlocked[perkId] ?: 0).coerceIn(0, perkId.maxRank)

    fun isMaxed(
        state: GameState,
        perkId: FtlBlueprintPerkId
    ): Boolean = rankOf(state, perkId) >= perkId.maxRank

    fun eligiblePerks(state: GameState): List<FtlBlueprintPerkId> =
        FtlBlueprintPerkId.entries.filter { !isMaxed(state, it) }

    fun allPerksMaxed(state: GameState): Boolean = eligiblePerks(state).isEmpty()

    fun earthBonusSlots(state: GameState): Int =
        rankOf(state, FtlBlueprintPerkId.ORBITAL_HEAD_START) * HEAD_START_SLOTS_PER_RANK

    fun transitSpeedMultiplier(state: GameState): Double = 1.0 + rankOf(state, FtlBlueprintPerkId.EXPRESS_TRANSIT)

    fun outputMultiplier(state: GameState): Double =
        1.0 + rankOf(state, FtlBlueprintPerkId.ZERO_WASTE_REFINERIES) * ZERO_WASTE_OUTPUT_PER_RANK

    fun solarMultiplier(state: GameState): Double =
        1.0 + rankOf(state, FtlBlueprintPerkId.SOLAR_SYNERGY) * SOLAR_SYNERGY_PER_RANK

    fun dysonContributionMultiplier(state: GameState): Double =
        1.0 + rankOf(state, FtlBlueprintPerkId.SOLAR_SYNERGY) * SOLAR_SYNERGY_PER_RANK

    fun relicScalingMultiplier(state: GameState): Double =
        RELIC_SCALING_PER_RANK.pow(rankOf(state, FtlBlueprintPerkId.MULTIPLICATIVE_RELIC_SCALING))

    fun previewRelicPayout(state: GameState): FtlRelicBreakdown {
        val baseRelics = BASE_RELICS_START + state.prestige.jumpsCompleted * BASE_RELICS_PER_JUMP
        val retroBonus = state.retroUpgradesUnlocked.size * RELICS_PER_RETRO_UPGRADE
        val allBodiesPeak =
            if (isAllBodiesAtPeak(state)) {
                ALL_BODIES_PEAK_BONUS
            } else {
                0
            }
        val overflowBonus = if (allPerksMaxed(state)) ALL_PERKS_MAXED_BONUS else 0
        val multiplier = relicScalingMultiplier(state)
        val rawTotal = (baseRelics + retroBonus + allBodiesPeak + overflowBonus) * multiplier
        return FtlRelicBreakdown(
            baseRelics = baseRelics,
            retroUpgradeBonus = retroBonus,
            allBodiesPeakBonus = allBodiesPeak,
            overflowPerkBonus = overflowBonus,
            perkMultiplier = multiplier,
            totalRelics = ceil(rawTotal).toInt().coerceAtLeast(1)
        )
    }

    private fun isAllBodiesAtPeak(state: GameState): Boolean =
        BodyId.entries.all { bodyId ->
            val body = state.bodies.getValue(bodyId)
            body.unlocked && ThrottleCalculator.computeBodyBudget(body, state).throttleFactor >= PEAK_THROTTLE_THRESHOLD
        }
}
