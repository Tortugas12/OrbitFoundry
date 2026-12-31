package com.orbitfoundry.sim

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveFormatTest {
    private val state = TestStates.populated()

    @Test
    fun `a save survives the round trip, waiting universe included`() {
        val parked = mapOf(UniverseId.HOME to ParkedUniverse(12.0, state.bodies, state.shipping))
        val full = state.copy(parkedUniverses = parked, achievements = AchievementFlags(setOf("first_module")))
        assertEquals(full, SaveCodec.decode(SaveCodec.encode(full)))
    }

    @Test
    fun `a save from step 1 loads with everything in place`() {
        val now = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val settings = now.getValue("settings").jsonObject - setOf("temperatureUnit", "displaySize", "lossWarning")
        val overdrive =
            now.getValue("overdrive").jsonObject +
                mapOf("boostShuttleReady" to JsonPrimitive(true), "nextBoostSpawnSec" to JsonPrimitive(0.0))
        val old = now - "supply" + mapOf("settings" to JsonObject(settings), "overdrive" to JsonObject(overdrive))
        assertEquals(state, SaveCodec.decode(JsonObject(old).toString()))
    }

    @Test
    fun `a save from before the projects loads with everything in place`() {
        val now = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val settings = now.getValue("settings").jsonObject - "crewSpeaks"
        val overdrive = now.getValue("overdrive").jsonObject - "district"
        val old =
            now - setOf("journey", "crew") +
                mapOf("settings" to JsonObject(settings), "overdrive" to JsonObject(overdrive))
        assertEquals(
            state.copy(journey = JourneyState(), crew = CrewLog()),
            SaveCodec.decode(JsonObject(old).toString())
        )
    }

    @Test
    fun `a save from before the Moon loads with everything in place`() {
        val now = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val bodies =
            now.getValue("bodies").jsonObject.mapValues { (_, value) ->
                val body = value.jsonObject
                val silo = JsonObject(body.getValue("silo").jsonObject - "isModern")
                JsonObject(body - setOf("landedAtSec", "charge", "requests") + ("silo" to silo))
            }
        assertEquals(state, SaveCodec.decode(JsonObject(now + ("bodies" to JsonObject(bodies))).toString()))
    }

    @Test
    fun `silos from before the common one are refunded and nothing is lost`() {
        val stock = mapOf(ResourceType.ORE to 48_000.0, ResourceType.ALLOYS to 70_000.0)
        val body =
            TestStates.body(BodyId.EARTH, 0 to ModuleType.SOLAR_ARRAY, 5 to ModuleType.COMPONENT_FAB, stock = stock)
        val before = TestStates.stateWith(body)
        val now = Json.parseToJsonElement(SaveCodec.encode(before)).jsonObject
        val bodies = now.getValue("bodies").jsonObject
        val earth = bodies.getValue("EARTH").jsonObject
        val oldSilo =
            Json.parseToJsonElement(
                """{"index":13,"moduleType":"CARGO_SILO","level":2,"version":"FIRST",
                    "investedCost":{"ORE":150.0,"ALLOYS":75.0}}"""
            )
        val pads = earth.getValue("pads").jsonArray.mapIndexed { index, pad -> if (index == 13) oldSilo else pad }
        val oldBodies =
            bodies.mapValues { (_, value) -> JsonObject(value.jsonObject - "silo") } +
                ("EARTH" to JsonObject(earth - "silo" + ("pads" to JsonArray(pads))))
        val home = JsonObject(mapOf("simTimeSec" to JsonPrimitive(1.0), "bodies" to JsonObject(oldBodies)))
        val parked = JsonObject(mapOf("HOME" to home))
        val old = JsonObject(now + mapOf("bodies" to JsonObject(oldBodies), "parkedUniverses" to parked))
        val loaded = SaveCodec.decode(old.toString())
        for (universe in listOf(loaded.bodies, loaded.parkedUniverses.getValue(UniverseId.HOME).bodies)) {
            val read = universe.getValue(BodyId.EARTH)
            assertEquals(body.pads, read.pads)
            assertEquals(48_150.0, read.stock(ResourceType.ORE), 1e-6)
            assertEquals(70_075.0, read.stock(ResourceType.ALLOYS), 1e-6)
            assertEquals(listOf(ResourceType.ORE, ResourceType.ALLOYS, ResourceType.COMPONENTS), read.silo.known)
            for (resource in read.silo.known) assertTrue(CommonSilo.spaceFor(read.silo, resource) >= 50_000.0)
        }
    }

    @Test
    fun `space that a save left to nobody goes to the resources`() {
        val earth = state.body(BodyId.EARTH)

        fun reload(vararg shares: Pair<ResourceType, Double>): SiloState {
            val saved = state.withBody(earth.copy(silo = earth.silo.copy(shares = shares.toMap())))
            return SaveCodec.decode(SaveCodec.encode(saved)).body(BodyId.EARTH).silo
        }
        val partly = reload(ResourceType.ORE to 0.0, ResourceType.ALLOYS to 0.1, ResourceType.COMPONENTS to 0.4)
        assertEquals(0.0, partly.shares.getValue(ResourceType.ORE), 1e-9)
        assertEquals(0.2, partly.shares.getValue(ResourceType.ALLOYS), 1e-9)
        assertEquals(0.8, partly.shares.getValue(ResourceType.COMPONENTS), 1e-9)
        val nothing = reload(ResourceType.ORE to 0.0, ResourceType.ALLOYS to 0.0)
        assertEquals(mapOf(ResourceType.ORE to 0.5, ResourceType.ALLOYS to 0.5), nothing.shares)
        assertEquals(CommonSilo.start.shares, reload().shares)
    }

    @Test
    fun `older and newer saves are told apart`() {
        fun version(number: Int) =
            SaveCodec.encode(state).replaceFirst("\"schemaVersion\":3", "\"schemaVersion\":$number")
        assertEquals(2, assertThrows(OutdatedSaveException::class.java) { SaveCodec.decode(version(2)) }.schemaVersion)
        assertEquals(4, assertThrows(NewerSaveException::class.java) { SaveCodec.decode(version(4)) }.schemaVersion)
    }

    @Test
    fun `damaged saves are refused`() {
        val earth = state.body(BodyId.EARTH)
        val broken =
            listOf(
                state.copy(bodies = state.bodies - BodyId.MOON),
                state.withBody(earth.copy(pads = earth.pads.drop(1))),
                state.withBody(earth.copy(pads = earth.pads.reversed())),
                state.withBody(earth.copy(openDistricts = emptySet())),
                state.withBody(earth.copy(openDistricts = setOf(DistrictId.EARTH_QUARRY))),
                state.withBody(earth.copy(openDistricts = earth.openDistricts + DistrictId.MOON_MARE)),
                state.withBody(earth.copy(stockpiles = mapOf(ResourceType.ORE to -1.0))),
                state.withBody(earth.copy(pads = earth.pads.map { it.copy(level = 99) })),
                state.withBody(earth.copy(silo = earth.silo.copy(level = 99))),
                state.withBody(earth.copy(silo = earth.silo.copy(shares = mapOf(ResourceType.ORE to 1.5)))),
                state.copy(parkedUniverses = mapOf(UniverseId.HOME to ParkedUniverse(0.0, emptyMap())))
            )
        broken.forEachIndexed { index, bad ->
            assertThrows("case $index", SerializationException::class.java) { SaveCodec.decode(SaveCodec.encode(bad)) }
        }
        for (text in listOf("", "{}", "[]", "not json", "{\"schemaVersion\":3}")) {
            assertThrows(text, SerializationException::class.java) { SaveCodec.decode(text) }
        }
    }

    @Test
    fun `a save only wins when it is ahead everywhere`() {
        val later = SimulationEngine.step(state, 600.0).state
        assertEquals(SaveDominance.EQUAL, SaveCodec.compareDominance(state, state))
        assertEquals(SaveDominance.LOCAL_DOMINATES, SaveCodec.compareDominance(later, state))
        assertEquals(SaveDominance.CLOUD_DOMINATES, SaveCodec.compareDominance(state, later))
        val wiser = state.copy(knowledge = emptySet(), simTimeSec = 9_999.0)
        assertEquals(SaveDominance.CONFLICT, SaveCodec.compareDominance(state, wiser))
    }

    @Test
    fun `a new game knows nothing and starts small`() {
        val fresh = SimulationEngine.createInitialState()
        assertTrue(fresh.knowledge.isEmpty())
        assertEquals(setOf(DistrictId.EARTH_QUARRY), fresh.body(BodyId.EARTH).openDistricts)
        assertTrue(!fresh.body(BodyId.MOON).unlocked)
    }
}
