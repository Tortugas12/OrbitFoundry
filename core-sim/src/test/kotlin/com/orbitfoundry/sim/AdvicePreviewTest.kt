package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvicePreviewTest {
    private val delta = 1e-6
    private val rich = ResourceType.entries.associateWith { 100_000.0 }

    private fun everyAction(state: GameState): List<SimInputEvent> {
        val body = state.body(BodyId.EARTH)
        val free = body.freePads()
        val built = body.builtPads()
        val builds =
            free.flatMap { pad -> ModuleType.entries.map { SimInputEvent.BuildModule(BodyId.EARTH, pad.index, it) } }
        val swaps =
            built.flatMap { pad -> ModuleType.entries.map { SimInputEvent.SwapModule(BodyId.EARTH, pad.index, it) } }
        val moves =
            built.flatMap { pad -> body.pads.map { SimInputEvent.MoveModule(BodyId.EARTH, pad.index, it.index) } }
        val raises = built.map { SimInputEvent.UpgradeModule(BodyId.EARTH, it.index) }
        return builds + swaps + moves + raises + built.map { SimInputEvent.DismantleModule(BodyId.EARTH, it.index) }
    }

    @Test
    fun `a preview shows exactly what the action then does`() {
        val state = TestStates.populated()
        val before = state.body(BodyId.EARTH)
        val oldRates = BodyProductionStep.computeNetRatesPerSec(before, state)
        val oldBudget = ThrottleCalculator.computeBodyBudget(before, state)
        for (action in everyAction(state)) {
            val effect = ActionPreview.of(state, BodyId.EARTH, action)
            val result = TestStates.send(state, action)
            if (effect == null) {
                assertNotNull("$action was previewed as impossible", TestStates.rejection(result))
                continue
            }
            assertNull("$action", TestStates.rejection(result))
            val after = result.state.body(BodyId.EARTH)
            val newRates = BodyProductionStep.computeNetRatesPerSec(after, result.state)
            val newBudget = ThrottleCalculator.computeBodyBudget(after, result.state)
            for (resource in ResourceType.entries) {
                val real = (newRates[resource] ?: 0.0) - (oldRates[resource] ?: 0.0)
                assertEquals("$action $resource", real, effect.rates[resource] ?: 0.0, delta)
            }
            assertEquals("$action", newBudget.powerRatio, effect.power.after, delta)
            val more = CommonSilo.capacity(after.silo) - CommonSilo.capacity(before.silo)
            assertEquals("$action", more, effect.storage, delta)
            for (resource in ResourceType.entries) {
                val space = CommonSilo.spaceFor(after.silo, resource) - CommonSilo.spaceFor(before.silo, resource)
                assertEquals("$action $resource", space, effect.space[resource] ?: 0.0, delta)
            }
            assertEquals("$action", newBudget.sparePower, effect.sparePower.after, delta)
            for (id in newBudget.districts.keys) {
                val shown = effect.temperature[id]?.after ?: oldBudget.districts.getValue(id).temperature
                assertEquals("$action $id", newBudget.districts.getValue(id).temperature, shown, delta)
            }
            for ((id, change) in effect.heat) {
                assertEquals("$action $id", newBudget.districts.getValue(id).thermalRatio, change.after, delta)
            }
        }
    }

    @Test
    fun `previewing changes nothing`() {
        val state = TestStates.populated()
        val copy = SaveCodec.encode(state)
        everyAction(state).forEach { ActionPreview.of(state, BodyId.EARTH, it) }
        assertEquals(copy, SaveCodec.encode(state))
    }

    @Test
    fun `advice can always be carried out and always helps, even on a full planet`() {
        val pool =
            listOf(
                ModuleType.SOLAR_ARRAY,
                ModuleType.ORE_EXTRACTOR,
                ModuleType.ALLOY_SMELTER,
                ModuleType.COMPONENT_FAB,
                ModuleType.HULL_SHIPYARD,
                ModuleType.RADIATOR_FIN
            )
        var rng = 99L
        var checked = 0
        repeat(400) {
            val modules =
                (0 until Districts.padCount(BodyId.EARTH)).mapNotNull { pad ->
                    val (roll, next) = DeterministicRng.nextDouble(rng)
                    rng = next
                    // A quarter of the pads stay empty in even rounds; odd rounds are full.
                    val slots = if (it % 2 == 0) pool.size * 4 / 3 else pool.size
                    pool.getOrNull((roll * slots).toInt())?.let { type -> pad to type }
                }
            val body = TestStates.body(BodyId.EARTH, *modules.toTypedArray(), stock = rich, level = 1 + it % 12)
            val state = TestStates.stateWith(body)
            val advice = BottleneckAdvisor.advise(body, state)
            val action = advice?.action
            if (action != null) {
                checked += 1
                val result = TestStates.send(state, action)
                if (advice.affordable) assertNull("$advice", TestStates.rejection(result))
                assertNotNull("$advice", ActionPreview.of(state, BodyId.EARTH, action))
                val problem = advice.problem
                if (advice.affordable && (problem is Problem.LowPower || problem is Problem.Overheating)) {
                    assertTrue("$advice", severity(result.state, problem) > severity(state, problem))
                }
            }
        }
        assertTrue("only $checked cases had advice", checked > 100)
    }

    private fun severity(
        state: GameState,
        problem: Problem
    ): Double {
        val budget = ThrottleCalculator.computeBodyBudget(state.body(BodyId.EARTH), state)
        return when (problem) {
            is Problem.Overheating -> budget.districts.getValue(problem.district).thermalRatio
            else -> budget.powerRatio
        }
    }

    @Test
    fun `following the advice settles instead of going round in circles`() {
        var state =
            TestStates.stateWith(
                TestStates.body(
                    BodyId.EARTH,
                    *List(16) { it to ModuleType.entries[it % 6] }.toTypedArray(),
                    stock = ResourceType.entries.associateWith { 1e9 },
                    level = 3
                )
            )
        repeat(200) {
            val advice = BottleneckAdvisor.advise(state.body(BodyId.EARTH), state)
            val action = advice?.action ?: return
            state = TestStates.send(state, action).state
        }
        throw AssertionError(
            "still advising after 200 steps: ${BottleneckAdvisor.advise(state.body(BodyId.EARTH), state)}"
        )
    }

    @Test
    fun `a fixed planet gets no advice`() {
        val start = SimulationEngine.createInitialState()
        assertNull(BottleneckAdvisor.advise(start.body(BodyId.EARTH), start))
    }

    @Test
    fun `upgrade or build new is only asked while a pad is free`() {
        val full =
            TestStates.stateWith(
                TestStates.body(BodyId.EARTH, *List(16) { it to ModuleType.ORE_EXTRACTOR }.toTypedArray(), stock = rich)
            )
        assertNull(ActionPreview.growthChoice(full, BodyId.EARTH, 0))
        val roomy =
            TestStates.stateWith(
                TestStates.body(
                    BodyId.EARTH,
                    0 to ModuleType.ORE_EXTRACTOR,
                    9 to ModuleType.SOLAR_ARRAY,
                    10 to ModuleType.SOLAR_ARRAY,
                    stock = rich,
                    level = 9
                )
            )
        assertEquals(GrowthChoice.BUILD_NEW, ActionPreview.growthChoice(roomy, BodyId.EARTH, 0))
    }

    @Test
    fun `an overheated factory is never told to grow`() {
        val smelters = List(4) { it + 4 to ModuleType.ALLOY_SMELTER }
        val panels = List(4) { it + 9 to ModuleType.SOLAR_ARRAY }
        val body = TestStates.body(BodyId.EARTH, *(smelters + panels).toTypedArray(), stock = rich, level = 9)
        val hot = TestStates.stateWith(body)
        assertTrue(ThrottleCalculator.computeBodyBudget(body, hot).throttleFor(DistrictId.EARTH_FOUNDRY_ROW) < 1.0)
        assertNull(ActionPreview.growthChoice(hot, BodyId.EARTH, 4))
    }

    @Test
    fun `the goal walks along the road to space`() {
        var state = SimulationEngine.createInitialState()
        assertEquals(Goal.BuildFirst(ModuleType.ORE_EXTRACTOR), GoalTracker.current(state))
        val build = SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR)
        val smelter = SimInputEvent.BuildModule(BodyId.EARTH, 2, ModuleType.ALLOY_SMELTER)
        state = TestStates.send(state, build, smelter).state
        val goal = GoalTracker.current(state) as Goal.OpenDistrict
        assertEquals(DistrictId.EARTH_FOUNDRY_ROW, goal.district)
        assertTrue(goal.progress in 0.0..1.0)
        assertTrue(GoalTracker.current(TestStates.populated()) is Goal.ReachLevel)
    }
}
