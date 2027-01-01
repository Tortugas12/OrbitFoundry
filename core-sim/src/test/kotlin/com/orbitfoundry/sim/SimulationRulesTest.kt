package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.system.measureNanoTime

class SimulationRulesTest {
    private val delta = 1e-6

    private fun assertParity(
        start: GameState,
        seconds: Int
    ) {
        val pace = OfflineCatchUpEngine.AWAY_PACE
        var online = start
        repeat(seconds) { online = SimulationEngine.step(online, 1.0, shuttlesFly = false, pace = pace).state }
        val offline = OfflineCatchUpEngine.simulateOffline(start, seconds.toLong()).state
        // A shipment can be loaded just before or just after the last tick, so one load may be in either place.
        val slack =
            start.bodies.values.flatMap {
                    body ->
                body.pads.map { Shipping.cargoOf(body, it) }
            }.max().coerceAtLeast(5.0)
        for (body in BodyId.entries) {
            for (resource in ResourceType.entries) {
                val a = online.body(body).stock(resource)
                val b = offline.body(body).stock(resource)
                val allowed = max(slack, 0.02 * max(a, b))
                assertTrue("$body $resource online $a offline $b", abs(a - b) <= allowed)
            }
        }
    }

    @Test
    fun `coarse ticks match fine ones within two percent`() {
        val hungry = TestStates.populated().let { it.withBody(it.body(BodyId.EARTH).copy(stockpiles = emptyMap())) }
        for (start in listOf(SimulationEngine.createInitialState(), TestStates.populated(), hungry)) {
            assertParity(start, 7_200)
            assertParity(start, 43_200)
        }
    }

    @Test
    fun `factories work at a quarter of their speed while nobody is there`() {
        val start = SimulationEngine.createInitialState()
        val built = TestStates.send(start, SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR)).state
        val before = built.body(BodyId.EARTH).stock(ResourceType.ORE)
        val here = SimulationEngine.step(built, 3_600.0).state.body(BodyId.EARTH).stock(ResourceType.ORE) - before
        val away = OfflineCatchUpEngine.simulateOffline(built, 3_600L)
        assertTrue(here > 0.0)
        assertEquals(here * 0.25, away.state.body(BodyId.EARTH).stock(ResourceType.ORE) - before, delta)
        assertEquals("the clock runs on", built.simTimeSec + 3_600.0, away.state.simTimeSec, delta)
    }

    @Test
    fun `time away is capped at twelve hours and never runs backwards`() {
        val start = TestStates.populated()
        val cap = OfflineCatchUpEngine.simulateOffline(start, 43_200L)
        val week = OfflineCatchUpEngine.simulateOffline(start, 604_800L)
        assertEquals(720, week.summary.ticksExecuted)
        assertTrue(week.summary.wasCapped)
        assertEquals(cap.state, week.state)
        assertEquals(start, OfflineCatchUpEngine.simulateOffline(start, -500L).state)
    }

    @Test
    fun `being away decides nothing for the player`() {
        val start = TestStates.populated()
        val back = OfflineCatchUpEngine.simulateOffline(start, 43_200L).state
        assertEquals(start.body(BodyId.EARTH).pads, back.body(BodyId.EARTH).pads)
        assertEquals(start.body(BodyId.EARTH).openDistricts, back.body(BodyId.EARTH).openDistricts)
        assertEquals(start.supply, back.supply)
    }

    @Test
    fun `twelve hours are simulated in under 50 ms`() {
        val start = TestStates.populated()
        repeat(20) { OfflineCatchUpEngine.simulateOffline(start, 43_200L) }
        val best =
            (1..5).minOf { measureNanoTime { OfflineCatchUpEngine.simulateOffline(start, 43_200L) } } / 1_000_000.0
        assertTrue("took $best ms", best < 50.0)
    }

    @Test
    fun `the same seed and actions give the same game`() {
        fun play() = CasualPlayer(PlayStyle.GUIDED, 2, seed = 5L).also { it.play(1) }.state
        assertEquals(play(), play())
    }

    @Test
    fun `throttling is gentle and never drops below a quarter`() {
        assertEquals(1.0, ThrottleCalculator.computeSoftThrottleFromRatio(1.7), delta)
        assertEquals(0.6, ThrottleCalculator.computeSoftThrottleFromRatio(0.6), delta)
        for (bad in listOf(0.0, -3.0, Double.NaN)) {
            assertEquals(0.25, ThrottleCalculator.computeSoftThrottleFromRatio(bad), delta)
        }
        val dark = TestStates.body(BodyId.EARTH, 0 to ModuleType.ORE_EXTRACTOR)
        val ran = SimulationEngine.step(TestStates.stateWith(dark), 60.0).state
        assertTrue(ran.body(BodyId.EARTH).stock(ResourceType.ORE) > 0.0)
    }

    @Test
    fun `everything paid comes back in full, even when storage is full`() {
        val stock = ResourceType.entries.associateWith { 50_000.0 }
        val start =
            TestStates.stateWith(
                TestStates.body(BodyId.EARTH, stock = stock),
                TestStates.body(BodyId.MOON, stock = stock),
                TestStates.body(BodyId.MARS, stock = stock),
                TestStates.body(BodyId.BELT, stock = stock),
                TestStates.body(BodyId.EUROPA, stock = stock)
            )
        for (type in ModuleType.entries) {
            val world = Catalog.moduleDef(type).worlds.min()
            val known = start.copy(knowledge = TechId.entries.toSet())
            var state = TestStates.send(known, SimInputEvent.BuildModule(world, 3, type)).state
            repeat(6) { state = TestStates.send(state, SimInputEvent.UpgradeModule(world, 3)).state }
            assertEquals(7, state.body(world).pads[3].level)
            val swapped =
                TestStates.send(
                    state,
                    SimInputEvent.SwapModule(world, 3, ModuleType.SOLAR_ARRAY)
                ).state
            for (built in listOf(state, swapped)) {
                val gone = TestStates.send(built, SimInputEvent.DismantleModule(world, 3)).state
                for ((resource, amount) in stock) {
                    assertEquals("$type $resource", amount, gone.body(world).stock(resource), delta)
                }
                // A tick later the refund is still there, although it fills the storage to the brim.
                val later = SimulationEngine.step(gone, 60.0).state
                assertEquals(50_000.0, later.body(world).stock(ResourceType.ORE), delta)
            }
        }
    }

    @Test
    fun `a shortage can always be built out of`() {
        val greedy =
            TestStates.body(
                BodyId.EARTH,
                0 to ModuleType.SOLAR_ARRAY,
                1 to ModuleType.ORE_EXTRACTOR,
                4 to ModuleType.ALLOY_SMELTER,
                5 to ModuleType.ALLOY_SMELTER,
                6 to ModuleType.COMPONENT_FAB,
                7 to ModuleType.COMPONENT_FAB,
                9 to ModuleType.SOLAR_ARRAY,
                10 to ModuleType.SOLAR_ARRAY
            )
        val later = OfflineCatchUpEngine.simulateOffline(TestStates.stateWith(greedy), 3_600L).state
        for (pad in listOf(0, 1, 4)) {
            assertNull(TestStates.rejection(TestStates.send(later, SimInputEvent.UpgradeModule(BodyId.EARTH, pad))))
        }
    }

    @Test
    fun `the launch pad needs rocketry`() {
        val body = TestStates.body(BodyId.EARTH, stock = ResourceType.entries.associateWith { 9_000.0 })
        val build = SimInputEvent.BuildModule(BodyId.EARTH, 13, ModuleType.LAUNCH_PAD)
        val state = TestStates.stateWith(body)
        assertEquals(RejectionReason.MODULE_NOT_AVAILABLE, TestStates.rejection(TestStates.send(state, build)))
        val taught = state.copy(knowledge = setOf(TechId.ROCKETRY))
        assertNull(TestStates.rejection(TestStates.send(taught, build)))
    }

    @Test
    fun `strange input is refused without side effects`() {
        val state = TestStates.populated()
        val refused =
            mapOf(
                SimInputEvent.BuildModule(BodyId.EARTH, 99, ModuleType.SOLAR_ARRAY) to RejectionReason.INVALID_PAD,
                SimInputEvent.BuildModule(BodyId.EARTH, 0, ModuleType.SOLAR_ARRAY) to RejectionReason.PAD_OCCUPIED,
                SimInputEvent.UpgradeModule(BodyId.EARTH, 3) to RejectionReason.PAD_EMPTY,
                SimInputEvent.DismantleModule(BodyId.EARTH, -1) to RejectionReason.INVALID_PAD,
                SimInputEvent.MoveModule(BodyId.EARTH, 0, 0) to RejectionReason.INVALID_PAD
            )
        for ((event, reason) in refused) {
            val result = TestStates.send(state, event)
            assertEquals("$event", reason, TestStates.rejection(result))
            assertEquals(state.bodies, result.state.bodies)
        }
        for (step in listOf(Double.NaN, Double.POSITIVE_INFINITY, -5.0)) {
            assertEquals(state.bodies, SimulationEngine.step(state, step).state.bodies)
        }
    }
}
