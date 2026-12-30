package com.orbitfoundry.sim

import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditRegressionTest {
    private val initial = SimulationEngine.createInitialState(seed = 7L)

    private fun GameState.withBody(
        id: BodyId,
        change: (BodyState) -> BodyState
    ): GameState = copy(bodies = bodies + (id to change(bodies.getValue(id))))

    private fun GameState.stock(
        id: BodyId,
        resource: ResourceType
    ): Double = bodies.getValue(id).stockpiles[resource] ?: 0.0

    private fun routeState(
        destination: RouteDestination,
        padLevel: Int = 1
    ): GameState =
        initial
            .withBody(BodyId.EARTH) { earth ->
                earth.copy(
                    slots = earth.slots.map { if (it.index == 1) RingSlot(1, ModuleType.LAUNCH_PAD, padLevel) else it },
                    stockpiles = mapOf(ResourceType.ALLOYS to 1_000.0, ResourceType.FUEL to 100.0)
                )
            }.copy(routes = listOf(CargoRoute("route_1", BodyId.EARTH, destination, ResourceType.ALLOYS, 40.0)))

    @Test
    fun throttleFactorIsTheWorseRatioClampedToTheFloor() {
        assertEquals(0.6, ThrottleCalculator.computeSoftThrottleFromRatio(0.6), 1e-9)
        assertEquals(ThrottleCalculator.THROTTLE_MIN_FLOOR, ThrottleCalculator.computeSoftThrottleFromRatio(0.1), 1e-9)
        assertEquals(1.0, ThrottleCalculator.computeSoftThrottleFromRatio(1.7), 1e-9)
    }

    @Test
    fun refundAboveStorageCapSurvivesFollowingTicks() {
        val cap = Catalog.BASE_STORAGE_CAP
        val full =
            initial.withBody(BodyId.EARTH) { it.copy(stockpiles = mapOf(ResourceType.ORE to cap)) }
        val dismantle = listOf(SimInputEvent.DismantleModule(BodyId.EARTH, 0))
        val refunded = SimulationEngine.step(full, 0.0, dismantle).state
        val afterTicks = OfflineCatchUpEngine.simulateOffline(refunded, 600L).state
        assertEquals(cap + 20.0, afterTicks.stock(BodyId.EARTH, ResourceType.ORE), 1e-6)
    }

    @Test
    fun productionStillStopsAtStorageCap() {
        val cap = Catalog.BASE_STORAGE_CAP
        val nearlyFull =
            initial.withBody(BodyId.EARTH) { earth ->
                earth.copy(
                    slots = earth.slots.map { if (it.index == 1) RingSlot(1, ModuleType.ORE_EXTRACTOR, 1) else it },
                    stockpiles = mapOf(ResourceType.ORE to cap - 1.0)
                )
            }
        assertEquals(cap, SimulationEngine.step(nearlyFull, 60.0).state.stock(BodyId.EARTH, ResourceType.ORE), 1e-6)
    }

    @Test
    fun completedDysonSphereStopsConsumingCargoAndFuel() {
        val done = routeState(RouteDestination.DysonEscrow).copy(dyson = DysonState(segmentsCompleted = 100))
        val after = OfflineCatchUpEngine.simulateOffline(done, 3_600L).state
        assertTrue(after.shuttles.isEmpty())
        assertEquals(1_000.0, after.stock(BodyId.EARTH, ResourceType.ALLOYS), 1e-6)
        assertEquals(100.0, after.stock(BodyId.EARTH, ResourceType.FUEL), 1e-6)
    }

    @Test
    fun dysonSegmentsNeedTheSpecialtyOfEveryOuterBody() {
        val specialties = Catalog.allBodies().mapNotNull { it.specialtyResource }.toSet()
        assertTrue(Catalog.dysonResources().containsAll(specialties))
    }

    @Test
    fun launchPadUpgradesRaiseShuttleCapacity() {
        val levelOne = SimulationEngine.step(routeState(RouteDestination.DysonEscrow, padLevel = 1), 1.0).state
        val levelThree = SimulationEngine.step(routeState(RouteDestination.DysonEscrow, padLevel = 3), 1.0).state
        assertEquals(40.0, levelOne.shuttles.single().amount, 1e-9)
        assertEquals(40.0 * Catalog.productionLevelScale(3), levelThree.shuttles.single().amount, 1e-9)
    }

    @Test
    fun editingARouteKeepsItsCooldownAndPausedState() {
        val launched = SimulationEngine.step(routeState(RouteDestination.DysonEscrow), 1.0).state
        val paused = SimulationEngine.step(launched, 0.0, listOf(SimInputEvent.ToggleRoute("route_1", false))).state
        val edit =
            SimInputEvent.CreateOrUpdateRoute(
                routeId = "route_1",
                sourceBody = BodyId.EARTH,
                destination = RouteDestination.DysonEscrow,
                resource = ResourceType.ALLOYS,
                batchSize = 80.0
            )
        val route = SimulationEngine.step(paused, 0.0, listOf(edit)).state.routes.single()
        assertEquals(80.0, route.batchSize, 1e-9)
        assertEquals(paused.routes.single().cooldownRemainingSec, route.cooldownRemainingSec, 1e-9)
        assertFalse(route.enabled)
    }

    @Test
    fun spendingStockOrJumpingDoesNotCauseAFalseCloudConflict() {
        val later = SimulationEngine.step(initial, 60.0).state
        val build = listOf(SimInputEvent.BuildModule(BodyId.EARTH, 1, ModuleType.ORE_EXTRACTOR))
        val spent = SimulationEngine.step(later, 1.0, build).state
        assertEquals(SaveDominance.LOCAL_DOMINATES, SaveCodec.compareDominance(spent, later))

        val finished = spent.copy(dyson = DysonState(segmentsCompleted = 100))
        val jumped = SimulationEngine.step(finished, 0.0, listOf(SimInputEvent.TriggerFtlJump)).state
        assertEquals(SaveDominance.LOCAL_DOMINATES, SaveCodec.compareDominance(jumped, finished))
        assertEquals(SaveDominance.CLOUD_DOMINATES, SaveCodec.compareDominance(finished, jumped))
    }

    @Test
    fun decodeRejectsStructurallyInvalidSavesWithSerializationException() {
        val broken =
            listOf(
                initial.copy(bodies = initial.bodies - BodyId.MARS),
                initial.withBody(BodyId.EARTH) { it.copy(slots = it.slots.drop(1)) },
                initial.withBody(BodyId.EARTH) { it.copy(stockpiles = mapOf(ResourceType.ORE to -5.0)) },
                initial.withBody(BodyId.EARTH) { earth ->
                    earth.copy(slots = earth.slots.map { it.copy(moduleType = ModuleType.SOLAR_ARRAY, level = 99) })
                }
            )
        for (state in broken) {
            assertThrows(SerializationException::class.java) { SaveCodec.decode(SaveCodec.encode(state)) }
        }
        for (raw in listOf("[]", "7", "", """{"schemaVersion": {}}""")) {
            assertThrows(SerializationException::class.java) { SaveCodec.decode(raw) }
        }
    }

    @Test
    fun roundingCarriesIntoTheNextUnit() {
        assertEquals("1M", NumberFormatter.format(999_960.0, NumberFormatMode.SHORT_SUFFIX))
        assertEquals("1e4", NumberFormatter.format(9_999.0, NumberFormatMode.SCIENTIFIC))
        assertEquals("0/s", NumberFormatter.formatRate(0.001, NumberFormatMode.SHORT_SUFFIX))
        assertEquals("0", NumberFormatter.format(-0.001, NumberFormatMode.SHORT_SUFFIX))
    }
}
