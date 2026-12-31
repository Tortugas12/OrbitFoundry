package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DistrictRulesTest {
    private val delta = 1e-9
    private val rich = ResourceType.entries.associateWith { 100_000.0 }

    private fun earth(vararg modules: Pair<Int, ModuleType>) = TestStates.body(BodyId.EARTH, *modules, stock = rich)

    @Test
    fun `heat stays in the district that makes it`() {
        val body =
            earth(4 to ModuleType.ALLOY_SMELTER, 5 to ModuleType.COMPONENT_FAB, 6 to ModuleType.HULL_SHIPYARD)
        val budget = ThrottleCalculator.computeBodyBudget(body, TestStates.stateWith(body))
        assertEquals(listOf(DistrictId.EARTH_FOUNDRY_ROW), budget.hotDistricts)
        assertEquals(1.0, budget.districts.getValue(DistrictId.EARTH_QUARRY).thermalThrottle, delta)
    }

    @Test
    fun `a radiator only cools its own district`() {
        fun ratio(radiatorPad: Int): Double {
            val body =
                earth(
                    4 to ModuleType.ALLOY_SMELTER,
                    5 to ModuleType.HULL_SHIPYARD,
                    radiatorPad to ModuleType.RADIATOR_FIN
                )
            val budget = ThrottleCalculator.computeBodyBudget(body, TestStates.stateWith(body))
            return budget.districts.getValue(DistrictId.EARTH_FOUNDRY_ROW).thermalRatio
        }
        assertTrue(ratio(radiatorPad = 6) >= 1.0)
        assertTrue(ratio(radiatorPad = 1) < 1.0)
    }

    @Test
    fun `power is shared by the whole planet`() {
        val body = earth(9 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR)
        assertTrue(ThrottleCalculator.computeBodyBudget(body, TestStates.stateWith(body)).powerRatio > 1.0)
    }

    @Test
    fun `any building may stand anywhere and a fitting district pays a bonus`() {
        val home = earth(0 to ModuleType.ORE_EXTRACTOR)
        val away = earth(4 to ModuleType.ORE_EXTRACTOR)
        assertEquals(Districts.FIT_BONUS, DistrictLinks.fitBonus(home, 0), delta)
        assertEquals(0.0, DistrictLinks.fitBonus(away, 4), delta)
        assertTrue(
            (BodyProductionStep.computeNetRatesPerSec(away, TestStates.stateWith(away))[ResourceType.ORE] ?: 0.0) > 0
        )
    }

    @Test
    fun `a supplier counts once per input and only within the district`() {
        val one = earth(4 to ModuleType.ALLOY_SMELTER, 5 to ModuleType.ORE_EXTRACTOR)
        val two = earth(4 to ModuleType.ALLOY_SMELTER, 5 to ModuleType.ORE_EXTRACTOR, 6 to ModuleType.ORE_EXTRACTOR)
        val apart = earth(4 to ModuleType.ALLOY_SMELTER, 1 to ModuleType.ORE_EXTRACTOR)
        assertEquals(0.30, DistrictLinks.supplyBonus(one, 4), delta)
        assertEquals(DistrictLinks.supplyBonus(one, 4), DistrictLinks.supplyBonus(two, 4), delta)
        assertEquals(2, DistrictLinks.linksFor(two, 4).size)
        assertEquals(0.0, DistrictLinks.supplyBonus(apart, 4), delta)
    }

    @Test
    fun `districts open in order and only when paid for`() {
        val fresh = SimulationEngine.createInitialState()
        assertEquals(DistrictId.EARTH_FOUNDRY_ROW, Districts.nextToOpen(fresh.body(BodyId.EARTH))?.id)
        val tooEarly = TestStates.send(fresh, SimInputEvent.OpenDistrict(DistrictId.EARTH_POWER_RIDGE))
        assertEquals(RejectionReason.DISTRICT_LOCKED, TestStates.rejection(tooEarly))
        val tooPoor = TestStates.send(fresh, SimInputEvent.OpenDistrict(DistrictId.EARTH_FOUNDRY_ROW))
        assertEquals(RejectionReason.INSUFFICIENT_RESOURCES, TestStates.rejection(tooPoor))
        val build = SimInputEvent.BuildModule(BodyId.EARTH, 4, ModuleType.ORE_EXTRACTOR)
        assertEquals(RejectionReason.DISTRICT_LOCKED, TestStates.rejection(TestStates.send(fresh, build)))

        val funded = fresh.withBody(fresh.body(BodyId.EARTH).copy(stockpiles = rich))
        val opened = TestStates.send(funded, SimInputEvent.OpenDistrict(DistrictId.EARTH_FOUNDRY_ROW), build)
        assertNull(TestStates.rejection(opened))
        assertTrue(opened.state.body(BodyId.EARTH).isPadOpen(4))
        assertFalse(opened.state.body(BodyId.EARTH).isPadOpen(9))
    }

    @Test
    fun `moving is free and keeps levels, also when two buildings trade places`() {
        val body = TestStates.body(BodyId.EARTH, 0 to ModuleType.SOLAR_ARRAY, 4 to ModuleType.ALLOY_SMELTER, level = 7)
        val moved = TestStates.send(TestStates.stateWith(body), SimInputEvent.MoveModule(BodyId.EARTH, 0, 4)).state
        val earth = moved.body(BodyId.EARTH)
        assertEquals(ModuleType.SOLAR_ARRAY to 7, earth.pads[4].moduleType to earth.pads[4].level)
        assertEquals(ModuleType.ALLOY_SMELTER to 7, earth.pads[0].moduleType to earth.pads[0].level)
        assertEquals(body.stockpiles, earth.stockpiles)
        assertTrue(earth.pads.withIndex().all { (index, pad) -> pad.index == index })
    }

    @Test
    fun `every level is worth having`() {
        for (level in 1 until Catalog.MAX_LEVEL) {
            assertTrue(Catalog.outputScale(level + 1) > Catalog.outputScale(level))
            // More made per unit of power and heat with every level.
            val now = Catalog.outputScale(level) / Catalog.demandScale(level)
            val next = Catalog.outputScale(level + 1) / Catalog.demandScale(level + 1)
            assertTrue("level ${level + 1}", next >= now - delta)
        }
    }
}
