package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Offline parity, save comparison and hints with cross-planet breakthroughs and FTL perks in play. */
class ProgressionReviewTest {
    private val allPerks = FtlBlueprintPerkId.entries.associateWith { it.maxRank }

    /** A grown late-game economy that ships every specialty to Earth. */
    private val lateGame: GameState by lazy {
        val player = CasualPlayer(seed = 42L, sessionsPerDay = 2)
        player.playUntilJumpReady(maxDays = 5)
        val outer = player.state.bodies.values.filter { it.unlocked && it.id != BodyId.EARTH }
        assertEquals("Every body should be in play", BodyId.entries.size - 1, outer.size)
        val routes =
            outer.map { body ->
                val cargo = requireNotNull(Catalog.bodyDef(body.id).specialtyResource)
                CargoRoute("to_earth_${body.id}", body.id, RouteDestination.BodyTarget(BodyId.EARTH), cargo, 40.0)
            } + CargoRoute("dyson", BodyId.EARTH, RouteDestination.DysonEscrow, ResourceType.ALLOYS, 100.0)
        player.state.copy(
            routes = routes,
            shuttles = emptyList(),
            overdrive = OverdriveState(),
            retroUpgradesUnlocked = emptySet(),
            retroEscrow = emptyMap()
        )
    }

    @Test
    fun offlineMatchesOnlineWithEveryBreakthroughAndPerk() {
        val boosted =
            lateGame.copy(
                retroUpgradesUnlocked = RetroUpgradeId.entries.toSet(),
                ftlBlueprintPerksUnlocked = allPerks
            )
        verifyParity(boosted)
    }

    @Test
    fun offlineMatchesOnlineWhileBreakthroughsUnlock() = verifyParity(lateGame)

    private fun verifyParity(start: GameState) {
        val offline = OfflineCatchUpEngine.simulateOffline(start, OfflineCatchUpEngine.MAX_OFFLINE_SECONDS).state
        var online = start
        repeat(OfflineCatchUpEngine.MAX_OFFLINE_SECONDS.toInt()) {
            online = SimulationEngine.step(online, 1.0, allowBoostSpawn = false).state
        }
        val offlineStock = ActionProcessor.combinedStockpiles(offline)
        val onlineStock = ActionProcessor.combinedStockpiles(online)
        for (resource in ResourceType.entries) {
            val a = offlineStock[resource] ?: 0.0
            val b = onlineStock[resource] ?: 0.0
            assertTrue("$resource: offline $a, online $b", abs(a - b) <= 0.02 * maxOf(1.0, a, b))
        }
        assertEquals(online.retroUpgradesUnlocked, offline.retroUpgradesUnlocked)
        assertEquals(start.ftlBlueprintPerksUnlocked, offline.ftlBlueprintPerksUnlocked)
        assertEquals(start.prestige, offline.prestige)
        assertEquals(
            start.bodies.mapValues { (_, body) -> body.slots.sumOf { it.level } },
            offline.bodies.mapValues { (_, body) -> body.slots.sumOf { it.level } }
        )
    }

    @Test
    fun offlineSummaryNamesTheBreakthroughsReached() {
        val result = OfflineCatchUpEngine.simulateOffline(lateGame, OfflineCatchUpEngine.MAX_OFFLINE_SECONDS)
        assertTrue(result.summary.retroUpgradesUnlocked.isNotEmpty())
        assertEquals(result.state.retroUpgradesUnlocked, result.summary.retroUpgradesUnlocked.toSet())
    }

    @Test
    fun freeInnerRoutesNeverAskForFuel() {
        val moon = lateGame.bodies.getValue(BodyId.MOON)
        val dry = moon.copy(stockpiles = moon.stockpiles + (ResourceType.FUEL to 0.0))
        val inner = lateGame.routes.filter { it.sourceBody == BodyId.MOON }
        val before = lateGame.copy(bodies = lateGame.bodies + (BodyId.MOON to dry), routes = inner)
        val after = before.copy(retroUpgradesUnlocked = setOf(RetroUpgradeId.SHORT_HOP_MASS_DRIVERS))
        assertEquals(Bottleneck.RoutesNeedFuel, BottleneckAdvisor.findBottleneck(dry, before))
        assertNotEquals(Bottleneck.RoutesNeedFuel, BottleneckAdvisor.findBottleneck(dry, after))
    }

    @Test
    fun savesWithDifferentPerksRelicsOrBreakthroughsAskThePlayer() {
        val base = SimulationEngine.createInitialState()
        val longer = base.copy(simTimeSec = 900.0)
        val perk = longer.copy(ftlBlueprintPerksUnlocked = mapOf(FtlBlueprintPerkId.EXPRESS_TRANSIT to 1))
        val otherPerk = base.copy(ftlBlueprintPerksUnlocked = mapOf(FtlBlueprintPerkId.SOLAR_SYNERGY to 1))
        val relics = base.copy(prestige = base.prestige.copy(starChartRelics = 5))
        val shipped = base.copy(retroEscrow = mapOf(RetroUpgradeId.COMPACT_FUSION to 60.0))

        assertEquals(SaveDominance.CONFLICT, SaveCodec.compareDominance(perk, otherPerk))
        assertEquals(SaveDominance.CONFLICT, SaveCodec.compareDominance(longer, relics))
        assertEquals(SaveDominance.CONFLICT, SaveCodec.compareDominance(longer, shipped))
        assertEquals(SaveDominance.LOCAL_DOMINATES, SaveCodec.compareDominance(shipped, base))
    }
}
