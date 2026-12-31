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
        val cap = CommonSilo.spaceFor(full.silo, ResourceType.ORE)
        assertEquals(1.0, activity(full).getValue(1), delta)
        assertEquals(0.0, activity(full.copy(stockpiles = mapOf(ResourceType.ORE to cap))).getValue(1), delta)
    }

    @Test
    fun `within a district the makers feed the users, and only the rest travels by way of the silo`() {
        // The refinery stands elsewhere, so its ore comes from the silo.
        val pads =
            arrayOf(
                0 to ModuleType.SOLAR_ARRAY,
                1 to ModuleType.ORE_EXTRACTOR,
                2 to ModuleType.ALLOY_SMELTER,
                4 to ModuleType.ALLOY_SMELTER,
                13 to ModuleType.COMPONENT_FAB
            )
        val body = earth(*pads, stock = ResourceType.entries.associateWith { 1_000.0 })
        val state = TestStates.stateWith(body)
        val loads = BodyProductionStep.workloads(body, state).associateBy { it.padIndex }
        val routes = GoodsFlows.of(body, state)

        fun flow(
            from: Int?,
            to: Int?,
            resource: ResourceType
        ) = routes.singleOrNull { it.from == from && it.to == to && it.resource == resource }?.perSec ?: 0.0
        val dug = loads.getValue(1).made.getValue(ResourceType.ORE)
        val melted = loads.getValue(2).used.getValue(ResourceType.ORE)
        assertEquals(minOf(dug, melted), flow(1, 2, ResourceType.ORE), delta)
        assertEquals(maxOf(dug - melted, 0.0), flow(1, null, ResourceType.ORE), delta)
        assertEquals(maxOf(melted - dug, 0.0), flow(null, 2, ResourceType.ORE), delta)
        assertEquals("other districts go by way of the silo", 0.0, flow(1, 4, ResourceType.ORE), delta)
        assertTrue(flow(null, 4, ResourceType.ORE) > 0.0)
        assertTrue(flow(2, null, ResourceType.ALLOYS) > 0.0)
        assertTrue(flow(null, 13, ResourceType.ALLOYS) > 0.0)
        assertEquals(setOf(1, 2, 4, 13), GoodsFlows.connectedPads(body))
    }

    @Test
    fun `the belts carry exactly what is made and used`() {
        for (level in listOf(1, 4, 12)) {
            val state = TestStates.populated(level)
            val body = state.body(BodyId.EARTH)
            val routes = GoodsFlows.of(body, state)
            for (load in BodyProductionStep.workloads(body, state)) {
                for ((resource, amount) in load.made) {
                    val sent = routes.filter { it.from == load.padIndex && it.resource == resource }
                    assertEquals(amount, sent.sumOf { it.perSec }, delta)
                }
                for ((resource, amount) in load.used) {
                    val brought = routes.filter { it.to == load.padIndex && it.resource == resource }
                    assertEquals(amount, brought.sumOf { it.perSec }, delta)
                }
            }
        }
    }

    @Test
    fun `a building that is being refitted is off the belts`() {
        val body = TestStates.populated().body(BodyId.EARTH)
        val closed = body.copy(pads = body.pads.map { if (it.index == 5) it.copy(refitSec = 60.0) else it })
        val routes = GoodsFlows.of(closed, TestStates.stateWith(closed))
        assertTrue(routes.none { it.from == 5 || it.to == 5 })
        assertTrue(5 !in GoodsFlows.connectedPads(closed))
    }
}
