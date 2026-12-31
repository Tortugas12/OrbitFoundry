package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DysonMilestoneTest {
    private val initial = SimulationEngine.createInitialState(seed = 7L)

    private fun withSegments(count: Int): GameState = initial.copy(dyson = DysonState(segmentsCompleted = count))

    @Test
    fun eachMilestoneStartsExactlyAtItsShare() {
        for (milestone in DysonMilestone.entries) {
            assertTrue(!milestone.isReached(DysonState(segmentsCompleted = milestone.percent - 1)))
            assertTrue(milestone.isReached(DysonState(segmentsCompleted = milestone.percent)))
        }
        assertEquals(DysonMilestone.FIRST_LIGHT, DysonMilestones.next(DysonState()))
        assertNull(DysonMilestones.next(DysonState(segmentsCompleted = 75)))
    }

    @Test
    fun milestonesRaiseSolarPowerThenOutputThenPayload() {
        val earth = initial.bodies.getValue(BodyId.EARTH)

        fun solar(segments: Int) = ThrottleCalculator.computeBodyBudget(earth, withSegments(segments)).powerProduced
        assertEquals(1.0 + DysonMilestones.SOLAR_BONUS, solar(10) / solar(9), 1e-9)

        fun output(segments: Int) = BodyProductionStep.globalProductionMultiplier(withSegments(segments))
        assertEquals(1.0 + DysonMilestones.POWER_BEAM_OUTPUT_BONUS, output(25) / output(24), 1e-9)
        assertEquals(1.0 + DysonMilestones.FURNACE_OUTPUT_BONUS, output(75) / output(74), 1e-9)

        fun payload(segments: Int) = CargoLogisticsStep.payloadCapacity(earth, 40.0, withSegments(segments).dyson)
        assertEquals(1.0 + DysonMilestones.PAYLOAD_BONUS, payload(50) / payload(49), 1e-9)
    }

    @Test
    fun aDeliveryThatCrossesAMilestoneAnnouncesItOnceAndTheOfflineSummaryListsIt() {
        val oneSegment = Catalog.dysonSegmentCost()
        val silica = oneSegment.getValue(ResourceType.SILICA)
        val shuttle =
            ShuttleInFlight(
                id = "shuttle_1",
                routeId = "route_1",
                sourceBody = BodyId.MARS,
                destination = RouteDestination.DysonEscrow,
                resource = ResourceType.SILICA,
                amount = silica,
                totalDurationSec = 60.0,
                remainingSec = 30.0
            )
        val start =
            initial.copy(
                dyson = DysonState(segmentsCompleted = 9, escrow = oneSegment - ResourceType.SILICA),
                shuttles = listOf(shuttle)
            )
        val events = SimulationEngine.step(start, 60.0).emittedEvents
        assertEquals(
            listOf(SimEmittedEvent.DysonMilestoneReached(DysonMilestone.FIRST_LIGHT)),
            events.filterIsInstance<SimEmittedEvent.DysonMilestoneReached>()
        )
        val summary = OfflineCatchUpEngine.simulateOffline(start, 600L).summary
        assertEquals(listOf(DysonMilestone.FIRST_LIGHT), summary.milestonesReached)
    }
}
