package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShippingTest {
    private val delta = 1e-6
    private val alloys = CargoKey(BodyId.MOON, ResourceType.ALLOYS)
    private val helium = CargoKey(BodyId.EARTH, ResourceType.HELIUM3)

    /** Nothing is made anywhere, so every change comes from shipping. */
    private fun quiet(
        earthStock: Map<ResourceType, Double> = ResourceType.entries.associateWith { 20_000.0 },
        moonStock: Map<ResourceType, Double> = emptyMap()
    ): GameState =
        TestStates.populated().let { state ->
            state
                .withBody(TestStates.body(BodyId.EARTH, 14 to ModuleType.LAUNCH_PAD, stock = earthStock))
                .withBody(TestStates.body(BodyId.MOON, 0 to ModuleType.SOLAR_ARRAY, stock = moonStock))
                .copy(journey = JourneyState(state.journey.projects + (ProjectId.FUSION to ProjectState())))
        }

    private fun total(
        state: GameState,
        resource: ResourceType
    ): Double =
        state.bodies.values.sumOf { it.stock(resource) } +
            state.shuttles.filter { it.resource == resource }.sumOf { it.amount }

    @Test
    fun `ships bring what is asked for and nothing gets lost on the way`() {
        val start = quiet()
        val later = OfflineCatchUpEngine.simulateOffline(start, 3_600L).state
        assertTrue(later.body(BodyId.MOON).stock(ResourceType.ALLOYS) > 0.0)
        assertTrue(later.body(BodyId.MOON).stock(ResourceType.COMPONENTS) > 0.0)
        for (resource in ResourceType.entries - ResourceType.FUEL) {
            assertEquals("$resource", total(start, resource), total(later, resource), delta)
        }
        assertTrue("ships need fuel", total(later, ResourceType.FUEL) < total(start, ResourceType.FUEL))
    }

    @Test
    fun `a ship without room waits with the rest of its load`() {
        val start = quiet()
        val space = CommonSilo.spaceFor(start.body(BodyId.MOON).silo, ResourceType.ALLOYS)
        val ship = ShuttleInFlight("a", BodyId.EARTH, BodyId.MOON, ResourceType.ALLOYS, 500.0, 120.0, 30.0)
        val nearlyFull = start.body(BodyId.MOON).copy(stockpiles = mapOf(ResourceType.ALLOYS to space - 200.0))
        val grounded = start.withBody(TestStates.body(BodyId.EARTH)).withBody(nearlyFull).copy(shuttles = listOf(ship))
        val waiting = OfflineCatchUpEngine.simulateOffline(grounded, 3_600L).state
        assertEquals(300.0, waiting.shuttles.single().amount, delta)
        assertEquals(space, waiting.body(BodyId.MOON).stock(ResourceType.ALLOYS), delta)
        val roomy = waiting.withBody(waiting.body(BodyId.MOON).copy(stockpiles = emptyMap()))
        val landed = SimulationEngine.step(roomy, 1.0)
        assertTrue(landed.state.shuttles.isEmpty())
        assertTrue(landed.emittedEvents.any { it is SimEmittedEvent.ShuttleDelivered })
        assertEquals(300.0, landed.state.body(BodyId.MOON).stock(ResourceType.ALLOYS), delta)
    }

    @Test
    fun `the player decides what goes first and what stays`() {
        val start = quiet()
        for (key in Shipping.requests(start).map { it.key }) {
            val chosen = TestStates.send(start, SimInputEvent.SendFirst(key)).state
            assertEquals(key, Shipping.requests(chosen).first().key)
            val flown = SimulationEngine.step(chosen, 1.0).state
            assertEquals(key.resource, flown.shuttles.single().resource)
        }
        val paused = TestStates.send(start, SimInputEvent.PauseCargo(alloys, isPaused = true)).state
        val later = OfflineCatchUpEngine.simulateOffline(paused, 3_600L).state
        assertEquals(0.0, later.body(BodyId.MOON).stock(ResourceType.ALLOYS), delta)
        val again = TestStates.send(paused, SimInputEvent.SendFirst(alloys)).state
        assertFalse(Shipping.requests(again).first().isPaused)
    }

    @Test
    fun `ships leave a project what it waits for, unless the player says otherwise`() {
        val price = Projects.def(ProjectId.MARS_LANDING).deliveries.first()
        val nearly = price.mapValues { it.value - 1.0 }
        val calm = quiet(earthStock = nearly + (ResourceType.FUEL to 20_000.0))
        val waiting = JourneyState(calm.journey.projects + (ProjectId.FUSION to ProjectState(3, isDone = true)))
        val start = calm.copy(journey = JourneyState(waiting.projects + (ProjectId.MARS_LANDING to ProjectState())))
        assertEquals(ProjectId.MARS_LANDING, Projects.current(start, BodyId.EARTH))
        assertTrue(SimulationEngine.step(start, 1.0).state.shuttles.none { it.resource == ResourceType.ALLOYS })
        val chosen = TestStates.send(start, SimInputEvent.SendFirst(alloys)).state
        assertEquals(ResourceType.ALLOYS, SimulationEngine.step(chosen, 1.0).state.shuttles.single().resource)
    }

    @Test
    fun `what a project waits for goes before everything else the player has not chosen`() {
        val start = TestStates.send(SimulationEngine.createInitialState(), SimInputEvent.EnterCode("DYSON")).state
        val belt = start.body(BodyId.BELT)
        val hulls = belt.copy(stockpiles = belt.stockpiles + (ResourceType.HULLS to 0.0))
        val last = Projects.def(ProjectId.DYSON_RING).deliveries.size - 1
        val ring = ProjectId.DYSON_RING to ProjectState(delivered = last)
        val state = start.withBody(hulls).copy(journey = JourneyState(start.journey.projects + ring))
        val key = CargoKey(BodyId.BELT, ResourceType.HULLS)
        assertEquals(key, Shipping.requests(state).first().key)
        // Once enough of it is there, it is scarcity that counts again.
        val needed = Projects.nextDelivery(state, ProjectId.DYSON_RING)?.get(ResourceType.HULLS) ?: 0.0
        val stocked = state.withBody(belt.copy(stockpiles = belt.stockpiles + (ResourceType.HULLS to needed)))
        val poor = stocked.body(BodyId.MOON).let { it.copy(stockpiles = it.stockpiles + (ResourceType.HULLS to 0.0)) }
        val other = Shipping.requests(stocked.withBody(poor)).firstOrNull { it.key.resource == ResourceType.HULLS }
        assertTrue("$other", other == null || other.key != key)
    }

    @Test
    fun `a world keeps most of its own goods and never asks for more than it has space for`() {
        val start = quiet(earthStock = mapOf(ResourceType.ALLOYS to 100.0, ResourceType.FUEL to 1_000.0))
        val flown = SimulationEngine.step(start, 1.0).state
        assertTrue(flown.body(BodyId.EARTH).stock(ResourceType.ALLOYS) >= 75.0)
        val moon = start.body(BodyId.MOON)
        val onlyOre = moon.silo.shares.mapValues { if (it.key == ResourceType.ORE) 1.0 else 0.0 }
        val full = start.withBody(moon.copy(silo = moon.silo.copy(shares = onlyOre)))
        assertTrue(Shipping.requests(full).none { it.key == alloys })
    }

    @Test
    fun `Earth asks for Helium-3 and for nothing it can make itself`() {
        val start = quiet(earthStock = emptyMap())
        assertEquals(listOf(helium), Shipping.requests(start).map { it.key }.filter { it.target == BodyId.EARTH })
    }

    @Test
    fun `without a launch pad or a second world nothing flies`() {
        val alone = SimulationEngine.createInitialState()
        assertTrue(Shipping.requests(alone).isEmpty())
        val grounded = quiet().withBody(TestStates.body(BodyId.EARTH, stock = mapOf(ResourceType.ALLOYS to 9_000.0)))
        assertTrue(OfflineCatchUpEngine.simulateOffline(grounded, 3_600L).state.shuttles.isEmpty())
    }
}
