package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One silo in the middle, split between the resources the way the player likes. */
class CommonSiloTest {
    private val delta = 1e-6
    private val ore = ResourceType.ORE
    private val alloys = ResourceType.ALLOYS
    private val components = ResourceType.COMPONENTS

    private fun earth(state: GameState) = state.body(BodyId.EARTH)

    private fun space(
        body: BodyState,
        resource: ResourceType
    ) = CommonSilo.spaceFor(body.silo, resource)

    private fun factory(
        silo: SiloState,
        stock: Map<ResourceType, Double>,
        vararg modules: Pair<Int, ModuleType>
    ) = TestStates.body(BodyId.EARTH, *modules, stock = stock).copy(silo = silo)

    private fun assign(vararg shares: Pair<ResourceType, Double>) =
        SiloInputEvent.AssignSpace(BodyId.EARTH, shares.toMap())

    @Test
    fun `a new game splits a hundred thousand evenly between ore and alloys`() {
        val body = earth(SimulationEngine.createInitialState())
        assertEquals(listOf(ore, alloys), body.silo.known)
        assertEquals(50_000.0, space(body, ore), delta)
        assertEquals(50_000.0, space(body, alloys), delta)
    }

    private fun afterFab(stock: Map<ResourceType, Double>): BodyState {
        val build = SimInputEvent.BuildModule(BodyId.EARTH, 5, ModuleType.COMPONENT_FAB)
        return earth(TestStates.send(TestStates.stateWith(factory(CommonSilo.start, stock)), build).state)
    }

    @Test
    fun `a new product gets space that nobody needs, and is made right away`() {
        val built = afterFab(mapOf(alloys to 5_000.0))
        assertTrue(space(built, components) >= 100_000.0 / 6 - 1.0)
        assertTrue(CommonSilo.isValid(built.silo))
        val powered = built.pads.map { if (it.index == 0) Pad(0, ModuleType.SOLAR_ARRAY, level = 5) else it }
        val later = SimulationEngine.step(TestStates.stateWith(built.copy(pads = powered)), 60.0).state
        assertTrue(earth(later).stock(components) > 0.0)
    }

    @Test
    fun `a new product gets space in a full silo too, and no goods are lost`() {
        val cost = Catalog.moduleCostForLevel(ModuleType.COMPONENT_FAB, 1)
        val built = afterFab(mapOf(ore to 50_000.0, alloys to 50_000.0))
        assertTrue(space(built, components) >= 5_000.0 - delta)
        assertTrue(CommonSilo.isValid(built.silo))
        val later = earth(SimulationEngine.step(TestStates.stateWith(built), 60.0).state)
        for (resource in listOf(ore, alloys)) {
            assertEquals(50_000.0 - (cost[resource] ?: 0.0), built.stock(resource), delta)
            assertTrue(later.stock(resource) >= built.stock(resource) - 1_000.0)
        }
    }

    @Test
    fun `a second factory leaves the space as the player set it`() {
        val silo = SiloState(level = 1, shares = mapOf(ore to 0.5, alloys to 0.5, components to 0.0))
        val body = factory(silo, mapOf(alloys to 5_000.0), 4 to ModuleType.COMPONENT_FAB)
        val build = SimInputEvent.BuildModule(BodyId.EARTH, 5, ModuleType.COMPONENT_FAB)
        assertEquals(silo, earth(TestStates.send(TestStates.stateWith(body), build).state).silo)
    }

    @Test
    fun `a factory without space for its product waits and uses nothing up`() {
        val silo = CommonSilo.withPlacesFor(CommonSilo.start, listOf(components))
        val pads = arrayOf(0 to ModuleType.SOLAR_ARRAY, 5 to ModuleType.COMPONENT_FAB)
        val state = TestStates.stateWith(factory(silo, mapOf(alloys to 5_000.0), *pads))
        val later = SimulationEngine.step(state, 60.0).state
        assertEquals(5_000.0, earth(later).stock(alloys), delta)
        assertEquals(0.0, BodyProductionStep.activity(earth(state), state).getValue(5), delta)
        val advice = checkNotNull(BottleneckAdvisor.advise(earth(state), state))
        assertEquals(Problem.NoSpace(components), advice.problem)
        val fixed = TestStates.send(state, checkNotNull(advice.action)).state
        assertTrue(space(earth(fixed), components) > 30_000.0)
        assertTrue(earth(SimulationEngine.step(fixed, 60.0).state).stock(components) > 0.0)
    }

    @Test
    fun `without space for its product a factory makes just what the next one takes`() {
        val shares = mapOf(ore to 0.0, alloys to 1.0)
        val pads =
            arrayOf(0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR, 2 to ModuleType.ALLOY_SMELTER)
        val body = factory(SiloState(level = 1, shares = shares), emptyMap(), *pads)
        val grown = body.pads.map { if (it.index == 1) it.copy(level = 12) else it }
        val state = TestStates.stateWith(body.copy(pads = grown))
        val loads = BodyProductionStep.workloads(earth(state), state).associateBy { it.padIndex }
        val roomy = TestStates.stateWith(earth(state).copy(silo = CommonSilo.start))
        val free = BodyProductionStep.workloads(earth(roomy), roomy).associateBy { it.padIndex }
        val taken = loads.getValue(2).used.getValue(ore)
        assertEquals("the smelter runs at full speed", free.getValue(2).used.getValue(ore), taken, delta)
        assertEquals("the extractor slows down to match", taken, loads.getValue(1).made.getValue(ore), delta)
        assertTrue(taken < free.getValue(1).made.getValue(ore))
        assertTrue("no nagging", BottleneckAdvisor.advise(earth(state), state)?.problem != Problem.NoSpace(ore))
        val away = earth(OfflineCatchUpEngine.simulateOffline(state, 3_600L).state)
        var watched = state
        repeat(3_600) { watched = SimulationEngine.step(watched, 1.0, pace = OfflineCatchUpEngine.AWAY_PACE).state }
        assertEquals(0.0, away.stock(ore), delta)
        assertTrue(away.stock(alloys) > 100.0)
        assertEquals(earth(watched).stock(alloys), away.stock(alloys), away.stock(alloys) * 0.02)
    }

    @Test
    fun `at any size of the silo, making room for free comes before a bigger silo`() {
        val pads = arrayOf(0 to ModuleType.SOLAR_ARRAY, 5 to ModuleType.COMPONENT_FAB)
        for (level in 1 until Catalog.MAX_LEVEL) {
            val silo = CommonSilo.withPlacesFor(CommonSilo.start.copy(level = level), listOf(components))
            val state = TestStates.stateWith(factory(silo, mapOf(ore to 1e4, alloys to 1e4), *pads))
            val advice = checkNotNull(BottleneckAdvisor.advise(earth(state), state))
            assertTrue("level $level: $advice", advice.action is SiloInputEvent.AssignSpace)
        }
    }

    @Test
    fun `when nobody can spare any space, a bigger silo is the way out`() {
        val silo = CommonSilo.withPlacesFor(CommonSilo.start, listOf(components))
        val pads = arrayOf(0 to ModuleType.SOLAR_ARRAY, 5 to ModuleType.COMPONENT_FAB)
        val state = TestStates.stateWith(factory(silo, mapOf(ore to 5e4, alloys to 5e4), *pads))
        val advice = checkNotNull(BottleneckAdvisor.advise(earth(state), state))
        assertEquals(SiloInputEvent.Upgrade(BodyId.EARTH), advice.action)
    }

    @Test
    fun `a factory with a full store stops eating its materials`() {
        val stock = mapOf(ore to 20_000.0, alloys to 50_000.0)
        val pads = arrayOf(0 to ModuleType.SOLAR_ARRAY, 4 to ModuleType.ALLOY_SMELTER)
        val state = TestStates.stateWith(factory(CommonSilo.start, stock, *pads))
        val later = OfflineCatchUpEngine.simulateOffline(state, 3_600L).state
        assertEquals(20_000.0, earth(later).stock(ore), delta)
        assertEquals(50_000.0, earth(later).stock(alloys), delta)
    }

    @Test
    fun `a full store still passes on what the next factory takes`() {
        val silo = SiloState(level = 1, shares = CommonSilo.evenShares(listOf(ore, alloys, components)))
        val full = space(factory(silo, emptyMap()), alloys)
        val pads =
            arrayOf(
                0 to ModuleType.SOLAR_ARRAY,
                1 to ModuleType.SOLAR_ARRAY,
                4 to ModuleType.ALLOY_SMELTER,
                5 to ModuleType.COMPONENT_FAB
            )
        val state = TestStates.stateWith(factory(silo, mapOf(ore to 20_000.0, alloys to full), *pads))
        val later = OfflineCatchUpEngine.simulateOffline(state, 3_600L).state
        assertEquals(full, earth(later).stock(alloys), delta)
        assertTrue(earth(later).stock(components) > 100.0)
        var watched = state
        repeat(3_600) { watched = SimulationEngine.step(watched, 1.0, pace = OfflineCatchUpEngine.AWAY_PACE).state }
        for (resource in ResourceType.entries) {
            val away = earth(later).stock(resource)
            assertEquals("$resource", earth(watched).stock(resource), away, 1.0 + away * 0.02)
        }
    }

    @Test
    fun `less space throws out what no longer fits and tells so beforehand`() {
        val body = factory(CommonSilo.start, mapOf(ore to 30_000.0, alloys to 60_000.0))
        val state = TestStates.stateWith(body)
        val less = assign(ore to 0.2, alloys to 0.8)
        val lost = CommonSilo.lostWith(body, less.shares)
        assertEquals(setOf(ore), lost.keys)
        assertEquals(10_000.0, lost.getValue(ore), 1.0)
        val after = earth(TestStates.send(state, less).state)
        assertEquals(20_000.0, after.stock(ore), 1.0)
        // Refunds may lie above the space. They stay as long as nobody makes that space smaller.
        assertEquals(60_000.0, after.stock(alloys), delta)
    }

    @Test
    fun `the player decides from which loss on to be asked`() {
        val body = factory(CommonSilo.start, mapOf(ore to 30_000.0))

        fun asksAt(loss: Double) =
            LossWarning.entries.filter {
                val share = (30_000.0 - loss) / CommonSilo.START_CAPACITY
                CommonSilo.isWorthAsking(body, mapOf(ore to share, alloys to 1.0 - share), it)
            }
        assertEquals(emptyList<LossWarning>(), asksAt(0.0))
        assertEquals(listOf(LossWarning.ALWAYS), asksAt(50.0))
        assertEquals(listOf(LossWarning.ALWAYS, LossWarning.TINY), asksAt(500.0))
        assertEquals(LossWarning.entries - LossWarning.NEVER, asksAt(20_000.0))
    }

    @Test
    fun `impossible splits are refused`() {
        val state = SimulationEngine.createInitialState()
        val wrong =
            listOf(
                assign(ore to 0.6, alloys to 0.6),
                assign(ore to -0.1, alloys to 0.5),
                assign(ore to Double.NaN, alloys to 0.5),
                assign(ore to 0.5),
                assign(ore to 0.3, alloys to 0.5),
                assign(ore to 0.5, alloys to 0.2, components to 0.2)
            )
        for (event in wrong) {
            val result = TestStates.send(state, event)
            assertEquals("$event", RejectionReason.INVALID_SPLIT, TestStates.rejection(result))
            assertEquals(earth(state), earth(result.state))
        }
    }

    @Test
    fun `a bigger silo keeps the split and gives everyone more`() {
        val state = TestStates.stateWith(factory(CommonSilo.start, mapOf(ore to 9_000.0, alloys to 9_000.0)))
        val upgrade = SiloInputEvent.Upgrade(BodyId.EARTH)
        val result = TestStates.send(state, upgrade)
        assertNull(TestStates.rejection(result))
        assertEquals(65_000.0, space(earth(result.state), ore), delta)
        assertEquals(65_000.0, space(earth(result.state), alloys), delta)
        val top = earth(state).copy(silo = CommonSilo.start.copy(level = Catalog.MAX_LEVEL))
        val refused = TestStates.send(state.withBody(top), upgrade)
        assertEquals(RejectionReason.MAX_LEVEL_REACHED, TestStates.rejection(refused))
    }

    @Test
    fun `everything there is can be paid for out of a silo of the same level`() {
        for (level in 1 until Catalog.MAX_LEVEL) {
            val total = CommonSilo.capacity(SiloState(level = level))
            val buildings = ModuleType.entries.map { Catalog.moduleCostForLevel(it, level + 1) }
            for (price in buildings + CommonSilo.costForLevel(level + 1)) assertTrue(
                "level $level: $price",
                price.values.sum() <= total
            )
        }
    }

    @Test
    fun `the silo picks a version at level 5 like any building`() {
        val stock = ResourceType.entries.associateWith { 9_000.0 }
        val pick = SiloInputEvent.ChooseVersion(BodyId.EARTH, EvolutionOption.SECOND)
        val small = TestStates.stateWith(factory(CommonSilo.start, stock))
        assertEquals(RejectionReason.CHOICE_NOT_OPEN, TestStates.rejection(TestStates.send(small, pick)))
        val state = TestStates.stateWith(factory(CommonSilo.start.copy(level = 5), stock))
        val depot = TestStates.send(state, pick).state
        assertTrue(Evolutions.hasPerk(earth(depot), EvolutionPerk.BIGGER_SUPPLIES))
        assertEquals(9_000.0 - CommonSilo.versionFee.getValue(ore), earth(depot).stock(ore), delta)
        val changed = TestStates.send(depot, pick.copy(option = EvolutionOption.FIRST)).state
        assertTrue(earth(changed).silo.isRefitting)
        val done = OfflineCatchUpEngine.simulateOffline(changed, 600L).state
        assertEquals(CommonSilo.capacity(earth(state).silo) * 1.6, CommonSilo.capacity(earth(done).silo), delta)
    }

    @Test
    fun `room is only ever made out of space nobody needs`() {
        val silo = SiloState(level = 1, shares = CommonSilo.evenShares(listOf(ore, alloys)) + (components to 0.0))
        val state = TestStates.stateWith(factory(silo, mapOf(ore to 49_000.0, alloys to 10_000.0)))
        val split = checkNotNull(StoragePlanner.makeRoom(earth(state), state, components, 33_000.0))
        assertTrue(CommonSilo.lostWith(earth(state), split.shares).isEmpty())
        assertEquals(33_000.0, space(earth(TestStates.send(state, split).state), components), 1.0)
        val full = TestStates.stateWith(factory(silo, mapOf(ore to 50_000.0, alloys to 50_000.0)))
        assertNull(StoragePlanner.makeRoom(earth(full), full, components, 33_000.0))
    }
}
