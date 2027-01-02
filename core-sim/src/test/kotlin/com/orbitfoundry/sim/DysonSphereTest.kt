package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DysonSphereTest {
    private val start = enter(SimulationEngine.createInitialState(), "SUPERCONDUCTORS")
    private val stationed = enter(SimulationEngine.createInitialState(), "STATION")

    private fun enter(
        state: GameState,
        code: String
    ): GameState = TestStates.send(state, SimInputEvent.EnterCode(code)).state

    /** Stocks the Station Vault, builds the part for its full real-time duration, and deploys it. */
    private fun constructAndDeploy(
        state: GameState,
        part: ProjectId
    ): GameState {
        val stocked =
            state.copy(
                dysonStation =
                    state.dysonStation.copy(
                        vault = ActionProcessor.addMaps(state.dysonStation.vault, DysonSphere.partCost(part))
                    )
            )
        val started = TestStates.send(stocked, SimInputEvent.StartDysonPartBuild(part)).state
        assertEquals(part, started.dysonStation.activeBuild)
        val built = SimulationEngine.step(started, DysonSphere.buildDurationSec(part), shuttlesFly = false).state
        assertEquals(part, built.dysonStation.readyToDeploy)
        assertFalse("Bonus must not be active before cinematic deployment", built.journey.isDone(part))
        return TestStates.send(built, SimInputEvent.DeployDysonPart(part)).state
    }

    @Test
    fun `starter mission deploys the Solar Construction Station from Earth`() {
        assertFalse(start.dysonStation.deployed)
        assertTrue(start.journey.isKnown(ProjectId.DYSON_STATION_DEPLOY))
        val fullStock = ResourceType.entries.associateWith { 1e9 }
        val rich = start.withBody(start.body(BodyId.EARTH).copy(stockpiles = fullStock))
        val paid =
            Projects.def(ProjectId.DYSON_STATION_DEPLOY).deliveries.fold(rich) { current, _ ->
                TestStates.send(current, SimInputEvent.DeliverToProject(ProjectId.DYSON_STATION_DEPLOY)).state
            }
        val deployed = TestStates.send(paid, SimInputEvent.LaunchProject(ProjectId.DYSON_STATION_DEPLOY)).state
        assertTrue(deployed.dysonStation.deployed)
        assertTrue(DysonStation.isPartUnlocked(deployed, ProjectId.DYSON_RING))
    }

    @Test
    fun `every Dyson Sphere part requires materials from all five worlds`() {
        val fiveWorldGoods =
            setOf(
                ResourceType.ALLOYS,
                ResourceType.COMPONENTS,
                ResourceType.HULLS,
                ResourceType.HELIUM3,
                ResourceType.SILICA,
                ResourceType.TITANIUM,
                ResourceType.CRYO_ICE
            )
        for (part in DysonSphere.parts) {
            assertEquals("$part cost keys", fiveWorldGoods, DysonSphere.partCost(part).keys)
        }
    }

    @Test
    fun `the ring comes first, then three parts in any order, then control station and core`() {
        assertTrue(DysonStation.isPartUnlocked(stationed, ProjectId.DYSON_RING))
        assertFalse(DysonStation.isPartUnlocked(stationed, ProjectId.DYSON_COLLECTOR))
        var state = constructAndDeploy(stationed, ProjectId.DYSON_RING)
        val side = listOf(ProjectId.DYSON_COLLECTOR, ProjectId.DYSON_SAIL, ProjectId.DYSON_COOLING)
        for (part in side) assertTrue(DysonStation.isPartUnlocked(state, part))
        for (part in side.reversed()) {
            assertFalse(DysonStation.isPartUnlocked(state, ProjectId.DYSON_STATION))
            state = constructAndDeploy(state, part)
        }
        assertTrue(DysonStation.isPartUnlocked(state, ProjectId.DYSON_STATION))
        assertFalse(DysonStation.isPartUnlocked(state, ProjectId.DYSON_CORE))
        state = constructAndDeploy(state, ProjectId.DYSON_STATION)
        assertFalse(DysonSphere.isOn(state))
        state = constructAndDeploy(state, ProjectId.DYSON_CORE)
        assertTrue(DysonSphere.isOn(state))
        assertEquals(DysonSphere.parts.toSet(), DysonSphere.built(state))
    }

    @Test
    fun `each of the six parts activates its unique empire-wide perk only after deployment`() {
        val base = stationed
        assertEquals(1.0, DysonSphere.miningFactor(base), 1e-9)
        assertEquals(1.0, DysonSphere.powerFactor(base), 1e-9)
        assertEquals(1.0, DysonSphere.craftingFactor(base), 1e-9)
        assertEquals(1.0, DysonSphere.powerDemandFactor(base), 1e-9)
        assertEquals(1.0, DysonSphere.shippingSpeedFactor(base), 1e-9)

        val s1 = constructAndDeploy(base, ProjectId.DYSON_RING)
        assertEquals(1.25, DysonSphere.miningFactor(s1), 1e-9)

        val s2 = constructAndDeploy(s1, ProjectId.DYSON_COLLECTOR)
        assertEquals(1.35, DysonSphere.powerFactor(s2), 1e-9)

        val s3 = constructAndDeploy(s2, ProjectId.DYSON_SAIL)
        assertEquals(1.25, DysonSphere.craftingFactor(s3), 1e-9)

        val s4 = constructAndDeploy(s3, ProjectId.DYSON_COOLING)
        assertEquals(0.75, DysonSphere.powerDemandFactor(s4), 1e-9)

        val s5 = constructAndDeploy(s4, ProjectId.DYSON_STATION)
        assertEquals(1.40, DysonSphere.shippingSpeedFactor(s5), 1e-9)
        assertEquals(1.40, DysonSphere.shippingCapacityFactor(s5), 1e-9)

        val s6 = constructAndDeploy(s5, ProjectId.DYSON_CORE)
        assertEquals(2.35, DysonSphere.powerFactor(s6), 1e-9)
        assertEquals(1.5625, DysonSphere.miningFactor(s6), 1e-9)
        assertEquals(1.5625, DysonSphere.craftingFactor(s6), 1e-9)
    }

    @Test
    fun `cargo rockets ship materials to the Solar Construction Station vault`() {
        val earth = stationed.body(BodyId.EARTH)
        val padIndex = earth.pads.first { it.activeType == ModuleType.LAUNCH_PAD }.index
        val emptyVault = stationed.copy(dysonStation = stationed.dysonStation.copy(vault = emptyMap()))
        val configured =
            TestStates.send(
                emptyVault,
                SimInputEvent.ConfigureShipment(
                    bodyId = BodyId.EARTH,
                    padIndex = padIndex,
                    target = BodyId.EARTH,
                    manifest = mapOf(ResourceType.ALLOYS to 500.0),
                    toDysonStation = true
                )
            ).state
        assertEquals(1, DysonStation.activeMissions(configured).size)
        var afterTrip = configured
        repeat(60) { afterTrip = SimulationEngine.step(afterTrip, 10.0, shuttlesFly = false).state }
        assertTrue("Station vault received alloys", afterTrip.dysonStation.stock(ResourceType.ALLOYS) >= 499.0)
    }

    @Test
    fun `step-by-step cheat codes prepare each Dyson part ready to deploy without pre-activating its perk`() {
        val codes =
            listOf(
                "RING" to ProjectId.DYSON_RING,
                "COLLECTOR" to ProjectId.DYSON_COLLECTOR,
                "SAIL" to ProjectId.DYSON_SAIL,
                "COOLING" to ProjectId.DYSON_COOLING,
                "CONTROL" to ProjectId.DYSON_STATION,
                "CORE" to ProjectId.DYSON_CORE
            )
        for ((code, part) in codes) {
            val s = enter(SimulationEngine.createInitialState(), code)
            assertTrue("$code deploys station", s.dysonStation.deployed)
            assertEquals("$code readyToDeploy", part, s.dysonStation.readyToDeploy)
            assertFalse("$code perk inactive until deployed", s.journey.isDone(part))
            val deployed = TestStates.send(s, SimInputEvent.DeployDysonPart(part)).state
            assertTrue("$code deployed", deployed.journey.isDone(part))
            assertNull("$code cleared readyToDeploy", deployed.dysonStation.readyToDeploy)
        }
    }

    @Test
    fun `switching it on takes nothing away and round-trips through SaveCodec`() {
        val ready = enter(SimulationEngine.createInitialState(), "SPHERE")
        assertTrue(Projects.isReadyToLaunch(ready, ProjectId.DYSON_CORE))
        val on = TestStates.send(ready, SimInputEvent.DeployDysonPart(ProjectId.DYSON_CORE)).state
        assertTrue(DysonSphere.isOn(on))
        assertEquals(ready.bodies.mapValues { it.value.pads }, on.bodies.mapValues { it.value.pads })
        assertEquals(ready.knowledge, on.knowledge)
        assertEquals(on, SaveCodec.decode(SaveCodec.encode(on)))
    }
}
