package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShippingTest {
    private val delta = 1e-6
    private val earthPad = 14

    /** Nothing is made anywhere, so every change comes from shipping. */
    private fun quiet(
        earthStock: Map<ResourceType, Double> = ResourceType.entries.associateWith { 20_000.0 },
        moonStock: Map<ResourceType, Double> = emptyMap()
    ): GameState =
        TestStates.populated().let { state ->
            state
                .withBody(TestStates.body(BodyId.EARTH, earthPad to ModuleType.LAUNCH_PAD, stock = earthStock))
                .withBody(TestStates.body(BodyId.MOON, 0 to ModuleType.SOLAR_ARRAY, stock = moonStock))
                .copy(journey = JourneyState(state.journey.projects + (ProjectId.FUSION to ProjectState())))
        }

    private fun total(
        state: GameState,
        resource: ResourceType
    ): Double =
        state.bodies.values.sumOf { it.stock(resource) } +
            state.shuttles.sumOf { it.effectiveCargo[resource] ?: 0.0 } +
            state.shipping.shipments.sumOf { shipment ->
                (shipment.loaded[resource] ?: 0.0) + if (resource == ResourceType.FUEL) shipment.fuelLoaded else 0.0
            }

    @Test
    fun `conveyors load mixed cargo and fuel per second and ship launches when full`() {
        val start = quiet()
        val manifest = mapOf(ResourceType.ALLOYS to 200.0, ResourceType.COMPONENTS to 100.0)
        val configured =
            TestStates.send(
                start,
                SimInputEvent.ConfigureShipment(BodyId.EARTH, earthPad, BodyId.MOON, manifest)
            ).state
        val pad = configured.body(BodyId.EARTH).pads[earthPad]
        val loadRates = Shipping.activeLoadRates(configured.body(BodyId.EARTH), pad, configured)
        assertTrue(loadRates[ResourceType.ALLOYS] ?: 0.0 > 0.0)
        assertTrue(loadRates[ResourceType.COMPONENTS] ?: 0.0 > 0.0)
        assertTrue(loadRates[ResourceType.FUEL] ?: 0.0 > 0.0)

        // Halfway through loading: cargo is partially aboard, nothing launched yet.
        val half = SimulationEngine.step(configured, 10.0).state
        val docked = checkNotNull(Shipping.shipmentAt(half, BodyId.EARTH, earthPad))
        assertTrue(docked.loadedTotal > 0.0)
        assertTrue(docked.loadedTotal < 300.0)
        assertTrue(docked.fuelLoaded > 0.0)
        assertTrue(half.shuttles.isEmpty())

        // After enough time, ship launches and delivers offline; total non-fuel resources are conserved.
        val later = OfflineCatchUpEngine.simulateOffline(half, 3_600L).state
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
        val ship =
            ShuttleInFlight(
                id = "a",
                source = BodyId.EARTH,
                target = BodyId.MOON,
                cargo = mapOf(ResourceType.ALLOYS to 500.0),
                totalSec = 120.0,
                remainingSec = 30.0
            )
        val nearlyFull = start.body(BodyId.MOON).copy(stockpiles = mapOf(ResourceType.ALLOYS to space - 200.0))
        val grounded = start.withBody(TestStates.body(BodyId.EARTH)).withBody(nearlyFull).copy(shuttles = listOf(ship))
        val waiting = OfflineCatchUpEngine.simulateOffline(grounded, 3_600L).state
        assertEquals(300.0, waiting.shuttles.single().effectiveCargo[ResourceType.ALLOYS] ?: 0.0, delta)
        assertEquals(space, waiting.body(BodyId.MOON).stock(ResourceType.ALLOYS), delta)
        val roomy = waiting.withBody(waiting.body(BodyId.MOON).copy(stockpiles = emptyMap()))
        val landed = SimulationEngine.step(roomy, 65.0)
        assertTrue(landed.state.shuttles.isEmpty())
        assertTrue(landed.emittedEvents.any { it is SimEmittedEvent.ShuttleDelivered })
        assertEquals(300.0, landed.state.body(BodyId.MOON).stock(ResourceType.ALLOYS), delta)
    }

    @Test
    fun `pause stops loading and launch now dispatches a partially loaded ship`() {
        val start = quiet()
        val manifest = mapOf(ResourceType.ALLOYS to 300.0)
        val configured =
            TestStates.send(
                start,
                SimInputEvent.ConfigureShipment(BodyId.EARTH, earthPad, BodyId.MOON, manifest)
            ).state
        val partial = SimulationEngine.step(configured, 10.0).state
        val loadedBefore = checkNotNull(Shipping.shipmentAt(partial, BodyId.EARTH, earthPad)).loadedTotal
        assertTrue(loadedBefore > 0.0)

        val paused = TestStates.send(partial, SimInputEvent.PauseShipment(BodyId.EARTH, earthPad, true)).state
        val stillPaused = SimulationEngine.step(paused, 30.0).state
        assertEquals(
            loadedBefore,
            checkNotNull(Shipping.shipmentAt(stillPaused, BodyId.EARTH, earthPad)).loadedTotal,
            delta
        )

        val launched = TestStates.send(stillPaused, SimInputEvent.LaunchShipmentNow(BodyId.EARTH, earthPad))
        assertEquals(1, launched.state.shuttles.size)
        assertEquals(loadedBefore, launched.state.shuttles.single().totalCargo, delta)
        assertEquals(earthPad, launched.state.shuttles.single().padIndex)
        assertEquals(0.0, checkNotNull(Shipping.shipmentAt(launched.state, BodyId.EARTH, earthPad)).loadedTotal, delta)
    }

    @Test
    fun `editing, clearing, or dismantling a Launch Pad refunds loaded cargo and fuel without loss`() {
        val start = quiet()
        val manifest = mapOf(ResourceType.ALLOYS to 200.0, ResourceType.COMPONENTS to 100.0)
        val configured =
            TestStates.send(
                start,
                SimInputEvent.ConfigureShipment(BodyId.EARTH, earthPad, BodyId.MOON, manifest)
            ).state
        val partial = SimulationEngine.step(configured, 10.0).state

        // Editing manifest to drop Components refunds loaded Components immediately.
        val alloysOnly = mapOf(ResourceType.ALLOYS to 200.0)
        val edited =
            TestStates.send(
                partial,
                SimInputEvent.ConfigureShipment(BodyId.EARTH, earthPad, BodyId.MOON, alloysOnly)
            ).state
        assertEquals(
            total(start, ResourceType.COMPONENTS),
            edited.body(BodyId.EARTH).stock(ResourceType.COMPONENTS),
            delta
        )
        val editedLoaded = checkNotNull(Shipping.shipmentAt(edited, BodyId.EARTH, earthPad))
        assertTrue((editedLoaded.loaded[ResourceType.ALLOYS] ?: 0.0) > 0.0)

        // Dismantling refunds all remaining loaded cargo & fuel and clears the shipment.
        val dismantled = TestStates.send(edited, SimInputEvent.DismantleModule(BodyId.EARTH, earthPad)).state
        assertNull(Shipping.shipmentAt(dismantled, BodyId.EARTH, earthPad))
        for (resource in ResourceType.entries) {
            val beforeStock = start.body(BodyId.EARTH).stock(resource)
            assertTrue(dismantled.body(BodyId.EARTH).stock(resource) >= beforeStock - delta)
        }
    }

    @Test
    fun `moving a Launch Pad keeps its shipment and loaded cargo`() {
        val start = quiet()
        val manifest = mapOf(ResourceType.ALLOYS to 200.0)
        val configured =
            TestStates.send(
                start,
                SimInputEvent.ConfigureShipment(BodyId.EARTH, earthPad, BodyId.MOON, manifest)
            ).state
        val partial = SimulationEngine.step(configured, 10.0).state
        val targetPad = 13
        val moved = TestStates.send(partial, SimInputEvent.MoveModule(BodyId.EARTH, earthPad, targetPad)).state
        assertNull(Shipping.shipmentAt(moved, BodyId.EARTH, earthPad))
        val after = Shipping.shipmentAt(moved, BodyId.EARTH, targetPad)
        assertNotNull(after)
        assertFalse(after?.loaded.isNullOrEmpty())
    }

    @Test
    fun `Launch Pad connects to conveyors and emits loading and unloading routes`() {
        val start = quiet()
        assertTrue(earthPad in GoodsFlows.connectedPads(start.body(BodyId.EARTH)))
        val configured =
            TestStates.send(
                start,
                SimInputEvent.ConfigureShipment(
                    BodyId.EARTH,
                    earthPad,
                    BodyId.MOON,
                    mapOf(ResourceType.ALLOYS to 200.0)
                )
            ).state
        val routes = GoodsFlows.of(configured.body(BodyId.EARTH), configured)
        assertTrue(routes.any { it.to == earthPad && it.resource == ResourceType.ALLOYS })
        assertTrue(routes.any { it.to == earthPad && it.resource == ResourceType.FUEL })
    }

    @Test
    fun `flight times scale by orbital distance and speed up at major Launch Pad milestones`() {
        val moonTime = MissionPlanner.baseFlightSec(BodyId.EARTH, BodyId.MOON)
        val marsTime = MissionPlanner.baseFlightSec(BodyId.EARTH, BodyId.MARS)
        val europaTime = MissionPlanner.baseFlightSec(BodyId.EARTH, BodyId.EUROPA)
        assertTrue(moonTime < marsTime)
        assertTrue(marsTime < europaTime)

        val lv1 = Pad(earthPad, ModuleType.LAUNCH_PAD, level = 1)
        val lv5 = Pad(earthPad, ModuleType.LAUNCH_PAD, level = 5)
        val lv10 = Pad(earthPad, ModuleType.LAUNCH_PAD, level = 10)
        val lv20 = Pad(earthPad, ModuleType.LAUNCH_PAD, level = 20)
        val t1 = MissionPlanner.flightTimeSec(BodyId.EARTH, BodyId.MARS, lv1)
        val t5 = MissionPlanner.flightTimeSec(BodyId.EARTH, BodyId.MARS, lv5)
        val t10 = MissionPlanner.flightTimeSec(BodyId.EARTH, BodyId.MARS, lv10)
        val t20 = MissionPlanner.flightTimeSec(BodyId.EARTH, BodyId.MARS, lv20)
        assertTrue(t5 < t1)
        assertTrue(t10 < t5)
        assertTrue(t20 < t10)
    }

    @Test
    fun `pad stays empty while ship is away and multi-trip mission completes automatically`() {
        val start = quiet()
        val cap = Shipping.cargoOf(start.body(BodyId.EARTH), start.body(BodyId.EARTH).pads[earthPad])
        val requested = mapOf(ResourceType.ALLOYS to cap * 1.5)
        val started =
            TestStates.send(
                start,
                SimInputEvent.ConfigureShipment(BodyId.EARTH, earthPad, BodyId.MOON, requested)
            ).state
        // Load & launch trip 1 (quiet() has no power plant, so 0.25 soft-throttle takes ~240s to load)
        val launched = SimulationEngine.step(started, 250.0).state
        assertEquals(1, launched.shuttles.size)
        assertFalse(launched.shuttles.single().isReturning)
        // While away, conveyors do not feed the empty pad.
        val pad = launched.body(BodyId.EARTH).pads[earthPad]
        assertTrue(Shipping.activeLoadRates(launched.body(BodyId.EARTH), pad, launched).isEmpty())
        assertTrue(MissionPlanner.padShipStatus(launched, BodyId.EARTH, earthPad) is PadShipStatus.Traveling)

        // After outbound flight, ship docks on destination Landing Pad and unloads over time.
        val unloading = SimulationEngine.step(launched, 100.0).state
        assertTrue(unloading.shuttles.single().isUnloading)
        assertTrue(MissionPlanner.padShipStatus(unloading, BodyId.EARTH, earthPad) is PadShipStatus.Unloading)

        // After timed unloading finishes, ship takes off to return home.
        val returning = SimulationEngine.step(unloading, 65.0).state
        assertTrue(returning.shuttles.single().isReturning)
        assertTrue(MissionPlanner.padShipStatus(returning, BodyId.EARTH, earthPad) is PadShipStatus.Returning)

        // After enough time, both trips deliver and the mission completes and stops.
        val done = OfflineCatchUpEngine.simulateOffline(returning, 1_800L).state
        assertNull(Shipping.shipmentAt(done, BodyId.EARTH, earthPad))
        assertTrue(done.shuttles.isEmpty())
        assertEquals(cap * 1.5, done.body(BodyId.MOON).stock(ResourceType.ALLOYS), 1.0)
    }

    @Test
    fun `cancelling mid-flight lets the ship deliver and return home before clearing`() {
        val start = quiet()
        val cap = Shipping.cargoOf(start.body(BodyId.EARTH), start.body(BodyId.EARTH).pads[earthPad])
        val started =
            TestStates.send(
                start,
                SimInputEvent.ConfigureShipment(
                    BodyId.EARTH,
                    earthPad,
                    BodyId.MOON,
                    mapOf(ResourceType.ALLOYS to cap * 3.0)
                )
            ).state
        val launched = SimulationEngine.step(started, 250.0).state
        val cancelled = TestStates.send(launched, SimInputEvent.ClearShipment(BodyId.EARTH, earthPad)).state
        assertTrue(checkNotNull(Shipping.shipmentAt(cancelled, BodyId.EARTH, earthPad)).isCancelling)
        val finished = OfflineCatchUpEngine.simulateOffline(cancelled, 600L).state
        assertNull(Shipping.shipmentAt(finished, BodyId.EARTH, earthPad))
        assertTrue(finished.shuttles.isEmpty())
        assertEquals(cap, finished.body(BodyId.MOON).stock(ResourceType.ALLOYS), 1.0)
    }
}
