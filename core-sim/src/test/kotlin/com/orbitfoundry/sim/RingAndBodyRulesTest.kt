package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RingAndBodyRulesTest {
    private val initial = SimulationEngine.createInitialState(seed = 7L)

    private fun ring(
        id: BodyId,
        vararg modules: Pair<Int, ModuleType>,
        stock: Map<ResourceType, Double> = emptyMap(),
        level: Int = 1
    ): BodyState {
        val placed = modules.toMap()
        val body = initial.bodies.getValue(id)
        return body.copy(
            unlocked = true,
            slots = body.slots.map { RingSlot(it.index, placed[it.index], if (it.index in placed) level else 0) },
            stockpiles = stock
        )
    }

    private fun stateWith(body: BodyState): GameState = initial.copy(bodies = initial.bodies + (body.id to body))

    private fun GameState.stock(
        id: BodyId,
        resource: ResourceType
    ): Double = bodies.getValue(id).stockpiles[resource] ?: 0.0

    private fun assertOfflineMatchesOnline(
        start: GameState,
        id: BodyId,
        seconds: Int
    ) {
        val offline = OfflineCatchUpEngine.simulateOffline(start, seconds.toLong()).state
        var online = start
        repeat(seconds) { online = SimulationEngine.step(online, 1.0, allowBoostSpawn = false).state }
        for (resource in ResourceType.entries) {
            val expected = online.stock(id, resource)
            assertEquals("$resource on $id", expected, offline.stock(id, resource), maxOf(1.0, expected * 0.02))
        }
    }

    @Test
    fun suppliedNeighborsMakeMoreFromTheSameInputsAndLinksWrapAroundTheRing() {
        val moon =
            ring(
                BodyId.MOON,
                5 to ModuleType.ORE_EXTRACTOR,
                0 to ModuleType.ALLOY_SMELTER,
                3 to ModuleType.COMPONENT_FAB
            )
        val link = RingAdjacency.allLinks(moon).single()
        assertEquals(SlotLink(0, 5, ModuleType.ORE_EXTRACTOR, LinkKind.SUPPLY, RingAdjacency.SUPPLY_BONUS), link)
        assertEquals(1.0, RingAdjacency.slotMultiplier(moon, 3), 0.0)

        val stock = mapOf(ResourceType.ORE to 1_000.0)
        val apart = ring(BodyId.EARTH, 1 to ModuleType.ALLOY_SMELTER, 3 to ModuleType.ORE_EXTRACTOR, stock = stock)
        val linked = ring(BodyId.EARTH, 1 to ModuleType.ALLOY_SMELTER, 2 to ModuleType.ORE_EXTRACTOR, stock = stock)
        val plain = SimulationEngine.step(stateWith(apart), 60.0).state
        val better = SimulationEngine.step(stateWith(linked), 60.0).state
        assertEquals(
            "Earth doubles supply links",
            1.0 + 2 * RingAdjacency.SUPPLY_BONUS,
            better.stock(BodyId.EARTH, ResourceType.ALLOYS) / plain.stock(BodyId.EARTH, ResourceType.ALLOYS),
            1e-9
        )
        // A link must not raise the appetite, or it could starve other modules of the same resource.
        assertEquals(plain.stock(BodyId.EARTH, ResourceType.ORE), better.stock(BodyId.EARTH, ResourceType.ORE), 1e-9)
    }

    @Test
    fun radiatorsCoolMoreBesideHotModulesAndMatchingModulesHelpEachOther() {
        val beside = ring(BodyId.MOON, 0 to ModuleType.RADIATOR_FIN, 1 to ModuleType.FUSION_REACTOR)
        val away = ring(BodyId.MOON, 0 to ModuleType.RADIATOR_FIN, 3 to ModuleType.FUSION_REACTOR)
        val gain =
            ThrottleCalculator.computeBodyBudget(beside, stateWith(beside)).coolingCapacity -
                ThrottleCalculator.computeBodyBudget(away, stateWith(away)).coolingCapacity
        val radiator = Catalog.moduleDef(ModuleType.RADIATOR_FIN).coolingProvided
        assertEquals(radiator * RingAdjacency.COOLING_BONUS, gain, 1e-9)

        val solarPair = ring(BodyId.MOON, 0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.SOLAR_ARRAY)
        val power = ThrottleCalculator.computeBodyBudget(solarPair, stateWith(solarPair)).powerProduced
        assertEquals(24.0 * (1.0 + RingAdjacency.MATCHED_BONUS), power, 1e-9)
    }

    @Test
    fun noPlacementIsEverPenalised() {
        for (first in ModuleType.entries) {
            for (second in ModuleType.entries) {
                for (id in BodyId.entries) {
                    val body = ring(id, 0 to first, 1 to second)
                    assertTrue(RingAdjacency.allLinks(body).all { it.bonus > 0.0 })
                }
            }
        }
    }

    @Test
    fun previewMatchesWhatBuildingActuallyGives() {
        val moon = ring(BodyId.MOON, 0 to ModuleType.ORE_EXTRACTOR, 2 to ModuleType.COMPONENT_FAB)
        val preview = RingAdjacency.preview(moon, 1, ModuleType.ALLOY_SMELTER)
        assertEquals(RingAdjacency.SUPPLY_BONUS, preview.ownBonus, 1e-9)
        assertEquals(RingAdjacency.SUPPLY_BONUS, preview.neighborBonus, 1e-9)
    }

    @Test
    fun movingAModuleKeepsItsLevelAndRefundAndCostsNothing() {
        val built = RingSlot(1, ModuleType.ALLOY_SMELTER, 3, mapOf(ResourceType.ORE to 200.0))
        val earth = initial.bodies.getValue(BodyId.EARTH)
        val start = stateWith(earth.copy(slots = earth.slots.map { if (it.index == 1) built else it }))
        val moved = SimulationEngine.step(start, 0.0, listOf(SimInputEvent.MoveModule(BodyId.EARTH, 1, 4)))
        val after = moved.state.bodies.getValue(BodyId.EARTH)
        assertEquals(built.copy(index = 4), after.slots[4])
        assertEquals(RingSlot(1), after.slots[1])
        assertEquals(earth.stockpiles, after.stockpiles)

        for (bad in listOf(1 to 1, 2 to 3, 1 to 99, 99 to 1)) {
            val event = SimInputEvent.MoveModule(BodyId.EARTH, bad.first, bad.second)
            val rejected = SimulationEngine.step(start, 0.0, listOf(event))
            assertTrue(rejected.emittedEvents.any { it is SimEmittedEvent.ActionRejected })
            assertEquals(start.bodies, rejected.state.bodies)
        }
    }

    @Test
    fun marsStormsAreForecastRepeatEveryWindowAndCutSolarButBoostSilica() {
        val mars =
            ring(
                BodyId.MARS,
                0 to ModuleType.SOLAR_ARRAY,
                2 to ModuleType.FUSION_REACTOR,
                4 to ModuleType.SILICA_REFINERY
            )
        val calm = stateWith(mars).copy(simTimeSec = 0.0)
        val forecast = BodyRules.marsForecast(calm)
        val start = if (forecast.active) calm else calm.copy(simTimeSec = forecast.remainingSec)
        val storm = start.copy(simTimeSec = start.simTimeSec + 1.0)
        val clear = start.copy(simTimeSec = start.simTimeSec + BodyRules.STORM_DURATION_SEC + 1.0)
        assertTrue(BodyRules.marsForecast(storm).active)
        assertFalse(BodyRules.marsForecast(clear).active)

        val solarPower = 12.0 * Catalog.bodyDef(BodyId.MARS).solarMultiplier
        assertEquals(
            solarPower * (1.0 - BodyRules.STORM_SOLAR_FACTOR),
            ThrottleCalculator.computeBodyBudget(mars, clear).powerProduced -
                ThrottleCalculator.computeBodyBudget(mars, storm).powerProduced,
            1e-9
        )
        val stormSilica = BodyProductionStep.computeNetRatesPerSec(mars, storm).getValue(ResourceType.SILICA)
        val clearSilica = BodyProductionStep.computeNetRatesPerSec(mars, clear).getValue(ResourceType.SILICA)
        assertEquals(1.0 + BodyRules.STORM_SILICA_BONUS, stormSilica / clearSilica, 1e-9)

        val day = 86_400.0
        val stormShare = BodyRules.stormFraction(BodyId.MARS, calm, day)
        assertEquals(BodyRules.STORM_DURATION_SEC / BodyRules.STORM_WINDOW_SEC, stormShare, 1e-9)
        assertEquals(0.0, BodyRules.stormFraction(BodyId.EARTH, storm, 0.0), 0.0)
    }

    @Test
    fun beltVeinsDoubleOutputRunOutThenRefillWhileIdle() {
        val belt = ring(BodyId.ASTEROID_BELT, 0 to ModuleType.FUSION_REACTOR, 2 to ModuleType.TITANIUM_MINER)
        val start = stateWith(belt)
        val fresh = BodyProductionStep.computeNetRatesPerSec(belt, start).getValue(ResourceType.TITANIUM)
        val drained = OfflineCatchUpEngine.simulateOffline(start, OfflineCatchUpEngine.MAX_OFFLINE_SECONDS).state
        val drainedBelt = drained.bodies.getValue(BodyId.ASTEROID_BELT)
        assertEquals(0.0, BodyRules.veinRemainingSec(drainedBelt, drained, 2), 1e-6)
        val spent = BodyProductionStep.computeNetRatesPerSec(drainedBelt, drained).getValue(ResourceType.TITANIUM)
        assertEquals("a spent vein still gives normal output", fresh / 2.0, spent, 1e-9)

        val perSec = Catalog.moduleDef(ModuleType.TITANIUM_MINER).outputsPerSec.getValue(ResourceType.TITANIUM)
        val mined = drained.stock(BodyId.ASTEROID_BELT, ResourceType.TITANIUM)
        assertEquals(spent * 43_200.0 + perSec * BodyRules.veinCapacitySec(start, 2), mined, 1.0)

        val move = listOf(SimInputEvent.MoveModule(BodyId.ASTEROID_BELT, 2, 4))
        val moved = SimulationEngine.step(drained, 0.0, move).state
        val rested = OfflineCatchUpEngine.simulateOffline(moved, OfflineCatchUpEngine.MAX_OFFLINE_SECONDS).state
        val restedBelt = rested.bodies.getValue(BodyId.ASTEROID_BELT)
        assertEquals(1.0, BodyRules.veinRemainingFraction(restedBelt, rested, 2), 1e-6)
    }

    @Test
    fun fullStorageDoesNotWasteAVein() {
        val full = mapOf(ResourceType.TITANIUM to Catalog.BASE_STORAGE_CAP)
        val belt = ring(BodyId.ASTEROID_BELT, 2 to ModuleType.TITANIUM_MINER, stock = full)
        val after = SimulationEngine.step(stateWith(belt), 3_600.0).state
        assertEquals(1.0, BodyRules.veinRemainingFraction(after.bodies.getValue(BodyId.ASTEROID_BELT), after, 2), 1e-9)
    }

    @Test
    fun europaNeverOverheatsButDrawsMorePowerAndTheMoonLiftsMore() {
        val europa = ring(BodyId.EUROPA, 0 to ModuleType.FUSION_REACTOR, 2 to ModuleType.HULL_SHIPYARD, level = 5)
        val budget = ThrottleCalculator.computeBodyBudget(europa, stateWith(europa))
        assertTrue(budget.thermalRatio >= 1.0)
        val demand = Catalog.moduleDef(ModuleType.HULL_SHIPYARD).powerDemand * Catalog.utilityLevelScale(5)
        assertEquals(demand * 1.5, budget.powerDemand, 1e-9)
        assertEquals(60.0, CargoLogisticsStep.payloadCapacity(ring(BodyId.MOON), 40.0), 1e-9)
    }

    @Test
    fun offlineMatchesOnlineThroughStormsAndSpentVeins() {
        val mars =
            ring(
                BodyId.MARS,
                0 to ModuleType.SOLAR_ARRAY,
                1 to ModuleType.SOLAR_ARRAY,
                2 to ModuleType.SILICA_REFINERY,
                3 to ModuleType.ORE_EXTRACTOR
            )
        // An odd start time puts storm edges in the middle of offline ticks.
        assertOfflineMatchesOnline(stateWith(mars).copy(simTimeSec = 37.0), BodyId.MARS, 43_200)
        val belt = ring(BodyId.ASTEROID_BELT, 0 to ModuleType.FUSION_REACTOR, 2 to ModuleType.TITANIUM_MINER)
        assertOfflineMatchesOnline(stateWith(belt), BodyId.ASTEROID_BELT, 43_200)
    }

    @Test
    fun hintsNameTheFirstBrokenStage() {
        fun hint(body: BodyState) = BottleneckAdvisor.findBottleneck(body, stateWith(body))
        assertNull(hint(ring(BodyId.EARTH)))
        assertEquals(
            Bottleneck.LowPower(ModuleType.SOLAR_ARRAY),
            hint(ring(BodyId.EARTH, 0 to ModuleType.ORE_EXTRACTOR))
        )
        assertEquals(
            Bottleneck.LowPower(ModuleType.FUSION_REACTOR),
            hint(ring(BodyId.EUROPA, 0 to ModuleType.ORE_EXTRACTOR))
        )
        assertEquals(
            Bottleneck.Overheating(ModuleType.RADIATOR_FIN),
            hint(ring(BodyId.EARTH, 0 to ModuleType.FUSION_REACTOR))
        )
        val chain =
            ring(
                BodyId.EARTH,
                0 to ModuleType.FUSION_REACTOR,
                2 to ModuleType.RADIATOR_FIN,
                3 to ModuleType.RADIATOR_FIN,
                5 to ModuleType.ALLOY_SMELTER,
                7 to ModuleType.COMPONENT_FAB
            )
        assertEquals(
            Bottleneck.MissingInput(ModuleType.ALLOY_SMELTER, ResourceType.ORE, ModuleType.ORE_EXTRACTOR),
            hint(chain)
        )
        val full = mapOf(ResourceType.ORE to Catalog.BASE_STORAGE_CAP)
        val packed = ring(BodyId.EARTH, 0 to ModuleType.SOLAR_ARRAY, 2 to ModuleType.ORE_EXTRACTOR, stock = full)
        assertEquals(Bottleneck.StorageFull(ResourceType.ORE), hint(packed))
    }
}
