package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DysonSphereTest {
    private val start = enter(SimulationEngine.createInitialState(), "DYSON")

    private fun enter(
        state: GameState,
        code: String
    ): GameState = TestStates.send(state, SimInputEvent.EnterCode(code)).state

    private fun known(state: GameState) = DysonSphere.parts.filter { state.journey.isKnown(it) }

    /** Everything a part takes is there right away. */
    private fun build(
        state: GameState,
        part: ProjectId
    ): GameState {
        val world = Projects.def(part).district.bodyId
        val rich = state.withBody(state.body(world).copy(stockpiles = ResourceType.entries.associateWith { 1e9 }))
        val paid =
            Projects.def(part).deliveries.fold(rich) { current, _ ->
                TestStates.send(current, SimInputEvent.DeliverToProject(part)).state
            }
        assertFalse("$part has to be sent off", paid.journey.isDone(part))
        return TestStates.send(paid, SimInputEvent.LaunchProject(part)).state
    }

    @Test
    fun `every world builds a part of its own material`() {
        val worlds = DysonSphere.parts.map { Projects.def(it).district.bodyId }.toSet()
        assertEquals(BodyId.entries.toSet(), worlds)
        for (part in DysonSphere.parts) {
            val world = Projects.def(part).district.bodyId
            if (world == BodyId.EARTH) continue
            val first = Projects.def(part).deliveries.first().keys.single()
            assertEquals("$part", listOf(world), Catalog.worldsOf(first).toList())
        }
    }

    @Test
    fun `the ring comes first, then three worlds work side by side, and the core comes last`() {
        assertEquals(listOf(ProjectId.DYSON_RING), known(start))
        var state = build(start, ProjectId.DYSON_RING)
        val side = listOf(ProjectId.DYSON_COLLECTOR, ProjectId.DYSON_SAIL, ProjectId.DYSON_COOLING)
        assertEquals(listOf(ProjectId.DYSON_RING) + side, known(state))
        for (part in side.reversed()) {
            assertFalse("too early after ${known(state)}", state.journey.isKnown(ProjectId.DYSON_STATION))
            state = build(state, part)
        }
        assertFalse(state.journey.isKnown(ProjectId.DYSON_CORE))
        state = build(state, ProjectId.DYSON_STATION)
        assertFalse(DysonSphere.isOn(state))
        state = build(state, ProjectId.DYSON_CORE)
        assertTrue(DysonSphere.isOn(state))
        assertEquals(DysonSphere.parts.toSet(), DysonSphere.built(state))
    }

    @Test
    fun `each part gives every world more power`() {
        for (world in BodyId.entries) {
            val body = start.body(world)
            val before = ThrottleCalculator.computeBodyBudget(body, start)
            val after = build(start, ProjectId.DYSON_RING)
            val now = ThrottleCalculator.computeBodyBudget(body, after)
            assertTrue("$world makes power", before.powerProduced > 0.0)
            assertEquals("$world", before.powerProduced * 1.1, now.powerProduced, 1e-6)
            assertEquals("$world needs no more", before.powerDemand, now.powerDemand, 1e-6)
        }
    }

    @Test
    fun `switching it on takes nothing away`() {
        val ready = enter(SimulationEngine.createInitialState(), "SPHERE")
        assertTrue(Projects.isReadyToLaunch(ready, ProjectId.DYSON_CORE))
        assertEquals(1.5, DysonSphere.powerFactor(ready), 1e-9)
        val on = TestStates.send(ready, SimInputEvent.LaunchProject(ProjectId.DYSON_CORE)).state
        assertEquals(1.6, DysonSphere.powerFactor(on), 1e-9)
        assertEquals(ready.bodies.mapValues { it.value.pads }, on.bodies.mapValues { it.value.pads })
        assertEquals(ready.knowledge, on.knowledge)
        assertTrue(CrewLine.SPHERE_ON in on.crew.lines)
        assertEquals(on, SaveCodec.decode(SaveCodec.encode(on)))
    }

    @Test
    fun `every world asks for what its part takes from elsewhere`() {
        val state = build(start, ProjectId.DYSON_RING)
        for (part in listOf(ProjectId.DYSON_COLLECTOR, ProjectId.DYSON_SAIL, ProjectId.DYSON_COOLING)) {
            val world = Projects.def(part).district.bodyId
            val goods = Projects.def(part).deliveries.flatMap { it.keys }.toSet()
            assertTrue("$world has room for $goods", state.body(world).silo.shares.keys.containsAll(goods))
        }
    }

    @Test
    fun `Europa runs well after the code`() {
        val europa = start.body(BodyId.EUROPA)
        assertTrue(europa.freePads().isEmpty())
        assertTrue(europa.pads.any { it.activeType == ModuleType.ORE_EXTRACTOR })
        val budget = ThrottleCalculator.computeBodyBudget(europa, start)
        val speeds = europa.openDistricts.associateWith { budget.throttleFor(it) to budget.districts[it]?.drillWork }
        assertTrue(
            "$speeds ${budget.powerRatio}",
            speeds.values.all {
                    (speed, drills) ->
                speed > 0.6 && drills != 0.0
            }
        )
    }
}
