package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EvolutionTest {
    private val delta = 1e-6
    private val rich = ResourceType.entries.associateWith { 1e6 }
    private val drilled = JourneyState(mapOf(ProjectId.BETTER_DRILLING to ProjectState(2, isDone = true)))

    private fun earthWith(
        vararg modules: Pair<Int, ModuleType>,
        level: Int = 10
    ): GameState =
        TestStates.stateWith(TestStates.body(BodyId.EARTH, *modules, stock = rich, level = level))
            .copy(journey = drilled)

    private fun choose(
        pad: Int,
        tier: EvolutionTier,
        option: EvolutionOption
    ) = SimInputEvent.ChooseEvolution(BodyId.EARTH, pad, tier, option)

    private fun choices(type: ModuleType): List<Pair<EvolutionTier, EvolutionOption>> =
        EvolutionTier.entries.flatMap { tier ->
            EvolutionOption.entries.filter { Evolutions.of(type, tier, it) != null }.map { tier to it }
        }

    @Test
    fun `every card shows exactly what the choice then does`() {
        for (type in ModuleType.entries) {
            for ((tier, option) in choices(type)) {
                val start =
                    earthWith(1 to type, 2 to ModuleType.ALLOY_SMELTER, 9 to ModuleType.SOLAR_ARRAY)
                val effect = checkNotNull(ActionPreview.of(start, BodyId.EARTH, choose(1, tier, option)))
                val result = TestStates.send(start, choose(1, tier, option))
                assertNull("$type $tier $option", TestStates.rejection(result))
                val earth = result.state.body(BodyId.EARTH)
                val budget = ThrottleCalculator.computeBodyBudget(earth, result.state)
                val rates = BodyProductionStep.computeNetRatesPerSec(earth, result.state)
                val old = BodyProductionStep.computeNetRatesPerSec(start.body(BodyId.EARTH), start)
                assertEquals(budget.sparePower, effect.sparePower.after, delta)
                for (resource in ResourceType.entries) {
                    val real = (rates[resource] ?: 0.0) - (old[resource] ?: 0.0)
                    assertEquals("$type $resource", real, effect.rates[resource] ?: 0.0, delta)
                }
            }
        }
    }

    @Test
    fun `the fee is the same at every level and never comes back`() {
        val type = ModuleType.ALLOY_SMELTER
        val fee = Evolutions.fee(type, EvolutionTier.VERSION)
        for (level in listOf(5, 14, 25)) {
            val start = earthWith(4 to type, level = level)
            val event = choose(4, EvolutionTier.VERSION, EvolutionOption.FIRST)
            assertEquals(fee, ActionProcessor.costOf(start, event))
            val chosen = TestStates.send(start, event, SimInputEvent.DismantleModule(BodyId.EARTH, 4)).state
            for ((resource, amount) in fee) {
                assertEquals(rich.getValue(resource) - amount, chosen.body(BodyId.EARTH).stock(resource), delta)
            }
        }
    }

    @Test
    fun `tearing down and building again loses the choice, moving keeps it`() {
        val start = earthWith(4 to ModuleType.ALLOY_SMELTER)
        val chosen =
            TestStates.send(start, choose(4, EvolutionTier.VERSION, EvolutionOption.SECOND)).state
        val moved = TestStates.send(chosen, SimInputEvent.MoveModule(BodyId.EARTH, 4, 9)).state
        assertEquals(EvolutionOption.SECOND, moved.body(BodyId.EARTH).pads[9].version)
        val raised = TestStates.send(chosen, SimInputEvent.UpgradeModule(BodyId.EARTH, 4)).state
        assertEquals(EvolutionOption.SECOND, raised.body(BodyId.EARTH).pads[4].version)
        val rebuilt =
            TestStates.send(
                chosen,
                SimInputEvent.DismantleModule(BodyId.EARTH, 4),
                SimInputEvent.BuildModule(BodyId.EARTH, 4, ModuleType.ALLOY_SMELTER)
            ).state
        assertNull(rebuilt.body(BodyId.EARTH).pads[4].version)
    }

    @Test
    fun `only a change of mind closes the building, for ten minutes online and away`() {
        val first = choose(1, EvolutionTier.VERSION, EvolutionOption.FIRST)
        val start = TestStates.send(earthWith(1 to ModuleType.ORE_EXTRACTOR, 9 to ModuleType.SOLAR_ARRAY), first).state
        assertEquals(0.0, start.body(BodyId.EARTH).pads[1].refitSec, delta)
        val changed = TestStates.send(start, choose(1, EvolutionTier.VERSION, EvolutionOption.SECOND)).state
        var online = changed
        repeat(599) { online = SimulationEngine.step(online, 1.0).state }
        val ore = changed.body(BodyId.EARTH).stock(ResourceType.ORE)
        assertTrue(online.body(BodyId.EARTH).pads[1].isRefitting)
        online = SimulationEngine.step(online, 1.0, shuttlesFly = false).state
        val away = OfflineCatchUpEngine.simulateOffline(changed, 600).state
        for (state in listOf(online, away)) assertEquals(0.0, state.body(BodyId.EARTH).pads[1].refitSec, delta)
        assertEquals(ore, away.body(BodyId.EARTH).stock(ResourceType.ORE), delta)
    }

    @Test
    fun `a choice needs its level, its knowledge and a new answer`() {
        val version = choose(1, EvolutionTier.VERSION, EvolutionOption.FIRST)
        val specialty = choose(1, EvolutionTier.SPECIALTY, EvolutionOption.FIRST)
        val young = earthWith(1 to ModuleType.ORE_EXTRACTOR, level = 4)
        val ready = earthWith(1 to ModuleType.ORE_EXTRACTOR, level = 5)
        val unaware = ready.copy(journey = JourneyState())
        val poor = ready.withBody(ready.body(BodyId.EARTH).copy(stockpiles = emptyMap()))
        val done = TestStates.send(ready, version).state
        val refused =
            listOf(young to version, ready to specialty, unaware to version, done to version)
                .map { (state, event) -> TestStates.rejection(TestStates.send(state, event)) }
        assertTrue("$refused", refused.all { it == RejectionReason.CHOICE_NOT_OPEN })
        assertEquals(RejectionReason.INSUFFICIENT_RESOURCES, TestStates.rejection(TestStates.send(poor, version)))
        // Not choosing never stops a building from growing.
        assertNull(TestStates.rejection(TestStates.send(ready, SimInputEvent.UpgradeModule(BodyId.EARTH, 1))))
    }

    /** Alloys per second of three smelters with the same version, next to [others]. */
    private fun output(
        option: EvolutionOption,
        vararg others: Pair<Int, ModuleType>
    ): Double {
        val smelters = (4..6).map { it to ModuleType.ALLOY_SMELTER }
        val plain = earthWith(*smelters.toTypedArray(), *others)
        val state =
            smelters.fold(plain) { now, (pad, _) ->
                TestStates.send(now, choose(pad, EvolutionTier.VERSION, option)).state
            }
        return BodyProductionStep.computeNetRatesPerSec(state.body(BodyId.EARTH), state).getValue(ResourceType.ALLOYS)
    }

    @Test
    fun `neither version is best everywhere`() {
        val solar = (9..12).map { it to ModuleType.SOLAR_ARRAY }.toTypedArray()
        val radiators = (7..8).map { it to ModuleType.RADIATOR_FIN }.toTypedArray()
        val littlePower = arrayOf(9 to ModuleType.SOLAR_ARRAY, *radiators)
        val hot = output(EvolutionOption.FIRST, *solar) to output(EvolutionOption.SECOND, *solar)
        val dark = output(EvolutionOption.FIRST, *littlePower) to output(EvolutionOption.SECOND, *littlePower)
        assertTrue("with power but no cooling: $hot", hot.second > hot.first)
        assertTrue("with cooling but no power: $dark", dark.first > dark.second)
    }

    @Test
    fun `every option changes something and no two are the same`() {
        for (type in ModuleType.entries) {
            for (tier in EvolutionTier.entries) {
                val pair = EvolutionOption.entries.map { Evolutions.of(type, tier, it) }
                if (pair.all { it == null }) continue
                assertNotEquals("$type $tier", pair[0], pair[1])
                assertTrue("$type $tier", pair.none { it == null || it == Evolution() })
            }
        }
    }

    @Test
    fun `a heat pipe cools the other districts too`() {
        val start = earthWith(9 to ModuleType.RADIATOR_FIN, 4 to ModuleType.ALLOY_SMELTER)
        val piped = TestStates.send(start, choose(9, EvolutionTier.SPECIALTY, EvolutionOption.SECOND)).state

        fun cooling(state: GameState) =
            ThrottleCalculator.computeBodyBudget(state.body(BodyId.EARTH), state)
                .districts.getValue(DistrictId.EARTH_FOUNDRY_ROW).cooling
        assertTrue(cooling(piped) > cooling(start))
    }
}
