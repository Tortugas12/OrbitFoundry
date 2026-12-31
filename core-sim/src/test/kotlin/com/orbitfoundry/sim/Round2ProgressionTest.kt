package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Round2ProgressionTest {
    @Test
    fun retroUpgradeUnlockAndEffectTest() {
        verifyMoonBreakthroughs()
        verifyMarsBreakthroughs()
        verifyAsteroidBeltBreakthroughs()
        verifyEuropaBreakthrough()
    }

    private fun verifyMoonBreakthroughs() {
        var state = unlockedSystemState()
        val earthBefore =
            state.bodies.getValue(BodyId.EARTH).copy(
                slots =
                    state.bodies.getValue(BodyId.EARTH).slots.map { slot ->
                        when (slot.index) {
                            0 -> RingSlot(0, ModuleType.FUSION_REACTOR, 1)
                            1 -> RingSlot(1, ModuleType.LAUNCH_PAD, 1)
                            else -> slot
                        }
                    }
            )
        state = state.copy(bodies = state.bodies + (BodyId.EARTH to earthBefore))
        val powerBefore = ThrottleCalculator.computeBodyBudget(earthBefore, state).powerProduced
        val marsDest = RouteDestination.BodyTarget(BodyId.MARS)
        val fuelBefore = CargoLogisticsStep.launchFuelCost(BodyId.EARTH, state, marsDest)

        // Deliver 150 He-3 from Moon -> Earth to unlock Compact Fusion
        val afterFusion = deliverShuttle(state, BodyId.MOON, BodyId.EARTH, ResourceType.HELIUM3, 150.0)
        assertTrue(RetroUpgradeId.COMPACT_FUSION in afterFusion.state.retroUpgradesUnlocked)
        assertTrue(
            afterFusion.emittedEvents.any {
                it is SimEmittedEvent.RetroUpgradeUnlocked && it.upgradeId == RetroUpgradeId.COMPACT_FUSION
            }
        )
        val powerAfter =
            ThrottleCalculator.computeBodyBudget(afterFusion.state.bodies.getValue(BodyId.EARTH), afterFusion.state)
                .powerProduced
        assertTrue("Compact Fusion should boost Earth reactor power", powerAfter > powerBefore * 2.0)

        // Deliver 300 more He-3 (total 450) to unlock Mass-Assisted Launches
        val afterLaunch = deliverShuttle(afterFusion.state, BodyId.MOON, BodyId.EARTH, ResourceType.HELIUM3, 300.0)
        assertTrue(RetroUpgradeId.MASS_ASSISTED_LAUNCHES in afterLaunch.state.retroUpgradesUnlocked)
        val fuelAfter =
            CargoLogisticsStep.launchFuelCost(BodyId.EARTH, afterLaunch.state, RouteDestination.BodyTarget(BodyId.MARS))
        assertEquals(fuelBefore * RetroUpgrades.MASS_ASSISTED_LAUNCH_FUEL_MULT, fuelAfter, 1e-9)
    }

    private fun verifyMarsBreakthroughs() {
        var state = unlockedSystemState()
        val earthBefore = state.bodies.getValue(BodyId.EARTH)
        val solarBefore = ThrottleCalculator.computeBodyBudget(earthBefore, state).powerProduced
        val hopEtaBefore =
            CargoLogisticsStep.effectiveTransitDurationSec(
                BodyId.EARTH,
                RouteDestination.BodyTarget(BodyId.MARS),
                state
            )

        // Deliver 300 Silica from Mars -> Earth to unlock High-Output Solar Glass
        val afterSolar = deliverShuttle(state, BodyId.MARS, BodyId.EARTH, ResourceType.SILICA, 300.0)
        assertTrue(RetroUpgradeId.HIGH_OUTPUT_SOLAR_GLASS in afterSolar.state.retroUpgradesUnlocked)
        val solarAfter =
            ThrottleCalculator.computeBodyBudget(afterSolar.state.bodies.getValue(BodyId.EARTH), afterSolar.state)
                .powerProduced
        assertEquals(solarBefore * RetroUpgrades.SOLAR_GLASS_OUTPUT_MULT, solarAfter, 1e-6)

        // Deliver 600 more Silica (total 900) to unlock Short-Hop Mass Drivers
        val afterDrivers = deliverShuttle(afterSolar.state, BodyId.MARS, BodyId.MOON, ResourceType.SILICA, 600.0)
        assertTrue(RetroUpgradeId.SHORT_HOP_MASS_DRIVERS in afterDrivers.state.retroUpgradesUnlocked)
        val hopEtaAfter =
            CargoLogisticsStep.effectiveTransitDurationSec(
                BodyId.EARTH,
                RouteDestination.BodyTarget(BodyId.MARS),
                afterDrivers.state
            )
        val hopFuelAfter =
            CargoLogisticsStep.launchFuelCost(
                BodyId.EARTH,
                afterDrivers.state,
                RouteDestination.BodyTarget(BodyId.MARS)
            )
        assertEquals(hopEtaBefore * RetroUpgrades.SHORT_HOP_TRANSIT_MULT, hopEtaAfter, 1e-9)
        assertEquals(0.0, hopFuelAfter, 1e-9)
    }

    private fun verifyAsteroidBeltBreakthroughs() {
        val state = unlockedSystemState()
        val earthSlotsBefore = state.bodies.getValue(BodyId.EARTH).slotCount
        val moonSlotsBefore = state.bodies.getValue(BodyId.MOON).slotCount
        val marsSlotsBefore = state.bodies.getValue(BodyId.MARS).slotCount
        val payloadBefore =
            CargoLogisticsStep.payloadCapacity(state.bodies.getValue(BodyId.EARTH), 40.0, state.dyson, state)

        // Deliver 400 Titanium from Belt -> Earth to unlock Expanded Ring Frames (+2 slots)
        val afterFrames = deliverShuttle(state, BodyId.ASTEROID_BELT, BodyId.EARTH, ResourceType.TITANIUM, 400.0)
        assertTrue(RetroUpgradeId.EXPANDED_RING_FRAMES in afterFrames.state.retroUpgradesUnlocked)
        assertEquals(earthSlotsBefore + 2, afterFrames.state.bodies.getValue(BodyId.EARTH).slotCount)
        assertEquals(moonSlotsBefore + 2, afterFrames.state.bodies.getValue(BodyId.MOON).slotCount)
        assertEquals(marsSlotsBefore + 2, afterFrames.state.bodies.getValue(BodyId.MARS).slotCount)

        // Deliver 800 more Titanium (total 1200) to unlock Heavy Freighters (3x payload)
        val afterFreighters =
            deliverShuttle(afterFrames.state, BodyId.ASTEROID_BELT, BodyId.MARS, ResourceType.TITANIUM, 800.0)
        assertTrue(RetroUpgradeId.HEAVY_FREIGHTERS in afterFreighters.state.retroUpgradesUnlocked)
        val payloadAfter =
            CargoLogisticsStep.payloadCapacity(
                afterFreighters.state.bodies.getValue(BodyId.EARTH),
                40.0,
                afterFreighters.state.dyson,
                afterFreighters.state
            )
        assertEquals(payloadBefore * RetroUpgrades.HEAVY_FREIGHTERS_PAYLOAD_MULT, payloadAfter, 1e-9)
    }

    private fun verifyEuropaBreakthrough() {
        var state = unlockedSystemState()
        val hotEarth =
            state.bodies.getValue(BodyId.EARTH).copy(
                slots =
                    state.bodies.getValue(BodyId.EARTH).slots.map { slot ->
                        if (slot.index == 1) RingSlot(1, ModuleType.HULL_SHIPYARD, 3) else slot
                    }
            )
        state = state.copy(bodies = state.bodies + (BodyId.EARTH to hotEarth))
        val heatBefore = ThrottleCalculator.computeBodyBudget(hotEarth, state).heatGenerated

        val afterCryo = deliverShuttle(state, BodyId.EUROPA, BodyId.EARTH, ResourceType.CRYO_ICE, 500.0)
        assertTrue(RetroUpgradeId.SUPERCOOLED_RADIATORS in afterCryo.state.retroUpgradesUnlocked)
        val heatAfter =
            ThrottleCalculator.computeBodyBudget(afterCryo.state.bodies.getValue(BodyId.EARTH), afterCryo.state)
                .heatGenerated
        assertEquals(heatBefore * RetroUpgrades.SUPERCOOLED_HEAT_MULT, heatAfter, 1e-6)
    }

    @Test
    fun noStorageCapDeadlockTest() {
        // When all 5 bodies and Expanded Ring Frames are unlocked, base storage holds every L1-L10 upgrade.
        val lateState =
            unlockedSystemState().copy(
                retroUpgradesUnlocked = setOf(RetroUpgradeId.EXPANDED_RING_FRAMES)
            )
        for (bodyId in BodyId.entries) {
            assertAllUpgradesFitInCap(bodyId, lateState)
        }

        // On early Earth (tier 1, cap 50,000), a L8 Hull Shipyard whose L9 upgrade costs > 50,000 triggers
        // Bottleneck.StorageCapBlocked cleanly so the player is guided to build/upgrade a Cargo Silo.
        val base = SimulationEngine.createInitialState()
        val earth =
            base.bodies.getValue(BodyId.EARTH).copy(
                slots =
                    base.bodies.getValue(BodyId.EARTH).slots.map { slot ->
                        when (slot.index) {
                            0 -> RingSlot(0, ModuleType.FUSION_REACTOR, 10)
                            1 -> RingSlot(1, ModuleType.CRYO_SINK, 10)
                            2 -> RingSlot(2, ModuleType.HULL_SHIPYARD, 8)
                            else -> slot
                        }
                    }
            )
        val state = base.copy(bodies = base.bodies + (BodyId.EARTH to earth))
        val bottleneck = BottleneckAdvisor.findBottleneck(earth, state)
        assertTrue(
            "Expected StorageCapBlocked but got $bottleneck",
            bottleneck is Bottleneck.StorageCapBlocked
        )
        val blocked = bottleneck as Bottleneck.StorageCapBlocked
        assertEquals(ModuleType.HULL_SHIPYARD, blocked.moduleType)
        assertTrue(blocked.requiredAmount > blocked.currentCap)

        // Adding a Cargo Silo resolves the storage cap block.
        val withSilo =
            earth.copy(
                slots = earth.slots.map { if (it.index == 3) RingSlot(3, ModuleType.CARGO_SILO, 2) else it }
            )
        val stateWithSilo = state.copy(bodies = state.bodies + (BodyId.EARTH to withSilo))
        val resolved = BottleneckAdvisor.findBottleneck(withSilo, stateWithSilo)
        assertFalse(resolved is Bottleneck.StorageCapBlocked)
    }

    @Test
    fun boostShuttleScalingTest() {
        val early =
            SimulationEngine.createInitialState(seed = 101L).let {
                it.copy(overdrive = it.overdrive.copy(boostShuttleReady = true))
            }
        val earlyClaim = SimulationEngine.step(early, 0.0, listOf(SimInputEvent.ClaimBoostShuttle))
        val earlyEvent = earlyClaim.emittedEvents.filterIsInstance<SimEmittedEvent.BoostShuttleClaimed>().first()
        val earlyTotal = earlyEvent.rewards.values.sum()

        // Day-8 style developed Earth with high-level production modules
        var late = unlockedSystemState()
        val developedEarth =
            late.bodies.getValue(BodyId.EARTH).copy(
                slots =
                    late.bodies.getValue(BodyId.EARTH).slots.map { slot ->
                        when (slot.index) {
                            0 -> RingSlot(0, ModuleType.FUSION_REACTOR, 8)
                            1 -> RingSlot(1, ModuleType.CRYO_SINK, 8)
                            2 -> RingSlot(2, ModuleType.ORE_EXTRACTOR, 8)
                            3 -> RingSlot(3, ModuleType.ALLOY_SMELTER, 7)
                            4 -> RingSlot(4, ModuleType.COMPONENT_FAB, 6)
                            5 -> RingSlot(5, ModuleType.HULL_SHIPYARD, 5)
                            else -> slot
                        }
                    }
            )
        late =
            late.copy(
                bodies = late.bodies + (BodyId.EARTH to developedEarth),
                overdrive = late.overdrive.copy(boostShuttleReady = true)
            )
        val lateClaim = SimulationEngine.step(late, 0.0, listOf(SimInputEvent.ClaimBoostShuttle))
        val lateEvent = lateClaim.emittedEvents.filterIsInstance<SimEmittedEvent.BoostShuttleClaimed>().first()
        val lateTotal = lateEvent.rewards.values.sum()
        assertTrue(
            "Day 8 Boost Shuttle ($lateTotal) should scale far above Minute 2 ($earlyTotal)",
            lateTotal > earlyTotal * 10.0
        )

        // When Earth storage is nearly full, Boost Shuttle caps safely and flags wasCapped.
        val cap = ThrottleCalculator.effectiveStorageCap(developedEarth, late)
        val fullEarth =
            developedEarth.copy(
                stockpiles = ResourceType.entries.associateWith { cap - 1.0 }
            )
        val fullState = late.copy(bodies = late.bodies + (BodyId.EARTH to fullEarth))
        val cappedClaim = SimulationEngine.step(fullState, 0.0, listOf(SimInputEvent.ClaimBoostShuttle))
        val cappedEvent = cappedClaim.emittedEvents.filterIsInstance<SimEmittedEvent.BoostShuttleClaimed>().first()
        assertTrue("Near-full storage must set wasCapped = true", cappedEvent.wasCapped)
        val postEarth = cappedClaim.state.bodies.getValue(BodyId.EARTH)
        for ((_, amount) in postEarth.stockpiles) {
            assertTrue("Stockpile $amount must not exceed storage cap $cap", amount <= cap + 1e-6)
        }
    }

    @Test
    fun ftlPerkPersistenceAndMaxRankTest() {
        val complete =
            unlockedSystemState().copy(
                dyson = DysonState(segmentsCompleted = 100, totalSegments = 100),
                retroUpgradesUnlocked = RetroUpgradeId.entries.toSet()
            )
        val payoutWithRetro = FtlPrestige.previewRelicPayout(complete)
        val payoutNoRetro = FtlPrestige.previewRelicPayout(complete.copy(retroUpgradesUnlocked = emptySet()))
        assertTrue(
            "Retro upgrades should boost Relic payout (${payoutWithRetro.totalRelics} > ${payoutNoRetro.totalRelics})",
            payoutWithRetro.totalRelics > payoutNoRetro.totalRelics
        )

        // Jump 1 sets pendingFtlPerkChoice = true and persists through SaveCodec round-trip
        val jump1 = SimulationEngine.step(complete, 0.0, listOf(SimInputEvent.TriggerFtlJump)).state
        assertTrue(jump1.pendingFtlPerkChoice)
        val reloaded = SaveCodec.decode(SaveCodec.encode(jump1))
        assertTrue(reloaded.pendingFtlPerkChoice)

        // Pick Orbital Head Start -> immediately adds +2 slots to Earth and clears pending choice
        val afterPerk1 =
            SimulationEngine.step(
                reloaded,
                0.0,
                listOf(SimInputEvent.SelectFtlPerk(FtlBlueprintPerkId.ORBITAL_HEAD_START))
            ).state
        assertFalse(afterPerk1.pendingFtlPerkChoice)
        assertEquals(1, FtlPrestige.rankOf(afterPerk1, FtlBlueprintPerkId.ORBITAL_HEAD_START))
        assertEquals(
            Catalog.bodyDef(BodyId.EARTH).initialSlots + 2,
            afterPerk1.bodies.getValue(BodyId.EARTH).slotCount
        )

        // Subsequent jump preserves Orbital Head Start on the new star system
        val jump2Ready = afterPerk1.copy(dyson = DysonState(segmentsCompleted = 100, totalSegments = 100))
        val jump2 = SimulationEngine.step(jump2Ready, 0.0, listOf(SimInputEvent.TriggerFtlJump)).state
        assertEquals(1, FtlPrestige.rankOf(jump2, FtlBlueprintPerkId.ORBITAL_HEAD_START))
        assertEquals(
            Catalog.bodyDef(BodyId.EARTH).initialSlots + 2,
            jump2.bodies.getValue(BodyId.EARTH).slotCount
        )

        // All perks maxed: jump converts overflow perk pick to bonus Relics and never soft-locks
        val maxedPerks = FtlBlueprintPerkId.entries.associateWith { it.maxRank }
        val maxedState =
            complete.copy(
                ftlBlueprintPerksUnlocked = maxedPerks
            )
        val maxedPayout = FtlPrestige.previewRelicPayout(maxedState)
        assertTrue(maxedPayout.overflowPerkBonus > 0)
        assertTrue(maxedPayout.perkMultiplier > 1.0)
        val maxedJump = SimulationEngine.step(maxedState, 0.0, listOf(SimInputEvent.TriggerFtlJump)).state
        assertFalse("All-maxed jump must not leave pendingFtlPerkChoice stuck true", maxedJump.pendingFtlPerkChoice)
    }

    @Test
    fun saveMigrationV1ToV2Test() {
        val current = SimulationEngine.createInitialState(seed = 777L, nowEpochSec = 1_700_000_000L)
        val moonUnlocked =
            current.copy(
                bodies = current.bodies + (BodyId.MOON to current.bodies.getValue(BodyId.MOON).copy(unlocked = true))
            )
        // Construct a realistic v1 JSON payload by stripping v2 fields and setting schemaVersion = 1.
        val v2Json = SaveCodec.encode(moonUnlocked)
        val v1Json =
            v2Json
                .replace("\"schemaVersion\":2", "\"schemaVersion\":1")
                .replace(",\"retroUpgradesUnlocked\":[]", "")
                .replace(",\"retroEscrow\":{}", "")
                .replace(",\"ftlBlueprintPerksUnlocked\":{}", "")
                .replace(",\"pendingFtlPerkChoice\":false", "")
                .replace(",\"scaledBaseStorageTier\":1", "")

        val migrated = SaveCodec.decode(v1Json)
        assertEquals(GameState.CURRENT_SCHEMA_VERSION, migrated.schemaVersion)
        assertEquals(2, migrated.scaledBaseStorageTier)
        assertTrue(migrated.retroUpgradesUnlocked.isEmpty())
        assertTrue(migrated.retroEscrow.isEmpty())
        assertTrue(migrated.ftlBlueprintPerksUnlocked.isEmpty())
        assertFalse(migrated.pendingFtlPerkChoice)
        assertNotNull(migrated.bodies[BodyId.MOON])
        assertTrue(migrated.bodies.getValue(BodyId.MOON).unlocked)
    }

    private fun unlockedSystemState(): GameState {
        val base = SimulationEngine.createInitialState(seed = 42L)
        val unlockedBodies = base.bodies.mapValues { (_, body) -> body.copy(unlocked = true) }
        return base.copy(
            bodies = unlockedBodies,
            scaledBaseStorageTier = BodyId.entries.size
        )
    }

    private fun deliverShuttle(
        state: GameState,
        source: BodyId,
        target: BodyId,
        resource: ResourceType,
        amount: Double
    ): StepResult {
        val shuttle =
            ShuttleInFlight(
                id = "test_shuttle_${state.nextShuttleSeq}",
                routeId = "test_route",
                sourceBody = source,
                destination = RouteDestination.BodyTarget(target),
                resource = resource,
                amount = amount,
                totalDurationSec = 10.0,
                remainingSec = 1.0
            )
        return SimulationEngine.step(state.copy(shuttles = listOf(shuttle)), 2.0)
    }

    private fun assertAllUpgradesFitInCap(
        bodyId: BodyId,
        state: GameState
    ) {
        val body = state.bodies.getValue(bodyId)
        val cap = ThrottleCalculator.effectiveStorageCap(body, state)
        for (moduleType in Catalog.allowedModulesForBody(bodyId)) {
            for (level in 1..Catalog.moduleDef(moduleType).maxLevel) {
                val cost = Catalog.moduleCostForLevel(moduleType, level)
                for ((resource, amount) in cost) {
                    assertTrue(
                        "Late-game cap $cap should hold $moduleType L$level $resource cost $amount on $bodyId",
                        cap >= amount
                    )
                }
            }
        }
    }
}
