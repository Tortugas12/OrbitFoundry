package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BalanceSimTest {
    private enum class Archetype {
        BALANCED_CASUAL,
        POWER_FIRST,
        OVER_BUILDER
    }

    @Test
    fun fourteenDaySimulatedRunsAcrossArchetypesRemainDeadlockFree() {
        for (archetype in Archetype.entries) {
            val result = runFourteenDayArchetype(archetype)
            assertNoInvalidNumbers(result)
            val unlockedCount = result.bodies.values.count { it.unlocked }
            assertEquals("Archetype $archetype should unlock all 5 bodies", BodyId.entries.size, unlockedCount)
            assertTrue(
                "Archetype $archetype Dyson progress: " +
                    "${result.dyson.segmentsCompleted}/${result.dyson.totalSegments}",
                result.dyson.isComplete
            )
            val jump = SimulationEngine.step(result, 0.0, listOf(SimInputEvent.TriggerFtlJump))
            assertTrue("Archetype $archetype should complete FTL jump", jump.state.prestige.jumpsCompleted == 1)
        }
    }

    @Test
    fun softThrottleCurveIsSmoothMonotonicAndBounded() {
        var previous = 0.0
        val steps = 40
        for (i in 0..steps) {
            val ratio = i * 0.05
            val throttle = ThrottleCalculator.computeSoftThrottleFromRatio(ratio)
            assertFalse("NaN throttle at ratio $ratio", throttle.isNaN())
            assertTrue("Finite throttle at ratio $ratio", throttle.isFinite())
            assertTrue("Floor violated at ratio $ratio", throttle >= ThrottleCalculator.THROTTLE_MIN_FLOOR)
            assertTrue("Ceiling violated at ratio $ratio", throttle <= 1.0)
            assertTrue("Non-monotonic at ratio $ratio: $throttle < $previous", throttle >= previous)
            previous = throttle
        }
        assertEquals(ThrottleCalculator.THROTTLE_MIN_FLOOR, ThrottleCalculator.computeSoftThrottleFromRatio(-1.0), 1e-9)
        assertEquals(
            ThrottleCalculator.THROTTLE_MIN_FLOOR,
            ThrottleCalculator.computeSoftThrottleFromRatio(Double.NaN),
            1e-9
        )
        assertEquals(1.0, ThrottleCalculator.computeSoftThrottleFromRatio(Double.POSITIVE_INFINITY), 1e-9)
    }

    @Test
    fun dismantleAndSwapRefundOneHundredPercentEvenWhenStorageFull() {
        val base = SimulationEngine.createInitialState()
        val earth = base.bodies.getValue(BodyId.EARTH)
        val richEarth =
            earth.copy(
                stockpiles =
                    mapOf(
                        ResourceType.ORE to 500.0,
                        ResourceType.ALLOYS to 300.0,
                        ResourceType.COMPONENTS to 100.0
                    )
            )
        var state = base.copy(bodies = base.bodies + (BodyId.EARTH to richEarth))
        val before = state.bodies.getValue(BodyId.EARTH).stockpiles

        state =
            SimulationEngine.step(
                state,
                0.0,
                listOf(
                    SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR),
                    SimInputEvent.UpgradeModule(BodyId.EARTH, 1),
                    SimInputEvent.UpgradeModule(BodyId.EARTH, 1)
                )
            ).state

        // Simulate full storage before dismantling to confirm refund is never truncated.
        val fullCap = ThrottleCalculator.computeBodyBudget(state.bodies.getValue(BodyId.EARTH), state).storageCap
        val preDismantleOre = fullCap
        val preDismantleAlloys = fullCap
        val filledEarth =
            state.bodies.getValue(BodyId.EARTH).copy(
                stockpiles = mapOf(ResourceType.ORE to preDismantleOre, ResourceType.ALLOYS to preDismantleAlloys)
            )
        val invested = filledEarth.slots[1].investedCost
        state = state.copy(bodies = state.bodies + (BodyId.EARTH to filledEarth))

        val dismantled = SimulationEngine.step(state, 0.0, listOf(SimInputEvent.DismantleModule(BodyId.EARTH, 1))).state
        val postStock = dismantled.bodies.getValue(BodyId.EARTH).stockpiles
        assertEquals(preDismantleOre + (invested[ResourceType.ORE] ?: 0.0), postStock[ResourceType.ORE] ?: 0.0, 1e-6)
        assertEquals(
            preDismantleAlloys + (invested[ResourceType.ALLOYS] ?: 0.0),
            postStock[ResourceType.ALLOYS] ?: 0.0,
            1e-6
        )

        // Build then swap back should also preserve 100% of total value.
        val rebuilt =
            SimulationEngine.step(
                base.copy(bodies = base.bodies + (BodyId.EARTH to richEarth)),
                0.0,
                listOf(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ALLOY_SMELTER))
            ).state
        val swapped =
            SimulationEngine.step(
                rebuilt,
                0.0,
                listOf(SimInputEvent.SwapModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
            ).state
        val finalRefund =
            SimulationEngine.step(
                swapped,
                0.0,
                listOf(SimInputEvent.DismantleModule(BodyId.EARTH, 1))
            ).state
        val finalStock = finalRefund.bodies.getValue(BodyId.EARTH).stockpiles
        assertEquals(before[ResourceType.ORE] ?: 0.0, finalStock[ResourceType.ORE] ?: 0.0, 1e-6)
        assertEquals(before[ResourceType.ALLOYS] ?: 0.0, finalStock[ResourceType.ALLOYS] ?: 0.0, 1e-6)
    }

    @Test
    fun offlineCoarseTicksMatchOnlineOneSecondTicksWithinTwoPercent() {
        val twoHours = 7_200L
        val twelveHours = OfflineCatchUpEngine.MAX_OFFLINE_SECONDS
        verifyOfflineParity(twoHours)
        verifyOfflineParity(twelveHours)
    }

    @Test
    fun offlineCapClampsToTwelveHoursAndHandlesNegativeSkew() {
        val seeded = buildPopulatedFactoryState()
        val negative = OfflineCatchUpEngine.simulateOffline(seeded, -500L)
        assertEquals(0L, negative.summary.simulatedSeconds)
        assertEquals(0, negative.summary.ticksExecuted)
        assertFalse(negative.summary.wasCapped)
        assertEquals(seeded, negative.state)

        val twentyFourHours = 86_400L
        val capped = OfflineCatchUpEngine.simulateOffline(seeded, twentyFourHours)
        assertEquals(OfflineCatchUpEngine.MAX_OFFLINE_SECONDS, capped.summary.simulatedSeconds)
        assertEquals(720, capped.summary.ticksExecuted)
        assertTrue(capped.summary.wasCapped)
        assertEquals(seeded.selectedTechs, capped.state.selectedTechs)
        assertEquals(seeded.prestige, capped.state.prestige)
        assertEquals(seeded.bodies.mapValues { it.value.slots }, capped.state.bodies.mapValues { it.value.slots })
    }

    @Test
    fun sevenHundredTwentyOfflineTicksExecuteUnderFiftyMilliseconds() {
        val seeded = buildPopulatedFactoryState()
        // Warm up JIT before timing.
        repeat(3) {
            OfflineCatchUpEngine.simulateOffline(seeded, OfflineCatchUpEngine.MAX_OFFLINE_SECONDS)
        }
        val startNs = System.nanoTime()
        val result = OfflineCatchUpEngine.simulateOffline(seeded, OfflineCatchUpEngine.MAX_OFFLINE_SECONDS)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        assertEquals(720, result.summary.ticksExecuted)
        assertTrue("720 offline ticks took ${elapsedMs}ms (limit 50ms)", elapsedMs < 50.0)
    }

    private fun verifyOfflineParity(durationSec: Long) {
        val seeded = buildPopulatedFactoryState()
        val offline = OfflineCatchUpEngine.simulateOffline(seeded, durationSec).state
        var online = seeded
        val ticks = durationSec.toInt()
        repeat(ticks) {
            online = SimulationEngine.step(online, 1.0, allowBoostSpawn = false).state
        }
        val offlineTotals = ActionProcessor.combinedStockpiles(offline)
        val onlineTotals = ActionProcessor.combinedStockpiles(online)
        for (res in ResourceType.entries) {
            val a = offlineTotals[res] ?: 0.0
            val b = onlineTotals[res] ?: 0.0
            val denom = maxOf(1.0, a, b)
            val relDiff = abs(a - b) / denom
            assertTrue(
                "Parity diff for $res over ${durationSec}s was ${relDiff * 100}% (offline=$a online=$b)",
                relDiff <= 0.02
            )
        }
        assertEquals(online.dyson.segmentsCompleted, offline.dyson.segmentsCompleted)
        // Strict accumulation only: no auto-builds, upgrades, techs, or FTL jumps.
        assertEquals(seeded.bodies.mapValues { it.value.slots }, offline.bodies.mapValues { it.value.slots })
        assertEquals(seeded.prestige.jumpsCompleted, offline.prestige.jumpsCompleted)
    }

    private fun runFourteenDayArchetype(archetype: Archetype): GameState {
        var state = SimulationEngine.createInitialState(seed = 42L)
        val tickSec = 600.0 // 10-minute player check-in intervals over 14 days
        val totalTicks = 14 * 24 * 6
        for (tick in 0 until totalTicks) {
            val actions = planArchetypeActions(state, archetype, tick)
            state = SimulationEngine.step(state, tickSec, actions).state
            if (state.dyson.isComplete) {
                break
            }
        }
        return state
    }

    private fun planArchetypeActions(
        state: GameState,
        archetype: Archetype,
        tick: Int
    ): List<SimInputEvent> {
        val actions = mutableListOf<SimInputEvent>()
        planEarthBootstrap(state, archetype, actions)
        planUnlocksAndExpansion(state, actions)
        planRoutes(state, actions)
        if (tick % 6 == 0 && state.selectedTechs.isEmpty()) {
            val tech =
                if (archetype == Archetype.POWER_FIRST) {
                    TechChoiceId.SOLAR_SUPERCONDUCTORS
                } else {
                    TechChoiceId.MAGNETIC_CONFINEMENT
                }
            actions.add(SimInputEvent.SelectTech(tech))
            actions.add(SimInputEvent.SelectTech(TechChoiceId.MASS_DRIVER_NETWORK))
        }
        return actions
    }

    private fun planEarthBootstrap(
        state: GameState,
        archetype: Archetype,
        actions: MutableList<SimInputEvent>
    ) {
        val earth = state.bodies.getValue(BodyId.EARTH)
        val desiredOrder = earthOrderFor(archetype)
        val firstEmpty =
            desiredOrder.indices.firstOrNull { idx ->
                earth.slots.getOrNull(idx)?.moduleType == null
            }
        if (firstEmpty != null) {
            actions.add(SimInputEvent.BuildModule(BodyId.EARTH, firstEmpty, desiredOrder[firstEmpty]))
        } else {
            planEarthExpansion(earth, actions)
        }
    }

    private fun earthOrderFor(archetype: Archetype): List<ModuleType> =
        when (archetype) {
            Archetype.POWER_FIRST ->
                listOf(
                    ModuleType.SOLAR_ARRAY,
                    ModuleType.ORE_EXTRACTOR,
                    ModuleType.RADIATOR_FIN,
                    ModuleType.ALLOY_SMELTER,
                    ModuleType.FUEL_REFINERY,
                    ModuleType.COMPONENT_FAB,
                    ModuleType.HULL_SHIPYARD,
                    ModuleType.LAUNCH_PAD
                )
            Archetype.OVER_BUILDER ->
                listOf(
                    ModuleType.SOLAR_ARRAY,
                    ModuleType.ORE_EXTRACTOR,
                    ModuleType.ALLOY_SMELTER,
                    ModuleType.COMPONENT_FAB,
                    ModuleType.HULL_SHIPYARD,
                    ModuleType.FUEL_REFINERY,
                    ModuleType.LAUNCH_PAD,
                    ModuleType.RADIATOR_FIN
                )
            Archetype.BALANCED_CASUAL ->
                listOf(
                    ModuleType.SOLAR_ARRAY,
                    ModuleType.ORE_EXTRACTOR,
                    ModuleType.ALLOY_SMELTER,
                    ModuleType.FUEL_REFINERY,
                    ModuleType.RADIATOR_FIN,
                    ModuleType.COMPONENT_FAB,
                    ModuleType.HULL_SHIPYARD,
                    ModuleType.LAUNCH_PAD
                )
        }

    private fun planEarthExpansion(
        earth: BodyState,
        actions: MutableList<SimInputEvent>
    ) {
        if (earth.slotCount < Catalog.bodyDef(BodyId.EARTH).maxSlots) {
            actions.add(SimInputEvent.ExpandRingSlot(BodyId.EARTH))
        }
        for (idx in 0 until earth.slotCount) {
            val slot = earth.slots[idx]
            if (slot.moduleType != null && slot.level < 4) {
                actions.add(SimInputEvent.UpgradeModule(BodyId.EARTH, idx))
            }
        }
        if (earth.slots.size > 8 && earth.slots[8].moduleType == null) {
            actions.add(SimInputEvent.BuildModule(BodyId.EARTH, 8, ModuleType.FUSION_REACTOR))
        }
        if (earth.slots.size > 9 && earth.slots[9].moduleType == null) {
            actions.add(SimInputEvent.BuildModule(BodyId.EARTH, 9, ModuleType.CRYO_SINK))
        }
    }

    private fun planUnlocksAndExpansion(
        state: GameState,
        actions: MutableList<SimInputEvent>
    ) {
        for (bodyId in listOf(BodyId.MOON, BodyId.MARS, BodyId.ASTEROID_BELT, BodyId.EUROPA)) {
            val body = state.bodies.getValue(bodyId)
            if (!body.unlocked) {
                actions.add(SimInputEvent.UnlockBody(bodyId))
                continue
            }
            val specialty = Catalog.bodyDef(bodyId).specialtyResource
            val specialtyMod =
                ModuleType.entries.first { mod ->
                    Catalog.moduleDef(mod).outputsPerSec.containsKey(specialty)
                }
            val template =
                listOf(
                    ModuleType.FUSION_REACTOR,
                    ModuleType.RADIATOR_FIN,
                    ModuleType.ORE_EXTRACTOR,
                    ModuleType.FUEL_REFINERY,
                    specialtyMod,
                    ModuleType.LAUNCH_PAD
                )
            for (idx in template.indices) {
                val slot = body.slots.getOrNull(idx) ?: continue
                if (slot.moduleType == null) {
                    actions.add(SimInputEvent.BuildModule(bodyId, idx, template[idx]))
                } else if (slot.level < 2 && idx == 0) {
                    actions.add(SimInputEvent.UpgradeModule(bodyId, idx))
                }
            }
        }
    }

    private fun planRoutes(
        state: GameState,
        actions: MutableList<SimInputEvent>
    ) {
        if (!state.bodies.values.all { it.unlocked }) return
        val desired =
            listOf(
                Triple(BodyId.EARTH, ResourceType.ALLOYS, 40.0),
                Triple(BodyId.EARTH, ResourceType.COMPONENTS, 25.0),
                Triple(BodyId.EARTH, ResourceType.HULLS, 12.0),
                Triple(BodyId.MOON, ResourceType.HELIUM3, 20.0),
                Triple(BodyId.MARS, ResourceType.SILICA, 20.0),
                Triple(BodyId.ASTEROID_BELT, ResourceType.TITANIUM, 20.0),
                Triple(BodyId.EUROPA, ResourceType.CRYO_ICE, 20.0)
            )
        planMoonSupplyRoutes(state, actions)
        for ((bodyId, res, batch) in desired) {
            val alreadyExists =
                state.routes.any {
                    it.sourceBody == bodyId && it.resource == res && it.destination == RouteDestination.DysonEscrow
                }
            val body = state.bodies.getValue(bodyId)
            val hasPad = body.slots.any { it.moduleType == ModuleType.LAUNCH_PAD && it.level > 0 }
            if (!alreadyExists && body.unlocked && hasPad) {
                actions.add(
                    SimInputEvent.CreateOrUpdateRoute(
                        sourceBody = bodyId,
                        destination = RouteDestination.DysonEscrow,
                        resource = res,
                        batchSize = batch
                    )
                )
            }
        }
    }

    /** Unlocking Mars can spend the Moon's starter kit, so the player resupplies the Moon from Earth. */
    private fun planMoonSupplyRoutes(
        state: GameState,
        actions: MutableList<SimInputEvent>
    ) {
        val toMoon = RouteDestination.BodyTarget(BodyId.MOON)
        for (res in listOf(ResourceType.ALLOYS, ResourceType.COMPONENTS)) {
            if (state.routes.none { it.destination == toMoon && it.resource == res }) {
                actions.add(SimInputEvent.CreateOrUpdateRoute(null, BodyId.EARTH, toMoon, res, batchSize = 25.0))
            }
        }
    }

    private fun buildPopulatedFactoryState(): GameState {
        var state = SimulationEngine.createInitialState(seed = 99L)
        val earth = state.bodies.getValue(BodyId.EARTH)
        val boostedEarth =
            earth.copy(
                stockpiles =
                    mapOf(
                        ResourceType.ORE to 10_000.0,
                        ResourceType.ALLOYS to 8_000.0,
                        ResourceType.COMPONENTS to 4_000.0,
                        ResourceType.HULLS to 2_000.0,
                        ResourceType.FUEL to 5_000.0
                    )
            )
        state = state.copy(bodies = state.bodies + (BodyId.EARTH to boostedEarth))
        val events =
            listOf(
                SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR),
                SimInputEvent.BuildModule(BodyId.EARTH, 2, ModuleType.ALLOY_SMELTER),
                SimInputEvent.BuildModule(BodyId.EARTH, 3, ModuleType.COMPONENT_FAB),
                SimInputEvent.BuildModule(BodyId.EARTH, 4, ModuleType.HULL_SHIPYARD),
                SimInputEvent.BuildModule(BodyId.EARTH, 5, ModuleType.FUEL_REFINERY),
                SimInputEvent.BuildModule(BodyId.EARTH, 6, ModuleType.LAUNCH_PAD),
                SimInputEvent.BuildModule(BodyId.EARTH, 7, ModuleType.RADIATOR_FIN),
                SimInputEvent.UnlockBody(BodyId.MOON),
                SimInputEvent.BuildModule(BodyId.MOON, 0, ModuleType.SOLAR_ARRAY),
                SimInputEvent.BuildModule(BodyId.MOON, 1, ModuleType.HELIUM3_HARVESTER),
                SimInputEvent.CreateOrUpdateRoute(
                    sourceBody = BodyId.EARTH,
                    destination = RouteDestination.DysonEscrow,
                    resource = ResourceType.ALLOYS,
                    batchSize = 20.0
                )
            )
        return SimulationEngine.step(state, 0.0, events).state
    }

    private fun assertNoInvalidNumbers(state: GameState) {
        for (body in state.bodies.values) {
            for ((res, amount) in body.stockpiles) {
                assertFalse("NaN $res on ${body.id}", amount.isNaN())
                assertTrue("Infinite $res on ${body.id}", amount.isFinite())
                assertTrue("Negative $res on ${body.id}: $amount", amount >= 0.0)
            }
        }
    }
}
