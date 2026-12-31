package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyTest {
    private val delta = 1e-6
    private val rich = ResourceType.entries.associateWith { 1e6 }

    private fun stocked(vararg projects: Pair<ProjectId, ProjectState>): GameState =
        TestStates.stateWith(TestStates.body(BodyId.EARTH, 13 to ModuleType.FUEL_REFINERY, stock = rich))
            .copy(journey = JourneyState(projects.toMap()))

    @Test
    fun `ideas come from what the player does`() {
        val start = SimulationEngine.createInitialState()
        assertTrue(TestStates.send(start).state.journey.projects.isEmpty())
        val drills = TestStates.body(BodyId.EARTH, 1 to ModuleType.ORE_EXTRACTOR, level = 5)
        assertTrue(TestStates.send(TestStates.stateWith(drills)).state.journey.isKnown(ProjectId.BETTER_DRILLING))
        val fuel = TestStates.body(BodyId.EARTH, stock = mapOf(ResourceType.FUEL to 500.0))
        val result = TestStates.send(TestStates.stateWith(fuel))
        assertTrue(result.state.journey.isKnown(ProjectId.ENGINE_TEST_STAND))
        assertTrue(SimEmittedEvent.IdeaFound(ProjectId.ENGINE_TEST_STAND) in result.emittedEvents)
        val again = TestStates.send(result.state)
        assertTrue("an idea comes once", again.emittedEvents.none { it is SimEmittedEvent.IdeaFound })
    }

    @Test
    fun `the road leads from the first engine to the Moon`() {
        var state = TestStates.send(stocked()).state
        val done = mutableListOf<ProjectId>()
        while (true) {
            val current = Projects.current(state) ?: break
            val isReady = Projects.isReadyToLaunch(state, current)
            val event =
                if (isReady) SimInputEvent.LaunchProject(current) else SimInputEvent.DeliverToProject(current)
            val result = TestStates.send(state, event)
            assertNull("$event", TestStates.rejection(result))
            done += result.emittedEvents.filterIsInstance<SimEmittedEvent.ProjectDone>().map { it.projectId }
            state = result.state.withBody(result.state.body(BodyId.EARTH).copy(stockpiles = rich))
        }
        assertEquals(ProjectId.entries.filter { it <= ProjectId.MOON_LANDING } - ProjectId.BETTER_DRILLING, done)
    }

    @Test
    fun `a short flight costs nothing and the next one gets there`() {
        val full = Projects.def(ProjectId.TEST_ROCKET).deliveries.size
        val outcomes =
            (1L..60L).map { seed ->
                val ready = stocked(ProjectId.TEST_ROCKET to ProjectState(delivered = full)).copy(rngState = seed)
                val launch = SimInputEvent.LaunchProject(ProjectId.TEST_ROCKET)
                val first = TestStates.send(ready, launch).state
                assertEquals(ready.bodies, first.bodies)
                val reached = first.journey.isDone(ProjectId.TEST_ROCKET)
                if (!reached) {
                    assertTrue(TestStates.send(first, launch).state.journey.isDone(ProjectId.TEST_ROCKET))
                }
                reached
            }
        assertTrue("both happen", true in outcomes && false in outcomes)
    }

    @Test
    fun `nothing is delivered or launched out of turn`() {
        val fresh = SimulationEngine.createInitialState()
        val moon = ProjectId.MOON_LANDING
        val open = stocked(moon to ProjectState())
        val poor = open.withBody(open.body(BodyId.EARTH).copy(stockpiles = emptyMap()))
        val refused =
            mapOf(
                (fresh to SimInputEvent.DeliverToProject(moon)) to RejectionReason.PROJECT_NOT_READY,
                (open to SimInputEvent.LaunchProject(moon)) to RejectionReason.PROJECT_NOT_READY,
                (poor to SimInputEvent.DeliverToProject(moon)) to RejectionReason.INSUFFICIENT_RESOURCES
            )
        for ((case, reason) in refused) {
            val result = TestStates.send(case.first, case.second)
            assertEquals(reason, TestStates.rejection(result))
            assertEquals(case.first.bodies, result.state.bodies)
        }
    }

    @Test
    fun `a prototype yard makes projects cheaper`() {
        val yard = Pad(6, ModuleType.HULL_SHIPYARD, level = 10, specialty = EvolutionOption.SECOND)
        val plain = stocked(ProjectId.SATELLITE to ProjectState(delivered = 1))
        val earth = plain.body(BodyId.EARTH)
        val helped = plain.withBody(earth.copy(pads = earth.pads.map { if (it.index == yard.index) yard else it }))
        val price = Projects.nextDelivery(plain, ProjectId.SATELLITE).orEmpty().values.sum()
        assertEquals(price * 0.8, Projects.nextDelivery(helped, ProjectId.SATELLITE).orEmpty().values.sum(), 1.0)
        val paid = TestStates.send(helped, SimInputEvent.DeliverToProject(ProjectId.SATELLITE)).state
        assertEquals(price * 0.8, 1e6 - paid.body(BodyId.EARTH).stock(ResourceType.HULLS), 1.0)
    }

    @Test
    fun `overdrive pushes and heats one district only`() {
        val start = TestStates.populated()
        val district = DistrictId.EARTH_FOUNDRY_ROW
        val pushed = TestStates.send(start, SimInputEvent.TriggerOverdrive(district)).state
        assertTrue(Overdrive.isOn(pushed, district))

        fun budget(state: GameState) = ThrottleCalculator.computeBodyBudget(state.body(BodyId.EARTH), state).districts
        for ((id, before) in budget(start)) {
            val factor = if (id == district) Overdrive.HEAT_FACTOR else 1.0
            assertEquals("$id", before.heat * factor, budget(pushed).getValue(id).heat, delta)
        }
        val again = TestStates.send(pushed, SimInputEvent.TriggerOverdrive(DistrictId.EARTH_QUARRY))
        assertEquals(RejectionReason.OVERDRIVE_ON_COOLDOWN, TestStates.rejection(again))
        assertEquals(
            "advice looks past the push",
            BottleneckAdvisor.advise(start.body(BodyId.EARTH), start),
            BottleneckAdvisor.advise(pushed.body(BodyId.EARTH), pushed)
        )
        val over = SimulationEngine.step(pushed, 60.0).state
        assertFalse(over.overdrive.isActive)
    }

    @Test
    fun `the crew says every line once`() {
        val start = SimulationEngine.createInitialState()
        val first = TestStates.send(start)
        assertEquals(listOf(CrewLine.WELCOME), first.state.crew.lines)
        assertTrue(TestStates.send(first.state).emittedEvents.none { it is SimEmittedEvent.CrewSpoke })
        val player = CasualPlayer(PlayStyle.CARELESS, 2).also { it.play(10) }
        val said = player.state.crew.lines
        assertEquals("no line twice", said.distinct(), said)
        val missing = CrewLine.entries - said.toSet() - CrewLine.ROCKET_SHORT
        assertTrue("never said: $missing", missing.isEmpty())
    }

    @Test
    fun `a journey survives saving, and impossible ones are refused`() {
        val state = CasualPlayer(PlayStyle.GUIDED, 2).also { it.play(1) }.state
        assertEquals(state, SaveCodec.decode(SaveCodec.encode(state)))
        val broken = state.copy(journey = JourneyState(mapOf(ProjectId.SATELLITE to ProjectState(delivered = 99))))
        assertTrue(runCatching { SaveCodec.decode(SaveCodec.encode(broken)) }.isFailure)
        val behind = state.copy(journey = JourneyState())
        assertEquals(SaveDominance.LOCAL_DOMINATES, SaveCodec.compareDominance(state, behind))
    }
}
