package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

enum class CrewMember {
    /** Engineer. */
    DOT,

    /** Scientist. */
    ELLIS,

    /** Pilot. */
    JUNO
}

/** Every line the crew can say, once each, in the order they come up. The words are in the app. */
@Serializable
enum class CrewLine(val speaker: CrewMember) {
    WELCOME(CrewMember.DOT),
    FIRST_ALLOYS(CrewMember.DOT),
    FOUNDRY_ROW(CrewMember.DOT),
    FIRST_HEAT(CrewMember.ELLIS),
    LOW_POWER(CrewMember.DOT),
    DRILLING_IDEA(CrewMember.ELLIS),
    DRILLING_DONE(CrewMember.DOT),
    FIRST_CHOICE(CrewMember.DOT),
    POWER_RIDGE(CrewMember.ELLIS),
    FIRST_HULL(CrewMember.JUNO),
    SPACEPORT(CrewMember.JUNO),
    ENGINE_IDEA(CrewMember.ELLIS),
    ENGINE_DONE(CrewMember.DOT),
    ROCKET_IDEA(CrewMember.JUNO),
    ROCKET_SHORT(CrewMember.JUNO),
    ROCKET_DONE(CrewMember.JUNO),
    SATELLITE_DONE(CrewMember.ELLIS),
    MOON_IDEA(CrewMember.JUNO),
    MOON_DONE(CrewMember.JUNO),
    FIRST_NIGHT(CrewMember.ELLIS),
    FIRST_HELIUM(CrewMember.DOT),
    FIRST_CARGO(CrewMember.JUNO),
    FUSION_IDEA(CrewMember.ELLIS),
    FUSION_DONE(CrewMember.DOT),
    FIRST_MODERN(CrewMember.DOT),
    MARS_IDEA(CrewMember.JUNO),
    MARS_DONE(CrewMember.JUNO),
    FIRST_STORM(CrewMember.ELLIS),
    FIRST_SILICA(CrewMember.DOT),
    MAST_DONE(CrewMember.ELLIS),
    ROBOTS_IDEA(CrewMember.ELLIS),
    ROBOTS_DONE(CrewMember.DOT),
    BELT_IDEA(CrewMember.JUNO),
    BELT_DONE(CrewMember.JUNO),
    FIRST_OLD_ROCK(CrewMember.ELLIS),
    FIRST_TITANIUM(CrewMember.DOT),
    PROSPECTOR_DONE(CrewMember.JUNO),
    RECYCLING_IDEA(CrewMember.DOT),
    RECYCLING_DONE(CrewMember.ELLIS),
    EUROPA_IDEA(CrewMember.JUNO),
    EUROPA_DONE(CrewMember.JUNO),
    FIRST_FROST(CrewMember.DOT),
    FIRST_CRYO_ICE(CrewMember.ELLIS),
    SUBMARINE_DONE(CrewMember.JUNO),
    SUPERCONDUCTION_IDEA(CrewMember.ELLIS),
    SUPERCONDUCTION_DONE(CrewMember.DOT),
    SPHERE_IDEA(CrewMember.ELLIS),
    SPHERE_RING_DONE(CrewMember.JUNO),
    SPHERE_COLLECTOR_DONE(CrewMember.DOT),
    SPHERE_SAIL_DONE(CrewMember.JUNO),
    SPHERE_COOLING_DONE(CrewMember.ELLIS),
    SPHERE_STATION_DONE(CrewMember.DOT),
    SPHERE_CORE_IDEA(CrewMember.ELLIS),
    SPHERE_ON(CrewMember.JUNO)
}

/** Which lines have been said, oldest first, so they can be read again. */
@Serializable
data class CrewLog(val lines: List<CrewLine> = emptyList())

/** Short remarks about what just happened. They never ask for anything and never stop the game. */
object Crew {
    fun listen(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val said = state.crew.lines
        if (said.size == CrewLine.entries.size) return state
        val fresh = CrewLine.entries.filter { it !in said && isDue(state, it) }
        if (fresh.isEmpty()) return state
        fresh.forEach { events.add(SimEmittedEvent.CrewSpoke(it)) }
        return state.copy(crew = CrewLog(said + fresh))
    }

    private fun isDue(
        state: GameState,
        line: CrewLine
    ): Boolean {
        val earth = state.body(BodyId.EARTH)
        return when (line) {
            CrewLine.WELCOME -> true
            CrewLine.FIRST_ALLOYS -> earth.pads.any { it.activeType == ModuleType.ALLOY_SMELTER }
            CrewLine.FOUNDRY_ROW -> DistrictId.EARTH_FOUNDRY_ROW in earth.openDistricts
            CrewLine.POWER_RIDGE -> DistrictId.EARTH_POWER_RIDGE in earth.openDistricts
            CrewLine.SPACEPORT -> DistrictId.EARTH_SPACEPORT in earth.openDistricts
            CrewLine.FIRST_HULL -> earth.stock(ResourceType.HULLS) >= 1.0
            CrewLine.FIRST_HEAT -> ThrottleCalculator.computeBodyBudget(earth, state).hotDistricts.isNotEmpty()
            CrewLine.LOW_POWER -> ThrottleCalculator.computeBodyBudget(earth, state).powerRatio < 1.0
            CrewLine.FIRST_CHOICE -> earth.pads.any { Evolutions.openChoice(state, it) != null }
            else -> isProjectLineDue(state, line)
        }
    }

    private fun isProjectLineDue(
        state: GameState,
        line: CrewLine
    ): Boolean {
        val journey = state.journey
        return when (line) {
            CrewLine.DRILLING_IDEA -> journey.isKnown(ProjectId.BETTER_DRILLING)
            CrewLine.DRILLING_DONE -> journey.isDone(ProjectId.BETTER_DRILLING)
            CrewLine.ENGINE_IDEA -> journey.isKnown(ProjectId.ENGINE_TEST_STAND)
            CrewLine.ENGINE_DONE -> journey.isDone(ProjectId.ENGINE_TEST_STAND)
            CrewLine.ROCKET_IDEA -> journey.isKnown(ProjectId.TEST_ROCKET)
            CrewLine.ROCKET_SHORT -> (journey.projects[ProjectId.TEST_ROCKET]?.shortFlights ?: 0) > 0
            CrewLine.ROCKET_DONE -> journey.isDone(ProjectId.TEST_ROCKET)
            CrewLine.SATELLITE_DONE -> journey.isDone(ProjectId.SATELLITE)
            else -> isMoonLineDue(state, line)
        }
    }

    private fun isMoonLineDue(
        state: GameState,
        line: CrewLine
    ): Boolean {
        val journey = state.journey
        return when (line) {
            CrewLine.FIRST_NIGHT -> Nights.hasSeenDark(state.body(BodyId.MOON), state)
            CrewLine.FIRST_HELIUM -> state.body(BodyId.MOON).stock(ResourceType.HELIUM3) >= 1.0
            CrewLine.FIRST_CARGO -> state.nextShuttleSeq > 1L
            CrewLine.FIRST_MODERN -> hasModern(state.body(BodyId.EARTH))

            CrewLine.MOON_IDEA -> journey.isKnown(ProjectId.MOON_LANDING)
            CrewLine.MOON_DONE -> journey.isDone(ProjectId.MOON_LANDING)
            CrewLine.FUSION_IDEA -> journey.isKnown(ProjectId.FUSION)
            CrewLine.FUSION_DONE -> journey.isDone(ProjectId.FUSION)
            else -> isMarsLineDue(state, line)
        }
    }

    private fun isMarsLineDue(
        state: GameState,
        line: CrewLine
    ): Boolean {
        val journey = state.journey
        val mars = state.body(BodyId.MARS)
        return when (line) {
            CrewLine.MARS_IDEA -> journey.isKnown(ProjectId.MARS_LANDING)
            CrewLine.MARS_DONE -> journey.isDone(ProjectId.MARS_LANDING)
            CrewLine.FIRST_STORM -> Weather.hasSeenStorm(mars, state)
            CrewLine.FIRST_SILICA -> mars.stock(ResourceType.SILICA) >= 1.0
            CrewLine.MAST_DONE -> journey.isDone(ProjectId.WEATHER_MAST)
            CrewLine.ROBOTS_IDEA -> journey.isKnown(ProjectId.ROBOTICS)
            CrewLine.ROBOTS_DONE -> journey.isDone(ProjectId.ROBOTICS)
            else -> isBeltLineDue(state, line)
        }
    }

    private fun isBeltLineDue(
        state: GameState,
        line: CrewLine
    ): Boolean {
        val journey = state.journey
        val belt = state.body(BodyId.BELT)
        return when (line) {
            CrewLine.BELT_IDEA -> journey.isKnown(ProjectId.BELT_LANDING)
            CrewLine.BELT_DONE -> journey.isDone(ProjectId.BELT_LANDING)
            CrewLine.FIRST_OLD_ROCK -> Deposits.hasSeenOldRock(belt)
            CrewLine.FIRST_TITANIUM -> belt.stock(ResourceType.TITANIUM) >= 1.0
            CrewLine.PROSPECTOR_DONE -> journey.isDone(ProjectId.PROSPECTOR)
            CrewLine.RECYCLING_IDEA -> journey.isKnown(ProjectId.RECYCLING)
            CrewLine.RECYCLING_DONE -> journey.isDone(ProjectId.RECYCLING)
            else -> isEuropaLineDue(state, line)
        }
    }

    private fun isEuropaLineDue(
        state: GameState,
        line: CrewLine
    ): Boolean {
        val journey = state.journey
        return when (line) {
            CrewLine.EUROPA_IDEA -> journey.isKnown(ProjectId.EUROPA_LANDING)
            CrewLine.EUROPA_DONE -> journey.isDone(ProjectId.EUROPA_LANDING)
            CrewLine.FIRST_FROST -> journey.isKnown(ProjectId.SUBMARINE)
            CrewLine.FIRST_CRYO_ICE -> state.body(BodyId.EUROPA).stock(ResourceType.CRYO_ICE) >= 1.0
            CrewLine.SUBMARINE_DONE -> journey.isDone(ProjectId.SUBMARINE)
            CrewLine.SUPERCONDUCTION_IDEA -> journey.isKnown(ProjectId.SUPERCONDUCTION)
            CrewLine.SUPERCONDUCTION_DONE -> journey.isDone(ProjectId.SUPERCONDUCTION)
            CrewLine.SPHERE_IDEA ->
                journey.isKnown(ProjectId.DYSON_STATION_DEPLOY) || journey.isKnown(ProjectId.DYSON_RING)
            CrewLine.SPHERE_CORE_IDEA -> journey.isKnown(ProjectId.DYSON_CORE)
            else -> atTheSun[line]?.let { journey.isDone(it) } == true
        }
    }

    /** What the crew says when a part of the sphere has arrived. */
    private val atTheSun =
        mapOf(
            CrewLine.SPHERE_RING_DONE to ProjectId.DYSON_RING,
            CrewLine.SPHERE_COLLECTOR_DONE to ProjectId.DYSON_COLLECTOR,
            CrewLine.SPHERE_SAIL_DONE to ProjectId.DYSON_SAIL,
            CrewLine.SPHERE_COOLING_DONE to ProjectId.DYSON_COOLING,
            CrewLine.SPHERE_STATION_DONE to ProjectId.DYSON_STATION,
            CrewLine.SPHERE_ON to ProjectId.DYSON_CORE
        )

    private fun hasModern(body: BodyState): Boolean =
        Modernization.lookOf(body) != body.id || body.pads.any { Modernization.lookOf(it, body.id) != body.id }
}
