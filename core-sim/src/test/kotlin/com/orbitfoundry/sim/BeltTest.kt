package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeltTest {
    private val delta = 1e-6
    private val miner = ModuleType.TITANIUM_MINER
    private val extractor = ModuleType.ORE_EXTRACTOR
    private val rich = ResourceType.entries.associateWith { 20_000.0 }

    private fun belt(
        vararg modules: Pair<Int, ModuleType>,
        level: Int = 1,
        rocks: Map<Int, Rock> = emptyMap(),
        stock: Map<ResourceType, Double> = emptyMap()
    ): GameState {
        val body = TestStates.body(BodyId.BELT, *modules, stock = stock, level = level)
        return TestStates.stateWith(TestStates.body(BodyId.EARTH), body.copy(rocks = rocks))
            .copy(knowledge = TechId.entries.toSet())
    }

    /** With more power and cooling than the miners can ever use, far away from them. */
    private fun powered(
        vararg modules: Pair<Int, ModuleType>,
        level: Int = 1,
        rocks: Map<Int, Rock> = emptyMap(),
        stock: Map<ResourceType, Double> = emptyMap()
    ): GameState {
        val state = belt(*modules, level = level, rocks = rocks, stock = stock + (ResourceType.HELIUM3 to 1e9))
        val plants = listOf(9, 10).associateWith { ModuleType.FUSION_REACTOR } + (11 to ModuleType.RADIATOR_FIN)
        val pads = state.belt().pads.map { pad -> plants[pad.index]?.let { Pad(pad.index, it, 25) } ?: pad }
        return state.withBody(state.belt().copy(pads = pads))
    }

    private fun GameState.belt() = body(BodyId.BELT)

    private fun GameState.rate(resource: ResourceType) =
        BodyProductionStep.computeNetRatesPerSec(belt(), this)[resource] ?: 0.0

    private fun GameState.left(pad: Int) = checkNotNull(Deposits.rockAt(belt(), pad)).left

    private fun GameState.played(minutes: Int): GameState =
        (1..minutes).fold(this) { state, _ -> SimulationEngine.step(state, 60.0, shuttlesFly = false).state }

    @Test
    fun `the landing brings enough for a first factory`() {
        val done = ProjectState(delivered = 4, isDone = true)
        val before =
            TestStates.stateWith(TestStates.body(BodyId.EARTH), TestStates.body(BodyId.MOON))
                .copy(journey = JourneyState(mapOf(ProjectId.BELT_LANDING to done)))
        val state = TestStates.send(before).state
        assertTrue(state.belt().unlocked)
        val first =
            TestStates.send(
                state,
                SimInputEvent.BuildModule(BodyId.BELT, 1, extractor),
                SimInputEvent.BuildModule(BodyId.BELT, 2, miner),
                SimInputEvent.OpenDistrict(DistrictId.BELT_WORKS),
                SimInputEvent.BuildModule(BodyId.BELT, 5, ModuleType.ALLOY_SMELTER)
            )
        assertNull(TestStates.rejection(first))
        assertEquals(first.state, SaveCodec.decode(SaveCodec.encode(first.state)))
    }

    @Test
    fun `a rock gives less and less but never nothing`() {
        val start = powered(1 to miner)
        val hour = start.played(60)
        assertEquals(0.0, hour.left(1), 0.02)
        val fresh = start.rate(ResourceType.TITANIUM)
        val empty = hour.played(60).rate(ResourceType.TITANIUM)
        assertEquals(Deposits.POOR_WORK / Deposits.RICH_WORK, empty / fresh, 0.01)
        assertTrue(empty > 0.0)
        val report = checkNotNull(BuildingReport.of(hour, BodyId.BELT, 1))
        assertEquals(hour.rate(ResourceType.TITANIUM), report.made.getValue(ResourceType.TITANIUM), 1e-3)
    }

    @Test
    fun `better miners don't empty a rock any sooner`() {
        val low = powered(1 to miner).played(20)
        val high = powered(1 to miner, 0 to ModuleType.RADIATOR_FIN, level = 5).played(20)
        assertEquals(low.left(1), high.left(1), 0.01)
    }

    @Test
    fun `a new rock drifts in while nobody digs, sooner with the probe`() {
        val old = belt(rocks = mapOf(1 to Rock(left = 0.2)))
        assertEquals(1_800.0, checkNotNull(Deposits.arrivesInSec(old.belt(), old, 1)), delta)
        assertTrue(old.played(29).left(1) < 1.0)
        assertEquals(1.0, old.played(30).left(1), delta)
        assertTrue("nothing left to remember", old.played(30).belt().rocks.isEmpty())
        val probe = JourneyState(mapOf(ProjectId.PROSPECTOR to ProjectState(isDone = true)))
        assertEquals(1.0, old.copy(journey = probe).played(15).left(1), delta)
        val dug = TestStates.send(belt(rocks = old.belt().rocks, stock = rich), build(1, miner)).state
        assertTrue(dug.played(60).left(1) < 0.2)
        assertNull(Deposits.arrivesInSec(dug.belt(), dug, 1))
        assertNull("a new one doesn't need another", Deposits.arrivesInSec(old.belt(), old, 2))
    }

    @Test
    fun `any other building lets a rock rest, and what has drifted in is not lost`() {
        val state = belt(1 to ModuleType.RADIATOR_FIN, rocks = mapOf(1 to Rock(left = 0.5)))
        assertEquals(1.0, state.played(30).left(1), delta)
        val half = belt(rocks = mapOf(1 to Rock(left = 0.5)), stock = rich).played(20)
        val back =
            TestStates.send(
                TestStates.send(half, build(1, miner)).state.played(1),
                SimInputEvent.DismantleModule(BodyId.BELT, 1)
            ).state
        assertEquals(600.0, checkNotNull(Deposits.arrivesInSec(back.belt(), back, 1)), 61.0)
    }

    @Test
    fun `moving the miners pays, and staying put still works`() {
        var lazy = powered(1 to miner)
        var busy = lazy
        var spot = 1
        repeat(4) {
            lazy = lazy.played(45)
            busy = busy.played(45)
            val next = if (spot == 1) 2 else 1
            busy = TestStates.send(busy, SimInputEvent.MoveModule(BodyId.BELT, spot, next)).state
            spot = next
        }
        val stay = lazy.belt().stock(ResourceType.TITANIUM)
        val move = busy.belt().stock(ResourceType.TITANIUM)
        assertTrue("$stay and $move", move > stay * 1.3 && stay > move * 0.4)
    }

    @Test
    fun `away from the rocks there is only gravel, and other worlds have no rocks`() {
        val state = belt(0 to ModuleType.FUSION_REACTOR, 1 to extractor, 5 to extractor)
        assertEquals(Deposits.RICH_WORK, Deposits.workFactor(extractor, state.belt(), 1), delta)
        assertEquals(Deposits.POOR_WORK, Deposits.workFactor(extractor, state.belt(), 5), delta)
        assertEquals(1.0, Deposits.workFactor(ModuleType.ALLOY_SMELTER, state.belt(), 1), delta)
        assertEquals(1.0, Deposits.workFactor(extractor, state.body(BodyId.EARTH), 1), delta)
        assertNull(Deposits.rockAt(state.body(BodyId.EARTH), 1))
        assertNull(Deposits.rockAt(state.belt(), 5))
    }

    @Test
    fun `hours away use up a rock at the pace of the factory`() {
        val start = powered(1 to miner, 2 to extractor)
        val online = start.played(60)
        val away = OfflineCatchUpEngine.simulateOffline(start, 4 * 3_600L).state
        assertEquals(online.left(1), away.left(1), 0.02)
        for (resource in listOf(ResourceType.TITANIUM, ResourceType.ORE)) {
            val gain = online.belt().stock(resource)
            assertTrue(gain > 0.0)
            assertEquals("$resource", gain, away.belt().stock(resource), gain * 0.02)
        }
    }

    @Test
    fun `the hint moves the miner to a new rock, once`() {
        val state =
            powered(1 to miner, rocks = mapOf(1 to Rock(0.0), 2 to Rock(0.5)), stock = rich)
        val advice = checkNotNull(BottleneckAdvisor.advise(state.belt(), state))
        assertEquals(Problem.EmptyRock(1, miner), advice.problem)
        val action = checkNotNull(advice.action) as SimInputEvent.MoveModule
        assertTrue("$action", action.toPad in listOf(0, 3, 4) || action.toPad in 13..16)
        val moved = TestStates.send(state, action).state
        assertTrue(BottleneckAdvisor.advise(moved.belt(), moved)?.problem !is Problem.EmptyRock)
        val everywhere = belt(*List(5) { it to miner }.toTypedArray(), rocks = List(17) { it to Rock(0.0) }.toMap())
        assertNull(Deposits.problemOf(everywhere.belt()))
    }

    @Test
    fun `a Reclaimer lets the factories next to it make the same from less`() {
        val plain =
            belt(
                0 to ModuleType.FUSION_REACTOR,
                5 to ModuleType.ALLOY_SMELTER,
                6 to ModuleType.RADIATOR_FIN,
                stock = rich
            )
        val built = TestStates.send(plain, build(7, ModuleType.RECLAIMER)).state

        fun used(state: GameState) = checkNotNull(BuildingReport.of(state, BodyId.BELT, 5)).let { it.used to it.made }
        val need = DistrictLinks.inputMultiplier(built.belt(), 5)
        assertTrue("$need", need in 0.6..0.85)
        assertEquals("not for reactors", 1.0, DistrictLinks.inputMultiplier(built.belt(), 0), delta)
        assertEquals(1.0, DistrictLinks.inputMultiplier(plain.belt(), 5), delta)
        val (before, made) = used(plain)
        val (after, same) = used(built)
        assertEquals(made.getValue(ResourceType.ALLOYS), same.getValue(ResourceType.ALLOYS), delta)
        assertEquals(before.getValue(ResourceType.ORE) * need, after.getValue(ResourceType.ORE), delta)
        assertEquals(built.rate(ResourceType.ORE), -after.getValue(ResourceType.ORE), 1e-3)
        val report = checkNotNull(BuildingReport.of(built, BodyId.BELT, 7))
        assertEquals(1.0 - need, report.saves, delta)
        val top = built.belt().pads.map { if (it.index == 7) it.copy(level = Catalog.MAX_LEVEL) else it }
        assertTrue(DistrictLinks.inputMultiplier(built.belt().copy(pads = top), 5) in 0.3..need)
    }

    @Test
    fun `whatever a Reclaimer saves is really not used`() {
        val state =
            belt(
                0 to ModuleType.FUSION_REACTOR,
                5 to ModuleType.ALLOY_SMELTER,
                6 to ModuleType.RECLAIMER,
                stock = mapOf(ResourceType.ORE to 5_000.0, ResourceType.HELIUM3 to 5_000.0)
            )
        val after = SimulationEngine.step(state, 60.0, shuttlesFly = false).state.belt()
        val used = 5_000.0 - after.stock(ResourceType.ORE)
        assertEquals(-state.rate(ResourceType.ORE) * 60.0, used, used * 0.01)
    }

    @Test
    fun `ideas come from what happens in the Belt`() {
        val done = JourneyState(mapOf(ProjectId.BELT_LANDING to ProjectState(delivered = 4, isDone = true)))
        val state = powered(1 to miner).copy(journey = done)
        val soon = state.played(2)
        assertTrue(soon.journey.isKnown(ProjectId.RECYCLING))
        assertFalse(soon.journey.isKnown(ProjectId.PROSPECTOR))
        assertTrue(state.played(40).journey.isKnown(ProjectId.PROSPECTOR))
    }

    @Test
    fun `a save from before the Belt gets the new world`() {
        val state = TestStates.populated()
        val old = state.copy(bodies = state.bodies.filterKeys { it < BodyId.BELT })
        val read = SaveCodec.decode(SaveCodec.encode(old))
        assertFalse(read.belt().unlocked)
        assertNotNull(read.belt().pads.firstOrNull())
        assertEquals(state.body(BodyId.EARTH).pads, read.body(BodyId.EARTH).pads)
    }

    private fun build(
        pad: Int,
        type: ModuleType
    ) = SimInputEvent.BuildModule(BodyId.BELT, pad, type)
}
