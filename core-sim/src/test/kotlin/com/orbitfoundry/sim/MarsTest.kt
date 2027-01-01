package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarsTest {
    private val delta = 1e-6
    private val rich = ResourceType.entries.associateWith { 20_000.0 }
    private val stormTime = Weather.FIRST_CALM_SEC + 60.0

    private fun mars(
        vararg modules: Pair<Int, ModuleType>,
        level: Int = 1,
        stock: Map<ResourceType, Double> = rich
    ): GameState =
        TestStates.stateWith(
            TestStates.body(BodyId.EARTH),
            TestStates.body(BodyId.MOON),
            TestStates.body(BodyId.MARS, *modules, stock = stock, level = level)
        ).copy(knowledge = TechId.entries.toSet())

    private fun GameState.mars() = body(BodyId.MARS)

    private fun GameState.inStorm() = copy(simTimeSec = stormTime)

    private fun landed(): GameState {
        val done = ProjectState(delivered = 4, isDone = true)
        val before =
            TestStates.stateWith(TestStates.body(BodyId.EARTH), TestStates.body(BodyId.MOON))
                .copy(journey = JourneyState(mapOf(ProjectId.MARS_LANDING to done)), simTimeSec = 9_000.0)
        return TestStates.send(before).state
    }

    @Test
    fun `the landing brings enough for a start and teaches wind power everywhere`() {
        val state = landed()
        assertTrue(state.mars().unlocked)
        assertFalse(Weather.isStorm(state.mars(), state))
        assertTrue(Catalog.isAvailable(ModuleType.WIND_TURBINE, BodyId.EARTH, state))
        assertFalse("no air, no wind", Catalog.isAvailable(ModuleType.WIND_TURBINE, BodyId.MOON, state))
        assertTrue(state.body(BodyId.EARTH).silo.shares.getValue(ResourceType.SILICA) > 0.0)
        val first =
            TestStates.send(
                state,
                SimInputEvent.BuildModule(BodyId.MARS, 1, ModuleType.ORE_EXTRACTOR),
                SimInputEvent.BuildModule(BodyId.MARS, 2, ModuleType.SILICA_SIFTER),
                SimInputEvent.OpenDistrict(DistrictId.MARS_CANYON),
                SimInputEvent.BuildModule(BodyId.MARS, 4, ModuleType.ALLOY_SMELTER)
            )
        assertNull(TestStates.rejection(first))
        assertEquals(first.state, SaveCodec.decode(SaveCodec.encode(first.state)))
    }

    @Test
    fun `every cycle has one storm of the same length, and the forecast is right`() {
        val state = mars()
        var storms = 0
        val starts = mutableSetOf<Int>()
        var wasStorm = false
        val minutes = 24 * 60
        for (minute in 0 until minutes) {
            val now = state.copy(simTimeSec = minute * 60.0)
            val isStorm = Weather.isStorm(now.mars(), now)
            if (isStorm) storms += 1
            if (isStorm && !wasStorm) starts += minute % 120
            wasStorm = isStorm
            val left = Weather.changesInSec(now.mars(), now)
            val before = now.copy(simTimeSec = now.simTimeSec + left - 1.0)
            val after = now.copy(simTimeSec = now.simTimeSec + left)
            assertEquals("minute $minute", isStorm, Weather.isStorm(before.mars(), before))
            assertEquals("minute $minute", !isStorm, Weather.isStorm(after.mars(), after))
        }
        assertEquals(12 * 40, storms)
        assertTrue("$starts", starts.size > 5)
        assertFalse(Weather.isStorm(state.body(BodyId.MOON), state.inStorm()))
    }

    @Test
    fun `a storm dims the sun, drives the turbines and carries heat away`() {
        val state = mars(0 to ModuleType.SOLAR_ARRAY, 9 to ModuleType.WIND_TURBINE, 1 to ModuleType.RADIATOR_FIN)

        fun made(
            pad: Int,
            now: GameState
        ) = checkNotNull(ThrottleCalculator.padLoad(now.mars(), now, now.mars().pads[pad]))
        val storm = state.inStorm()
        assertEquals(Weather.STORM_LIGHT, made(0, storm).produced / made(0, state).produced, delta)
        assertTrue(made(9, storm).produced > made(9, state).produced * 3)
        assertTrue(made(1, storm).cooling > made(1, state).cooling)
    }

    @Test
    fun `sifters live on storms, and more so with a mast`() {
        fun rate(state: GameState) =
            BodyProductionStep.computeNetRatesPerSec(state.mars(), state).getValue(ResourceType.SILICA)
        val calm = mars(0 to ModuleType.FUSION_REACTOR, 1 to ModuleType.SILICA_SIFTER)
        val mast = JourneyState(mapOf(ProjectId.WEATHER_MAST to ProjectState(isDone = true)))
        val storm = calm.inStorm()
        assertTrue(rate(storm) > rate(calm) * 4)
        assertTrue(rate(storm.copy(journey = mast)) > rate(storm))
        val report = checkNotNull(BuildingReport.of(storm, BodyId.MARS, 1))
        assertEquals(rate(storm), report.made.getValue(ResourceType.SILICA), 1e-3)
        assertNull(report.waitsFor)
    }

    @Test
    fun `ships wait out a storm on the ground and in orbit, and nothing is lost`() {
        val flying =
            ShuttleInFlight(
                id = "s",
                source = BodyId.EARTH,
                target = BodyId.MARS,
                cargo = mapOf(ResourceType.ORE to 500.0),
                totalSec = 120.0,
                remainingSec = 30.0
            )
        val base = mars(0 to ModuleType.SOLAR_ARRAY, 12 to ModuleType.LAUNCH_PAD).inStorm()
        val routed =
            TestStates.send(
                base,
                SimInputEvent.ConfigureShipment(
                    BodyId.MARS,
                    12,
                    BodyId.EARTH,
                    mapOf(ResourceType.SILICA to 200.0)
                )
            ).state
        val state = routed.copy(shuttles = listOf(flying))
        val later = SimulationEngine.step(state, 60.0).state
        assertEquals(listOf(500.0), later.shuttles.map { it.totalCargo })
        assertEquals(0.0, checkNotNull(Shipping.shipmentAt(later, BodyId.MARS, 12)).loadedTotal, 1e-6)
        val end = Weather.changesInSec(later.mars(), later)
        val calm = SimulationEngine.step(SimulationEngine.step(later, end).state, 60.0)
        assertTrue(calm.emittedEvents.any { it is SimEmittedEvent.ShuttleDelivered })
        assertTrue(calm.state.shuttles.any { it.source == BodyId.MARS })
    }

    @Test
    fun `worlds only ship along player-configured Launch Pad routes`() {
        val stock = ResourceType.entries.associateWith { 3_000.0 }
        val pads = arrayOf(0 to ModuleType.FUSION_REACTOR, 1 to ModuleType.LAUNCH_PAD, 2 to ModuleType.LAUNCH_PAD)
        val worlds = BodyId.entries.map { TestStates.body(it, *pads, stock = stock, level = 10) }
        val base = TestStates.stateWith(*worlds.toTypedArray()).copy(knowledge = TechId.entries.toSet())
        val idle = SimulationEngine.step(base, 120.0).state
        assertTrue(idle.shuttles.isEmpty())

        var state =
            TestStates.send(
                base,
                SimInputEvent.ConfigureShipment(
                    BodyId.MARS,
                    1,
                    BodyId.EARTH,
                    mapOf(ResourceType.SILICA to 400.0)
                )
            ).state
        val flights = mutableSetOf<Triple<BodyId, BodyId, ResourceType>>()
        repeat(10) {
            state = SimulationEngine.step(state, 60.0).state
            state.shuttles.forEach { flights += Triple(it.source, it.target, it.primaryResource) }
        }
        assertEquals(setOf(Triple(BodyId.MARS, BodyId.EARTH, ResourceType.SILICA)), flights)
    }

    @Test
    fun `a hub helps the other factories of its district for no extra power of theirs`() {
        val plain = mars(0 to ModuleType.FUSION_REACTOR, 4 to ModuleType.ALLOY_SMELTER, 5 to ModuleType.ALLOY_SMELTER)
        val built = TestStates.send(plain, SimInputEvent.BuildModule(BodyId.MARS, 6, ModuleType.ROBOT_HUB)).state

        fun bonus(
            state: GameState,
            pad: Int
        ) = DistrictLinks.helpBonus(state.mars(), pad)
        assertEquals(0.0, bonus(plain, 4), delta)
        assertTrue(bonus(built, 4) > 0.1)
        assertEquals("not for reactors", 0.0, bonus(built, 0), delta)
        val second = TestStates.send(built, SimInputEvent.BuildModule(BodyId.MARS, 7, ModuleType.ROBOT_HUB)).state
        assertEquals("the best one counts", bonus(built, 4), bonus(second, 4), delta)
        assertEquals("the quarry is too far away", 0.0, bonus(built, 1), delta)
        val far =
            built.withBody(
                built.mars().copy(
                    pads =
                        built.mars().pads.map {
                            when (it.index) {
                                6 -> it.copy(level = 10, specialty = EvolutionOption.SECOND)
                                1 -> Pad(1, ModuleType.ORE_EXTRACTOR, 1)
                                else -> it
                            }
                        }
                )
            )
        assertTrue(bonus(far, 1) > 0.0)
    }

    @Test
    fun `an hour with a storm away is a quarter of an hour with a storm at the table`() {
        val start =
            mars(0 to ModuleType.WIND_TURBINE, 1 to ModuleType.SILICA_SIFTER, 2 to ModuleType.ORE_EXTRACTOR)
                .copy(simTimeSec = Weather.FIRST_CALM_SEC - 600.0)
        var online = start
        repeat(3_600) { online = SimulationEngine.step(online, 1.0, shuttlesFly = false).state }
        val away = OfflineCatchUpEngine.simulateOffline(start, 3_600L).state
        for (resource in listOf(ResourceType.SILICA, ResourceType.ORE)) {
            val gain = online.mars().stock(resource) - 20_000.0
            val awayGain = away.mars().stock(resource) - 20_000.0
            assertTrue("$resource $gain", gain > 0.0)
            assertEquals("$resource", gain * OfflineCatchUpEngine.AWAY_PACE, awayGain, gain * 0.01)
        }
    }

    @Test
    fun `advice in a storm can be carried out and leads somewhere`() {
        var state = mars(0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR, 2 to ModuleType.SILICA_SIFTER)
        assertTrue(BottleneckAdvisor.findProblem(state.mars(), state) != Problem.DarkNight)
        state = state.inStorm()
        var steps = 0
        while (steps < 40) {
            val advice =
                BottleneckAdvisor.advise(state.mars(), state)
                    ?.takeIf { it.problem !is Problem.MissingInput && it.problem !is Problem.StorageTooSmall } ?: break
            val action = checkNotNull(advice.action) { "no way out of $advice" }
            val result = TestStates.send(state, action)
            assertNull("$action", TestStates.rejection(result))
            state = result.state.withBody(result.state.mars().copy(stockpiles = rich))
            steps += 1
        }
        assertTrue("still going after $steps steps", steps in 1..39)
    }

    @Test
    fun `new machines are better than those at home`() {
        val pad = Pad(1, ModuleType.ORE_EXTRACTOR, 1)
        val loads =
            BodyId.entries.map { world ->
                val state = TestStates.stateWith(TestStates.body(world, 0 to ModuleType.FUSION_REACTOR))
                val body = state.body(world)
                val load = checkNotNull(ThrottleCalculator.padLoad(body, state, pad))
                Catalog.outputScale(1, world) to load.demand
            }
        for ((old, new) in loads.zipWithNext()) {
            assertTrue(new.first > old.first)
            assertTrue("more for the same power", new.first / new.second > old.first / old.second)
        }
    }

    @Test
    fun `a save from before Mars gets the new world`() {
        val state = TestStates.populated()
        val old = state.copy(bodies = state.bodies.filterKeys { it < BodyId.MARS })
        val read = SaveCodec.decode(SaveCodec.encode(old))
        assertFalse(read.mars().unlocked)
        assertEquals(state.body(BodyId.MOON).pads, read.body(BodyId.MOON).pads)
    }
}
