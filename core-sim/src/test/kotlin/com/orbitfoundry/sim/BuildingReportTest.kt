package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the panel of a building says about it has to be what the simulation does. */
class BuildingReportTest {
    private val delta = 1e-6
    private val earth = BodyId.EARTH

    private fun reports(state: GameState) =
        state.body(earth).pads.mapNotNull { pad -> BuildingReport.of(state, earth, pad.index)?.let { pad to it } }

    @Test
    fun `all buildings together are the planet`() {
        for (level in listOf(1, 4, 12)) {
            val state = TestStates.populated(level)
            val reports = reports(state).map { it.second }
            val budget = ThrottleCalculator.computeBodyBudget(state.body(earth), state)
            assertEquals(budget.powerProduced, reports.sumOf { it.powerMade }, delta)
            assertEquals(budget.powerDemand, reports.sumOf { it.powerUsed }, delta)
            val rates = BodyProductionStep.computeNetRatesPerSec(state.body(earth), state)
            for (resource in ResourceType.entries) {
                val net = reports.sumOf { (it.made[resource] ?: 0.0) - (it.used[resource] ?: 0.0) }
                assertEquals("$resource", rates[resource] ?: 0.0, net, delta)
            }
        }
    }

    @Test
    fun `the heat of a building is what taking it down would save`() {
        val state = TestStates.populated()
        for ((pad, report) in reports(state)) {
            val district = checkNotNull(Districts.districtOf(earth, pad.index))
            val gone = ActionPreview.of(state, earth, SimInputEvent.DismantleModule(earth, pad.index))
            val change = checkNotNull(gone).temperature[district] ?: continue
            assertEquals("${pad.activeType}", change.before, report.temperature.after, delta)
            assertEquals("${pad.activeType}", change.after, report.temperature.before, delta)
        }
    }

    @Test
    fun `what is promised before a building goes is what happens`() {
        val state = TestStates.populated()
        val before = state.body(earth)
        for (pad in before.builtPads()) {
            val report = checkNotNull(RemovalReport.of(state, earth, pad.index))
            val gone =
                ActionProcessor.processEvent(
                    state,
                    SimInputEvent.DismantleModule(earth, pad.index),
                    mutableListOf()
                )
            val after = gone.body(earth)
            for (resource in ResourceType.entries) {
                val back = after.stock(resource) - before.stock(resource)
                assertEquals("$resource", back, report.refund[resource] ?: 0.0, delta)
            }
            val budget = ThrottleCalculator.computeBodyBudget(after, gone)
            assertEquals(budget.powerProduced, report.powerMade.after, delta)
            assertEquals(budget.powerDemand, report.powerNeeded.after, delta)
            val rates = BodyProductionStep.observedRatesPerSec(after.copy(stockpiles = before.stockpiles), gone)
            for ((resource, change) in report.rates) {
                assertEquals("$resource", rates[resource] ?: 0.0, change.after, delta)
            }
        }
        val free = before.pads.first { it.activeType == null }
        assertNull(RemovalReport.of(state, earth, free.index))
    }

    @Test
    fun `the numbers after an upgrade are those the building then has`() {
        val state = TestStates.populated()
        for ((pad, before) in reports(state)) {
            val raise = SimInputEvent.UpgradeModule(earth, pad.index)
            val promised = checkNotNull(checkNotNull(ActionPreview.of(state, earth, raise)).building)
            val pads = state.body(earth).pads.map { if (it.index == pad.index) it.copy(level = it.level + 1) else it }
            val raised = state.withBody(state.body(earth).copy(pads = pads))
            assertEquals("${pad.activeType}", BuildingReport.of(raised, earth, pad.index), promised)
            assertTrue(promised.powerUsed >= before.powerUsed)
        }
    }

    @Test
    fun `a building says what it waits for`() {
        val power = 9 to ModuleType.SOLAR_ARRAY
        val hungry = TestStates.stateWith(TestStates.body(earth, power, 4 to ModuleType.ALLOY_SMELTER))
        val smelter = checkNotNull(BuildingReport.of(hungry, earth, 4))
        assertEquals(WaitReason.MATERIALS, smelter.waitsFor)
        assertEquals(0.0, smelter.made.getValue(ResourceType.ALLOYS), delta)
        assertTrue(smelter.possible.getValue(ResourceType.ALLOYS) > 0.0)

        val body = TestStates.body(earth, power, 1 to ModuleType.ORE_EXTRACTOR)
        val space = CommonSilo.spaceFor(body.silo, ResourceType.ORE)
        val full = TestStates.stateWith(body.copy(stockpiles = mapOf(ResourceType.ORE to space)))
        assertEquals(WaitReason.SPACE, checkNotNull(BuildingReport.of(full, earth, 1)).waitsFor)
        assertNull(checkNotNull(BuildingReport.of(TestStates.stateWith(body), earth, 1)).waitsFor)
    }

    @Test
    fun `an empty pad and a closed building have nothing to say`() {
        val body = TestStates.body(earth, 1 to ModuleType.ORE_EXTRACTOR)
        assertNull(BuildingReport.of(TestStates.stateWith(body), earth, 0))
        val closed = body.copy(pads = body.pads.map { it.copy(refitSec = 60.0) })
        assertNull(BuildingReport.of(TestStates.stateWith(closed), earth, 1))
    }
}
