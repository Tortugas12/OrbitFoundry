package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoonTest {
    private val delta = 1e-6
    private val scale = Catalog.outputScale(1, BodyId.MOON)
    private val use = Catalog.useScale(1, BodyId.MOON)
    private val rich = ResourceType.entries.associateWith { 20_000.0 }

    private fun moon(
        vararg modules: Pair<Int, ModuleType>,
        level: Int = 1
    ): GameState = stateWith(TestStates.body(BodyId.MOON, *modules, stock = rich, level = level))

    private fun stateWith(moon: BodyState): GameState =
        TestStates.stateWith(TestStates.body(BodyId.EARTH), moon).copy(knowledge = TechId.entries.toSet())

    private fun budget(state: GameState): BodyBudget =
        ThrottleCalculator.computeBodyBudget(state.body(BodyId.MOON), state)

    @Test
    fun `the landing opens the Moon with a small kit on its first morning`() {
        val full = Projects.def(ProjectId.MOON_LANDING).deliveries.size
        val ready =
            SimulationEngine.createInitialState().copy(
                simTimeSec = 5_000.0,
                journey = JourneyState(mapOf(ProjectId.MOON_LANDING to ProjectState(delivered = full)))
            )
        val result = TestStates.send(ready, SimInputEvent.LaunchProject(ProjectId.MOON_LANDING))
        val moon = result.state.body(BodyId.MOON)
        assertTrue(SimEmittedEvent.WorldReached(BodyId.MOON) in result.emittedEvents)
        assertTrue(moon.unlocked)
        assertEquals(ModuleType.SOLAR_ARRAY, moon.pads[0].activeType)
        assertFalse(Nights.isDark(moon, result.state))
        assertEquals(Nights.LIGHT_SEC, Nights.changesInSec(moon, result.state), delta)
        assertTrue(TechId.ROCKETRY in result.state.knowledge)
        val first =
            TestStates.send(
                result.state,
                SimInputEvent.BuildModule(BodyId.MOON, 1, ModuleType.ORE_EXTRACTOR),
                SimInputEvent.OpenDistrict(DistrictId.MOON_WORKS),
                SimInputEvent.BuildModule(BodyId.MOON, 4, ModuleType.ALLOY_SMELTER),
                SimInputEvent.BuildModule(BodyId.MOON, 2, ModuleType.HELIUM3_HARVESTER)
            )
        assertNull("the kit is enough to get started", TestStates.rejection(first))
        assertTrue(TestStates.send(first.state).emittedEvents.none { it is SimEmittedEvent.WorldReached })
        assertEquals(first.state, SaveCodec.decode(SaveCodec.encode(first.state)))
    }

    @Test
    fun `solar stops in the dark except on the ridge, and factories only slow down`() {
        val state = moon(0 to ModuleType.SOLAR_ARRAY, 8 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR)
        val day = budget(state)
        val dark = state.copy(simTimeSec = Nights.LIGHT_SEC)
        assertEquals((12.0 + 15.0) * scale, day.powerProduced, delta)
        assertEquals(15.0 * scale, budget(dark).powerProduced, delta)
        val night = moon(0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR).copy(simTimeSec = Nights.LIGHT_SEC)
        val later = SimulationEngine.step(night, 60.0).state
        assertTrue(later.body(BodyId.MOON).stock(ResourceType.ORE) > 20_000.0)
        assertFalse(Nights.isDark(state.body(BodyId.EARTH), dark))
    }

    @Test
    fun `batteries fill by day, last into the night and never hold more than they can`() {
        val start =
            moon(0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR, 4 to ModuleType.BATTERY_BANK)
        val dusk = OfflineCatchUpEngine.simulateOffline(start, 3_600L).state
        val body = dusk.body(BodyId.MOON)
        val stored = minOf(budget(dusk).batteryCapacity, (12.0 * scale - 4.0 * use) * 3_600)
        assertEquals(stored, body.charge, 1.0)
        assertEquals("batteries carry the night", 1.0, budget(dusk).powerRatio, delta)
        val dawn = OfflineCatchUpEngine.simulateOffline(dusk, 3_600L).state
        assertEquals(stored - 4.0 * use * 3_600, dawn.body(BodyId.MOON).charge, 1.0)
        val gone = TestStates.send(dusk, SimInputEvent.DismantleModule(BodyId.MOON, 4)).state
        assertEquals(0.0, SimulationEngine.step(gone, 1.0).state.body(BodyId.MOON).charge, delta)
    }

    @Test
    fun `the outlook matches the night that follows`() {
        for (batteries in 1..3) {
            val banks = (4 until 4 + batteries).map { it to ModuleType.BATTERY_BANK }.toTypedArray()
            val factories = arrayOf(2 to ModuleType.ORE_EXTRACTOR, 3 to ModuleType.ORE_EXTRACTOR)
            val start = moon(0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.SOLAR_ARRAY, *factories, *banks, level = 3)
            val outlook = checkNotNull(Nights.outlook(start.body(BodyId.MOON), start))
            var state = OfflineCatchUpEngine.simulateOffline(start, 3_600L).state
            val ratios =
                (1..3_600).map {
                    budget(state).powerRatio.coerceAtMost(1.0).also { state = SimulationEngine.step(state, 1.0).state }
                }
            assertEquals("$batteries batteries", ratios.average(), outlook.speed, 0.01)
        }
    }

    @Test
    fun `a reactor burns Helium-3, ignores the dark and still helps without fuel`() {
        val state = moon(0 to ModuleType.FUSION_REACTOR, 1 to ModuleType.ORE_EXTRACTOR).copy(simTimeSec = 4_000.0)
        assertEquals(35.0 * scale, budget(state).powerProduced, delta)
        val later = SimulationEngine.step(state, 60.0).state
        assertEquals(20_000.0 - 0.02 * 60 * scale, later.body(BodyId.MOON).stock(ResourceType.HELIUM3), delta)
        val empty = state.withBody(state.body(BodyId.MOON).copy(stockpiles = emptyMap()))
        assertEquals(35.0 * scale * Fusion.UNFUELED_OUTPUT, budget(empty).powerProduced, delta)
    }

    @Test
    fun `a panel becomes a reactor with its level and choices, and everything paid comes back`() {
        val start = moon(0 to ModuleType.SOLAR_ARRAY)
        val body = start.body(BodyId.MOON)
        val paid = Catalog.moduleCostForLevel(ModuleType.SOLAR_ARRAY, 1)
        val panel = Pad(0, ModuleType.SOLAR_ARRAY, 12, paid, version = EvolutionOption.SECOND)
        val old = start.withBody(body.copy(pads = body.pads.map { if (it.index == 0) panel else it }))
        val convert = SimInputEvent.ConvertToFusion(BodyId.MOON, 0)
        val reactor = TestStates.send(old, convert).state.body(BodyId.MOON).pads[0]
        assertEquals(ModuleType.FUSION_REACTOR, reactor.activeType)
        assertEquals(12, reactor.level)
        assertEquals(EvolutionOption.SECOND, reactor.version)
        val gone = TestStates.send(old, convert, SimInputEvent.DismantleModule(BodyId.MOON, 0)).state
        for ((resource, amount) in rich) {
            assertEquals(amount + (paid[resource] ?: 0.0), gone.body(BodyId.MOON).stock(resource), delta)
        }
        val unaware = old.copy(knowledge = emptySet())
        assertEquals(RejectionReason.MODULE_NOT_AVAILABLE, TestStates.rejection(TestStates.send(unaware, convert)))
        val drill = TestStates.send(moon(0 to ModuleType.ORE_EXTRACTOR), convert)
        assertEquals(RejectionReason.MODULE_NOT_AVAILABLE, TestStates.rejection(drill))
    }

    @Test
    fun `harvesters and batteries belong to the Moon`() {
        val state = TestStates.populated().copy(knowledge = TechId.entries.toSet())
        for (type in listOf(ModuleType.HELIUM3_HARVESTER, ModuleType.BATTERY_BANK)) {
            assertFalse(Catalog.isAvailable(type, BodyId.EARTH, state))
            assertTrue(Catalog.isAvailable(type, BodyId.MOON, state))
        }
    }

    /** Helium-3 from two harvesters during a whole day and night, once everything has settled in. */
    private fun harvest(
        vararg others: Pair<Int, ModuleType>,
        version: EvolutionOption? = null
    ): Double {
        val plain =
            moon(
                1 to ModuleType.HELIUM3_HARVESTER,
                2 to ModuleType.HELIUM3_HARVESTER,
                0 to ModuleType.RADIATOR_FIN,
                *others,
                level = 5
            )
        val body = plain.body(BodyId.MOON)
        val pads = body.pads.map { if (it.index in 1..2) it.copy(version = version) else it }
        val settled = OfflineCatchUpEngine.simulateOffline(plain.withBody(body.copy(pads = pads)), 7_200L).state
        val after = OfflineCatchUpEngine.simulateOffline(settled, 7_200L).state
        val helium = ResourceType.HELIUM3
        return after.body(BodyId.MOON).stock(helium) - settled.body(BodyId.MOON).stock(helium)
    }

    @Test
    fun `several good answers get through the night`() {
        val sun = ModuleType.SOLAR_ARRAY
        val ways =
            mapOf(
                "batteries" to harvest(3 to sun, 5 to sun, 4 to ModuleType.BATTERY_BANK),
                "the ridge" to harvest(8 to sun),
                "low power" to
                    harvest(
                        3 to sun,
                        4 to ModuleType.BATTERY_BANK,
                        5 to ModuleType.RADIATOR_FIN,
                        version = EvolutionOption.FIRST
                    )
            )
        val patient = harvest(3 to sun)
        assertTrue("$ways", ways.values.min() >= ways.values.max() * 0.75)
        assertTrue(
            "just waiting is slower but fine: $patient of $ways",
            patient in ways.values.min() * 0.5..ways.values.min()
        )
    }

    @Test
    fun `advice about the night only comes in the dark and leads somewhere`() {
        var state =
            moon(0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR, 2 to ModuleType.HELIUM3_HARVESTER)
        assertTrue(BottleneckAdvisor.findProblem(state.body(BodyId.MOON), state) != Problem.DarkNight)
        state = state.copy(simTimeSec = 4_000.0)
        var steps = 0
        while (steps < 40) {
            val advice =
                BottleneckAdvisor.advise(state.body(BodyId.MOON), state)
                    ?.takeIf { it.problem !is Problem.MissingInput && it.problem !is Problem.StorageTooSmall } ?: break
            val action = checkNotNull(advice.action) { "no way out of $advice" }
            val result = TestStates.send(state, action)
            assertNull("$action", TestStates.rejection(result))
            state = result.state.withBody(result.state.body(BodyId.MOON).copy(stockpiles = rich))
            steps += 1
        }
        assertTrue("still going after $steps steps", steps in 1..39)
        assertEquals(1.0, checkNotNull(Nights.outlook(state.body(BodyId.MOON), state)).speed, delta)
    }

    @Test
    fun `nothing is lost on the Moon while the player is away`() {
        val start = moon(0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR, 4 to ModuleType.BATTERY_BANK)
        val back = OfflineCatchUpEngine.simulateOffline(start, 43_200L).state.body(BodyId.MOON)
        assertEquals(start.body(BodyId.MOON).pads, back.pads)
        for (resource in ResourceType.entries) assertTrue(back.stock(resource) >= 20_000.0)
    }
}
