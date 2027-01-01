package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EuropaTest {
    private val delta = 1e-6
    private val drill = ModuleType.ICE_DRILL
    private val extractor = ModuleType.ORE_EXTRACTOR
    private val smelter = ModuleType.ALLOY_SMELTER
    private val field = DistrictId.EUROPA_ICE_FIELD
    private val rich = ResourceType.entries.associateWith { 20_000.0 }

    /** With more power than anybody can use, from the one district that doesn't stand on ice. */
    private fun europa(
        vararg modules: Pair<Int, ModuleType>,
        level: Int = 1,
        stock: Map<ResourceType, Double> = rich
    ): GameState {
        val body = TestStates.body(BodyId.EUROPA, *modules, stock = stock, level = level)
        val reactors = listOf(9, 10).associateWith { ModuleType.FUSION_REACTOR } + (11 to ModuleType.RADIATOR_FIN)
        val pads = body.pads.map { pad -> reactors[pad.index]?.let { Pad(pad.index, it, 25) } ?: pad }
        return TestStates.stateWith(TestStates.body(BodyId.EARTH), body.copy(pads = pads))
            .copy(knowledge = TechId.entries.toSet())
    }

    private fun GameState.europa() = body(BodyId.EUROPA)

    private fun GameState.rate(resource: ResourceType) =
        BodyProductionStep.computeNetRatesPerSec(europa(), this)[resource] ?: 0.0

    private fun GameState.district(id: DistrictId) =
        ThrottleCalculator.computeBodyBudget(europa(), this).districts.getValue(id)

    private fun GameState.withDone(vararg projects: ProjectId): GameState =
        copy(journey = JourneyState(projects.associateWith { ProjectState(delivered = 4, isDone = true) }))

    @Test
    fun `the landing brings enough for a first factory`() {
        val before =
            TestStates.stateWith(TestStates.body(BodyId.EARTH), TestStates.body(BodyId.BELT))
                .withDone(ProjectId.EUROPA_LANDING)
        val state = TestStates.send(before).state
        assertTrue(state.europa().unlocked)
        val first =
            TestStates.send(
                state,
                build(1, extractor),
                build(2, drill),
                build(3, smelter),
                SimInputEvent.OpenDistrict(DistrictId.EUROPA_RIDGE),
                build(5, ModuleType.COMPONENT_FAB)
            )
        assertNull(TestStates.rejection(first))
        assertEquals(first.state, SaveCodec.decode(SaveCodec.encode(first.state)))
    }

    @Test
    fun `drills freeze among themselves, and a hot factory next to them thaws them`() {
        val alone = europa(0 to drill, 1 to drill)
        val cold = alone.district(field)
        assertTrue("$cold", cold.isCold && !cold.isHot && cold.drillWork >= Ice.FROZEN_WORK)
        val together = europa(0 to drill, 1 to drill, 2 to smelter, 3 to ModuleType.COMPONENT_FAB)
        assertFalse(together.district(field).isCold)
        assertTrue(together.rate(ResourceType.CRYO_ICE) > alone.rate(ResourceType.CRYO_ICE) * 1.3)
        assertTrue("never nothing", alone.rate(ResourceType.CRYO_ICE) > 0.0)
        val report = checkNotNull(BuildingReport.of(alone, BodyId.EUROPA, 0))
        assertEquals(alone.rate(ResourceType.CRYO_ICE), 2 * report.made.getValue(ResourceType.CRYO_ICE), 1e-3)
        assertNull("the cold is not a shortage", report.waitsFor)
    }

    @Test
    fun `hot factories like drills around them`() {
        val factories = europa(0 to smelter, 1 to ModuleType.COMPONENT_FAB, 2 to ModuleType.HULL_SHIPYARD, level = 10)
        val mixed =
            europa(0 to smelter, 1 to ModuleType.COMPONENT_FAB, 2 to drill, 3 to extractor, level = 10)
        assertTrue("the ice thins", factories.district(field).isHot)
        val good = mixed.district(field)
        assertFalse("$good", good.isHot || good.isCold)
    }

    @Test
    fun `levels change nothing about what goes well together`() {
        val modules = arrayOf(0 to drill, 1 to drill, 2 to smelter)
        val low = europa(*modules, level = 5).district(field)
        val high = europa(*modules, level = 25).district(field)
        assertEquals(low.thermalRatio, high.thermalRatio, low.thermalRatio * 0.15)
    }

    @Test
    fun `a drill that runs hot is the better one here`() {
        val state = europa(0 to drill, 1 to drill, 2 to extractor, level = 5)

        fun with(option: EvolutionOption): Double {
            val pads = state.europa().pads.map { if (it.index < 3) it.copy(version = option) else it }
            return state.withBody(state.europa().copy(pads = pads)).rate(ResourceType.CRYO_ICE)
        }
        assertTrue(with(EvolutionOption.FIRST) > with(EvolutionOption.SECOND) * 1.3)
    }

    @Test
    fun `in the rift there is no ice, so nothing freezes and heat counts as anywhere else`() {
        val rift = europa(12 to drill).district(DistrictId.EUROPA_RIFT)
        assertEquals(1.0, rift.drillWork, delta)
        assertNull(Ice.coldLimit(DistrictId.EUROPA_RIFT, europa()))
        for (world in BodyId.entries - BodyId.EUROPA) {
            assertTrue(Districts.forBody(world).none { it.standsOnIce })
        }
    }

    @Test
    fun `the submarine lets drills work in the cold, and ice still melts at the same point`() {
        val before = europa(0 to drill, 1 to drill, 2 to extractor)
        val after = before.withDone(ProjectId.EUROPA_LANDING, ProjectId.SUBMARINE)
        assertTrue(after.rate(ResourceType.CRYO_ICE) > before.rate(ResourceType.CRYO_ICE) * 1.2)
        assertTrue(checkNotNull(Ice.coldLimit(field, after)) < checkNotNull(Ice.coldLimit(field, before)))
        assertEquals(32.0, Temperature.zoneTop(BodyId.EUROPA), delta)
    }

    @Test
    fun `the hint brings warmth to frozen drills, and doing what it says ends the frost`() {
        var state = europa(0 to drill, 1 to drill, 5 to smelter, 6 to ModuleType.COMPONENT_FAB)
        assertEquals(Problem.Freezing(field), BottleneckAdvisor.advise(state.europa(), state)?.problem)
        repeat(4) {
            val advice = BottleneckAdvisor.advise(state.europa(), state)
            if (advice?.problem is Problem.Freezing) {
                val action = checkNotNull(advice.action) { "a way out" }
                val worked = TestStates.send(state, action)
                assertNull(TestStates.rejection(worked))
                assertTrue(worked.state.district(field).drillWork > state.district(field).drillWork)
                state = worked.state
            }
        }
        assertFalse(BottleneckAdvisor.advise(state.europa(), state)?.problem is Problem.Freezing)
    }

    @Test
    fun `a Superconductor lets everything around it run on less power`() {
        val plain = europa(5 to smelter, 6 to ModuleType.COMPONENT_FAB, 1 to extractor)
        val built = TestStates.send(plain, build(7, ModuleType.SUPERCONDUCTOR)).state

        fun used(
            state: GameState,
            pad: Int
        ) = checkNotNull(BuildingReport.of(state, BodyId.EUROPA, pad)).powerUsed
        val need = DistrictLinks.powerMultiplier(built.europa(), 5)
        assertTrue("$need", need in 0.6..0.8)
        assertEquals(used(plain, 5) * need, used(built, 5), delta)
        assertEquals("not in the next district", used(plain, 1), used(built, 1), delta)
        assertEquals("not itself", 1.0, DistrictLinks.powerMultiplier(built.europa(), 7), delta)
        val own = checkNotNull(BuildingReport.of(built, BodyId.EUROPA, 7))
        assertEquals(1.0 - need, own.savesPower, delta)
        val demand = ThrottleCalculator.computeBodyBudget(built.europa(), built).powerDemand
        assertEquals(built.europa().builtPads().sumOf { used(built, it.index) }, demand, delta)
    }

    @Test
    fun `hours away are worth the same as hours of play`() {
        val start = europa(0 to drill, 1 to smelter, 2 to extractor, stock = mapOf(ResourceType.HELIUM3 to 5_000.0))
        val online = (1..60).fold(start) { state, _ -> SimulationEngine.step(state, 60.0, shuttlesFly = false).state }
        val away = OfflineCatchUpEngine.simulateOffline(start, 4 * 3_600L).state
        for (resource in listOf(ResourceType.CRYO_ICE, ResourceType.ALLOYS)) {
            val gain = online.europa().stock(resource)
            assertTrue(gain > 0.0)
            assertEquals("$resource", gain, away.europa().stock(resource), gain * 0.02)
        }
    }

    @Test
    fun `ideas come from the cold and from the first ice`() {
        val state = europa(0 to drill).withDone(ProjectId.EUROPA_LANDING)
        val soon = SimulationEngine.step(state, 60.0).state
        assertTrue(soon.journey.isKnown(ProjectId.SUBMARINE))
        assertTrue(soon.journey.isKnown(ProjectId.SUPERCONDUCTION))
        assertFalse(SimulationEngine.step(europa(), 60.0).state.journey.isKnown(ProjectId.SUBMARINE))
    }

    private fun build(
        pad: Int,
        type: ModuleType
    ) = SimInputEvent.BuildModule(BodyId.EUROPA, pad, type)
}
