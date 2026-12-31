package com.orbitfoundry.sim

import kotlinx.serialization.Serializable
import kotlin.math.ceil

/** Everything on the road out into space, in the order it turns up. */
@Serializable
enum class ProjectId {
    BETTER_DRILLING,
    ENGINE_TEST_STAND,
    TEST_ROCKET,
    SATELLITE,
    MOON_LANDING,
    FUSION
}

data class ProjectDefinition(
    val id: ProjectId,
    /** Where it takes shape. */
    val district: DistrictId,
    /** Delivered one after the other. */
    val deliveries: List<Map<ResourceType, Double>>,
    /** Ends with a moment the player sets off. */
    val hasLaunch: Boolean = true,
    /** Has to be done before the idea for this one can come. */
    val after: ProjectId? = null
)

@Serializable
data class ProjectState(
    val delivered: Int = 0,
    val isDone: Boolean = false,
    /** Launches that did not get there. */
    val shortFlights: Int = 0
)

/** What the player has thought of and built on the way out. A project is in the map once its idea has come. */
@Serializable
data class JourneyState(
    val projects: Map<ProjectId, ProjectState> = emptyMap()
) {
    fun isKnown(id: ProjectId): Boolean = id in projects

    fun isDone(id: ProjectId): Boolean = projects[id]?.isDone == true
}

/** Doing things gives ideas, ideas become projects, and projects take several deliveries. */
object Projects {
    /** The first test flight falls short this often. The next one always works. */
    private const val SHORT_FLIGHT_CHANCE = 0.5
    private const val PROTOTYPE_PRICE = 0.8
    private const val FUEL_PILE = 400.0
    private const val POWER_TO_SPARE = 30.0
    private const val CURIOUS_LEVEL = 3

    private val definitions: Map<ProjectId, ProjectDefinition> =
        listOf(
            ProjectDefinition(
                id = ProjectId.BETTER_DRILLING,
                district = DistrictId.EARTH_QUARRY,
                deliveries =
                    listOf(
                        mapOf(ResourceType.ORE to 500.0),
                        mapOf(ResourceType.ALLOYS to 300.0, ResourceType.COMPONENTS to 60.0)
                    ),
                hasLaunch = false
            ),
            ProjectDefinition(
                id = ProjectId.ENGINE_TEST_STAND,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries =
                    listOf(
                        mapOf(ResourceType.ALLOYS to 8_000.0),
                        mapOf(ResourceType.COMPONENTS to 5_000.0),
                        mapOf(ResourceType.FUEL to 3_000.0)
                    )
            ),
            ProjectDefinition(
                id = ProjectId.TEST_ROCKET,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries =
                    listOf(
                        mapOf(ResourceType.HULLS to 4_500.0),
                        mapOf(ResourceType.COMPONENTS to 14_000.0),
                        mapOf(ResourceType.FUEL to 8_000.0)
                    ),
                after = ProjectId.ENGINE_TEST_STAND
            ),
            ProjectDefinition(
                id = ProjectId.SATELLITE,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries =
                    listOf(
                        mapOf(ResourceType.ALLOYS to 30_000.0, ResourceType.COMPONENTS to 18_000.0),
                        mapOf(ResourceType.HULLS to 10_000.0),
                        mapOf(ResourceType.FUEL to 16_000.0)
                    ),
                after = ProjectId.TEST_ROCKET
            ),
            ProjectDefinition(
                id = ProjectId.MOON_LANDING,
                district = DistrictId.EARTH_SPACEPORT,
                deliveries =
                    listOf(
                        mapOf(ResourceType.ALLOYS to 45_000.0),
                        mapOf(ResourceType.COMPONENTS to 40_000.0),
                        mapOf(ResourceType.HULLS to 30_000.0),
                        mapOf(ResourceType.FUEL to 40_000.0)
                    ),
                after = ProjectId.SATELLITE
            ),
            ProjectDefinition(
                id = ProjectId.FUSION,
                district = DistrictId.EARTH_POWER_RIDGE,
                deliveries =
                    listOf(
                        mapOf(ResourceType.HELIUM3 to 200.0),
                        mapOf(ResourceType.ALLOYS to 80_000.0, ResourceType.COMPONENTS to 60_000.0),
                        mapOf(ResourceType.HELIUM3 to 1_000.0, ResourceType.HULLS to 40_000.0)
                    ),
                hasLaunch = false,
                after = ProjectId.MOON_LANDING
            )
        ).associateBy { it.id }

    fun def(id: ProjectId): ProjectDefinition = definitions.getValue(id)

    /** What the next delivery takes, or null when nothing is left to deliver. */
    fun nextDelivery(
        state: GameState,
        id: ProjectId
    ): Map<ResourceType, Double>? {
        val project = state.journey.projects[id] ?: return null
        val price = def(id).deliveries.getOrNull(project.delivered) ?: return null
        val isCheaper = Evolutions.hasPerk(state.body(def(id).district.bodyId), EvolutionPerk.CHEAPER_PROJECTS)
        return if (isCheaper) price.mapValues { (_, amount) -> ceil(amount * PROTOTYPE_PRICE) } else price
    }

    fun isReadyToLaunch(
        state: GameState,
        id: ProjectId
    ): Boolean {
        val project = state.journey.projects[id]
        return project != null && !project.isDone && project.delivered >= def(id).deliveries.size
    }

    /** The project on the main road that is waiting for the player. */
    fun current(state: GameState): ProjectId? =
        ProjectId.entries.firstOrNull {
            it != ProjectId.BETTER_DRILLING && state.journey.isKnown(it) && !state.journey.isDone(it)
        }

    /** Follows from what the player has, so an idea can come late but can never be missed. */
    fun findIdeas(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val fresh = ProjectId.entries.filter { !state.journey.isKnown(it) && hasSpark(state, it) }
        if (fresh.isEmpty()) return state
        fresh.forEach { events.add(SimEmittedEvent.IdeaFound(it)) }
        val known = state.copy(journey = JourneyState(state.journey.projects + fresh.associateWith { ProjectState() }))
        // Goods from another world need a place before the first ship can bring any.
        return fresh.fold(known) { current, id ->
            val body = current.body(def(id).district.bodyId)
            val goods = def(id).deliveries.flatMap { it.keys }.distinct()
            val new = goods.filter { it !in body.silo.shares }
            current.withBody(StoragePlanner.withRoomFor(body, current, new))
        }
    }

    private fun hasSpark(
        state: GameState,
        id: ProjectId
    ): Boolean {
        val earth = state.body(BodyId.EARTH)
        val after = def(id).after
        return when (id) {
            ProjectId.BETTER_DRILLING -> hasDrillingSpark(state, earth)
            ProjectId.ENGINE_TEST_STAND ->
                DistrictId.EARTH_SPACEPORT in earth.openDistricts && earth.stock(ResourceType.FUEL) >= FUEL_PILE
            ProjectId.MOON_LANDING -> state.journey.isDone(ProjectId.SATELLITE) && earth.stock(ResourceType.HULLS) > 0.0
            ProjectId.FUSION -> Nights.hasSeenDark(state.body(BodyId.MOON), state)
            ProjectId.TEST_ROCKET, ProjectId.SATELLITE -> after != null && state.journey.isDone(after)
        }
    }

    /** Heat or spare power make the crew think about drilling. A level 5 extractor does so in any case. */
    private fun hasDrillingSpark(
        state: GameState,
        earth: BodyState
    ): Boolean {
        val deepest = earth.pads.filter { it.activeType == ModuleType.ORE_EXTRACTOR }.maxOfOrNull { it.level } ?: 0
        if (deepest < CURIOUS_LEVEL) return false
        val budget = ThrottleCalculator.computeBodyBudget(earth, state)
        return deepest >= EvolutionTier.VERSION.level ||
            budget.hotDistricts.isNotEmpty() ||
            budget.sparePower >= POWER_TO_SPARE
    }

    fun deliver(
        state: GameState,
        id: ProjectId,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val project = state.journey.projects[id]
        val price = nextDelivery(state, id)
        val body = state.body(def(id).district.bodyId)
        if (project == null || price == null) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.PROJECT_NOT_READY))
            return state
        }
        if (!ActionProcessor.canAfford(body.stockpiles, price)) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.INSUFFICIENT_RESOURCES))
            return state
        }
        val count = project.delivered + 1
        val isDone = !def(id).hasLaunch && count == def(id).deliveries.size
        events.add(SimEmittedEvent.ProjectDelivered(id, count))
        if (isDone) events.add(SimEmittedEvent.ProjectDone(id))
        val paid = body.copy(stockpiles = ActionProcessor.subtractCost(body.stockpiles, price))
        val learned = if (isDone && id == ProjectId.FUSION) state.knowledge + TechId.FUSION else state.knowledge
        val built = state.withBody(paid).copy(knowledge = learned)
        return withProject(built, id, project.copy(delivered = count, isDone = isDone))
    }

    /** Costs nothing, however it ends. */
    fun launch(
        state: GameState,
        id: ProjectId,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val project = state.journey.projects[id]
        if (project == null || !isReadyToLaunch(state, id)) {
            events.add(SimEmittedEvent.ActionRejected(RejectionReason.PROJECT_NOT_READY))
            return state
        }
        val (roll, nextRng) = DeterministicRng.nextDouble(state.rngState)
        val fallsShort = id == ProjectId.TEST_ROCKET && project.shortFlights == 0 && roll < SHORT_FLIGHT_CHANCE
        events.add(SimEmittedEvent.ProjectLaunched(id, reachedGoal = !fallsShort))
        if (!fallsShort) events.add(SimEmittedEvent.ProjectDone(id))
        val flown =
            if (fallsShort) project.copy(shortFlights = project.shortFlights + 1) else project.copy(isDone = true)
        return withProject(state.copy(rngState = nextRng), id, flown)
    }

    private fun withProject(
        state: GameState,
        id: ProjectId,
        project: ProjectState
    ): GameState = state.copy(journey = JourneyState(state.journey.projects + (id to project)))
}
