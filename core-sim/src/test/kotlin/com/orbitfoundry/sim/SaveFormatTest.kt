package com.orbitfoundry.sim

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveFormatTest {
    private val state = TestStates.populated()

    @Test
    fun `a save survives the round trip, waiting universe included`() {
        val parked = mapOf(UniverseId.HOME to ParkedUniverse(12.0, state.bodies, state.routes))
        val full = state.copy(parkedUniverses = parked, achievements = AchievementFlags(setOf("first_module")))
        assertEquals(full, SaveCodec.decode(SaveCodec.encode(full)))
    }

    @Test
    fun `a save from step 1 loads with everything in place`() {
        val now = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val settings = now.getValue("settings").jsonObject - setOf("temperatureUnit", "displaySize")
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
