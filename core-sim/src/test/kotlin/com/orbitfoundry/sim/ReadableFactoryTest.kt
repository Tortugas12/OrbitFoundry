package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Power, temperature, activity and traffic as the player sees them. */
class ReadableFactoryTest {
    private val delta = 1e-6

    private fun earth(
        vararg modules: Pair<Int, ModuleType>,
        stock: Map<ResourceType, Double> = emptyMap(),
        level: Int = 1
    ) = TestStates.body(BodyId.EARTH, *modules, stock = stock, level = level)

    private fun activity(body: BodyState) = BodyProductionStep.activity(body, TestStates.stateWith(body))

    @Test
    fun `the target zone ends exactly where a district starts to slow down`() {
        assertEquals(70.0, Temperature.of(BodyId.EARTH, 0.0, 10.0), delta)
        assertEquals(Temperature.zoneTop(BodyId.EARTH), Temperature.of(BodyId.EARTH, 25.0, 25.0), delta)
        for (level in 1..25) {
            val body = earth(4 to ModuleType.ALLOY_SMELTER, 5 to ModuleType.RADIATOR_FIN, level = level)
            for (district in ThrottleCalculator.computeBodyBudget(body, TestStates.stateWith(body)).districts.values) {
                assertEquals(district.isHot, district.temperature > Temperature.zoneTop(BodyId.EARTH) + delta)
            }
        }
    }

    @Test
    fun `temperatures read the same in both units`() {
        assertEquals(120L, Temperature.degrees(120.0, TemperatureUnit.FAHRENHEIT))
        assertEquals(49L, Temperature.degrees(120.0, TemperatureUnit.CELSIUS))
        assertEquals(0L, Temperature.degrees(32.0, TemperatureUnit.CELSIUS))
    }

    @Test
    fun `power is shown in megawatts that add up`() {
        val mode = NumberFormatMode.SHORT_SUFFIX
        assertEquals("+94.4 MW", NumberFormatter.formatPower(94.44, mode))
        assertEquals("-6 MW", NumberFormatter.formatPower(-6.0, mode))
        assertEquals("0 MW", NumberFormatter.formatPower(-0.01, mode))
        assertEquals("+1.24 GW", NumberFormatter.formatPower(1_240.0, mode))
        // The card shows the step that the number in the top bar makes, not the exact one.
        assertEquals(0.0, NumberFormatter.shownPowerChange(Change(94.44, 94.36)), delta)
        assertEquals(-0.1, NumberFormatter.shownPowerChange(Change(94.36, 94.34)), delta)
    }

    @Test
    fun `a building stands still without materials and slows down when it is hot`() {
        val hungry = earth(0 to ModuleType.SOLAR_ARRAY, 4 to ModuleType.ALLOY_SMELTER)
        assertEquals(0.0, activity(hungry).getValue(4), delta)
        val plenty = mapOf(ResourceType.ORE to 1e4)
        val fed = earth(0 to ModuleType.SOLAR_ARRAY, 4 to ModuleType.ALLOY_SMELTER, stock = plenty)
        assertEquals(1.0, activity(fed).getValue(4), delta)
        assertEquals(1.0, activity(fed).getValue(0), delta)
        val dark = earth(4 to ModuleType.ALLOY_SMELTER, stock = plenty)
        assertEquals(ThrottleCalculator.THROTTLE_MIN_FLOOR, activity(dark).getValue(4), delta)
        val full = earth(0 to ModuleType.SOLAR_ARRAY, 1 to ModuleType.ORE_EXTRACTOR)
        val cap = ThrottleCalculator.effectiveStorageCap(full)
        assertEquals(1.0, activity(full).getValue(1), delta)
        assertEquals(0.0, activity(full.copy(stockpiles = mapOf(ResourceType.ORE to cap))).getValue(1), delta)
    }

    @Test
    fun `every building that needs goods is supplied from somewhere that makes them`() {
        val body = TestStates.populated().body(BodyId.EARTH)
        val flows = GoodsFlows.of(body)
        for (flow in flows) {
            val maker = Catalog.moduleDef(checkNotNull(body.pads[flow.fromPad].activeType))
            val user = Catalog.moduleDef(checkNotNull(body.pads[flow.toPad].activeType))
            assertTrue(flow.resource in maker.outputsPerSec && flow.resource in user.inputsPerSec)
        }
        val users = body.builtPads().filter { Catalog.moduleDef(checkNotNull(it.activeType)).inputsPerSec.isNotEmpty() }
        assertEquals(users.map { it.index }.toSet(), flows.map { it.toPad }.toSet())
        val linked = DistrictLinks.linksFor(body, 5).map { it.supplierIndex }
        assertEquals(linked, flows.filter { it.toPad == 5 }.map { it.fromPad })
        val low = GoodsFlows.of(TestStates.populated(level = 1).body(BodyId.EARTH)).sumOf { it.volume }
        val high = GoodsFlows.of(TestStates.populated(level = 20).body(BodyId.EARTH)).sumOf { it.volume }
        assertTrue(high > low)
    }
}
