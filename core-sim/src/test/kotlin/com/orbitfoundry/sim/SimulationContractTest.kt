package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulationContractTest {
    @Test
    fun sameSeedAndInputsProduceIdenticalStates() {
        val inputs =
            listOf(
                SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR),
                SimInputEvent.BuildModule(BodyId.EARTH, 2, ModuleType.ALLOY_SMELTER),
                SimInputEvent.SelectTech(TechChoiceId.SOLAR_SUPERCONDUCTORS)
            )
        val first = SimulationEngine.step(SimulationEngine.createInitialState(seed = 1234L), 120.0, inputs).state
        val second = SimulationEngine.step(SimulationEngine.createInitialState(seed = 1234L), 120.0, inputs).state
        assertEquals(first, second)
    }

    @Test
    fun mutuallyExclusiveTechChoicesRejectConflictingPick() {
        val initial = SimulationEngine.createInitialState()
        val firstPick =
            SimulationEngine.step(
                initial,
                0.0,
                listOf(SimInputEvent.SelectTech(TechChoiceId.SOLAR_SUPERCONDUCTORS))
            )
        assertTrue(TechChoiceId.SOLAR_SUPERCONDUCTORS in firstPick.state.selectedTechs)

        val conflict =
            SimulationEngine.step(
                firstPick.state,
                0.0,
                listOf(SimInputEvent.SelectTech(TechChoiceId.MAGNETIC_CONFINEMENT))
            )
        assertFalse(TechChoiceId.MAGNETIC_CONFINEMENT in conflict.state.selectedTechs)
        assertTrue(
            conflict.emittedEvents.any {
                it is SimEmittedEvent.ActionRejected && it.reason == RejectionReason.TECH_CONFLICT
            }
        )
    }

    @Test
    fun cargoHoldingRingNeverDropsCargoWhenDestinationIsFull() {
        var state = SimulationEngine.createInitialState()
        val moonCap = Catalog.BASE_STORAGE_CAP
        val earth =
            state.bodies.getValue(BodyId.EARTH).copy(
                stockpiles = mapOf(ResourceType.ORE to 500.0, ResourceType.FUEL to 500.0)
            )
        val moon =
            state.bodies.getValue(BodyId.MOON).copy(
                unlocked = true,
                stockpiles = mapOf(ResourceType.ORE to moonCap)
            )
        state =
            state.copy(
                bodies = state.bodies + (BodyId.EARTH to earth) + (BodyId.MOON to moon),
                routes =
                    listOf(
                        CargoRoute(
                            id = "route_1",
                            sourceBody = BodyId.EARTH,
                            destination = RouteDestination.BodyTarget(BodyId.MOON),
                            resource = ResourceType.ORE,
                            batchSize = 25.0
                        )
                    ),
                shuttles =
                    listOf(
                        ShuttleInFlight(
                            id = "shuttle_1",
                            routeId = "route_1",
                            sourceBody = BodyId.EARTH,
                            destination = RouteDestination.BodyTarget(BodyId.MOON),
                            resource = ResourceType.ORE,
                            amount = 25.0,
                            totalDurationSec = 60.0,
                            remainingSec = 10.0
                        )
                    )
            )

        val held = SimulationEngine.step(state, 30.0).state
        assertEquals(1, held.shuttles.size)
        assertEquals(25.0, held.shuttles.first().amount, 1e-6)
        assertTrue(held.routes.first().holding)

        val emptiedMoon = held.bodies.getValue(BodyId.MOON).copy(stockpiles = emptyMap())
        val delivered =
            SimulationEngine.step(
                held.copy(bodies = held.bodies + (BodyId.MOON to emptiedMoon)),
                5.0
            ).state
        assertTrue(delivered.shuttles.isEmpty())
        assertFalse(delivered.routes.first().holding)
        assertEquals(25.0, delivered.bodies.getValue(BodyId.MOON).stockpiles[ResourceType.ORE] ?: 0.0, 1e-6)
    }

    @Test
    fun ftlJumpArchivesSystemAndPreservesPrestigeSettingsAndAchievements() {
        val initial =
            SimulationEngine.createInitialState(seed = 77L).copy(
                dyson = DysonState(segmentsCompleted = 100, totalSegments = 100),
                settings =
                    SettingsState(
                        themeId = ThemeId.OLED_NEON,
                        numberFormatMode = NumberFormatMode.SCIENTIFIC,
                        sfxMuted = true,
                        hapticsMuted = true
                    ),
                achievements = AchievementFlags(setOf("earth_foundry"))
            )
        val result = SimulationEngine.step(initial, 0.0, listOf(SimInputEvent.TriggerFtlJump))
        val jumped = result.state
        assertEquals(1, jumped.prestige.jumpsCompleted)
        assertEquals(2, jumped.prestige.starChartRelics)
        assertEquals(1, jumped.prestige.ftlBlueprints)
        assertEquals(1, jumped.prestige.archivedSystems.size)
        assertEquals("Sol", jumped.prestige.archivedSystems.first().info.name)
        assertEquals(initial.settings, jumped.settings)
        assertTrue("earth_foundry" in jumped.achievements.unlockedIds)
        assertTrue("ftl_pioneer" in jumped.achievements.unlockedIds)
        assertEquals(FtueStep.COMPLETE, jumped.ftueStep)
        assertEquals(0, jumped.dyson.segmentsCompleted)
    }
}
