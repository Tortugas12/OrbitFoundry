package com.orbitfoundry.sim

/**
 * Someone who plays two hours a day, in one sitting or several, and is offline in between. They act once a minute, build a sensible
 * layout, follow the ring's own hints, and spend on upgrades before shipping to the Dyson Sphere overnight.
 */
class CasualPlayer(
    seed: Long,
    private val sessionsPerDay: Int,
    private val claimsBoosts: Boolean = false
) {
    private var clockSec = 0.0

    var state: GameState = SimulationEngine.createInitialState(seed = seed)
        private set

    /** The real-world day, counted from the first launch, on which each body opened and each share of the Dyson Sphere was finished. */
    val firstReachedDay = linkedMapOf<String, Double>()

    fun playUntilJumpReady(maxDays: Int) {
        val sessionMinutes = PLAY_MINUTES_PER_DAY / sessionsPerDay
        val awaySec = DAY_SEC / sessionsPerDay - sessionMinutes * MINUTE_SEC
        repeat(maxDays * sessionsPerDay) {
            repeat(sessionMinutes) { minute ->
                act(leavingSoon = minute >= sessionMinutes - WRAP_UP_MINUTES)
                state = SimulationEngine.step(state, MINUTE_SEC).state
                clockSec += MINUTE_SEC
                record()
            }
            if (state.dyson.isComplete) return
            state = OfflineCatchUpEngine.simulateOffline(state, awaySec.toLong()).state
            clockSec += awaySec
            record()
        }
    }

    private fun record() {
        val day = clockSec / DAY_SEC
        for (body in state.bodies.values.filter { it.unlocked }) {
            firstReachedDay.getOrPut(body.id.name) { day }
        }
        for (percent in listOf(10, 25, 50, 75, 100)) {
            if (state.dyson.segmentsCompleted * 100 >= percent * state.dyson.totalSegments) {
                firstReachedDay.getOrPut("DYSON_$percent") { day }
            }
        }
    }

    private fun send(event: SimInputEvent): Boolean {
        val result = SimulationEngine.step(state, 0.0, listOf(event))
        state = result.state
        return result.emittedEvents.none { it is SimEmittedEvent.ActionRejected }
    }

    private fun body(id: BodyId): BodyState = state.bodies.getValue(id)

    private fun act(leavingSoon: Boolean) {
        if (claimsBoosts && state.overdrive.boostShuttleReady) send(SimInputEvent.ClaimBoostShuttle)
        for (tech in listOf(TechChoiceId.MAGNETIC_CONFINEMENT, TechChoiceId.ORBITAL_NANOFAB)) {
            if (tech !in state.selectedTechs) send(SimInputEvent.SelectTech(tech))
        }
        val nextBody = BodyId.entries.firstOrNull { !body(it).unlocked }
        if (nextBody != null) send(SimInputEvent.UnlockBody(nextBody))
        val open = BodyId.entries.filter { body(it).unlocked }
        open.forEach { developRing(it, nextBody) }
        if (hasPad(BodyId.EARTH)) {
            open.filter { it != BodyId.EARTH }.forEach { supplyOutpost(it, leavingSoon) }
        }
        if (nextBody == null) {
            shipToDyson(leavingSoon)
        }
    }

    private fun developRing(
        id: BodyId,
        savingFor: BodyId?
    ) {
        val plan = planFor(id)
        val empty = body(id).slots.firstOrNull { it.moduleType == null }
        if (empty != null) {
            send(SimInputEvent.BuildModule(id, empty.index, plan[empty.index]))
            return
        }
        repeat(UPGRADES_PER_MINUTE) {
            val slot = nextUpgrade(body(id)) ?: return
            val type = slot.moduleType ?: return
            val cost = Catalog.moduleCostForLevel(type, slot.level + 1)
            val tooDear = savingFor != null && eatsIntoSavings(cost, savingFor)
            if (tooDear || !send(SimInputEvent.UpgradeModule(id, slot.index))) return
        }
        if (savingFor == null && body(id).slotCount < plan.size) send(SimInputEvent.ExpandRingSlot(id))
    }

    /** Fixes power or heat first, then raises the lowest working module. */
    private fun nextUpgrade(body: BodyState): RingSlot? {
        val upgradable = body.slots.filter { it.moduleType != null && it.level < Catalog.DEFAULT_MAX_MODULE_LEVEL }
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val relief = if (budget.powerRatio <= budget.thermalRatio) powerTypes else coolingTypes
        val wanted =
            if (budget.throttleFactor < 1.0) {
                upgradable.filter { it.moduleType in relief }
            } else {
                upgradable.filter { it.moduleType !in powerTypes && it.moduleType !in coolingTypes }
            }
        return wanted.minByOrNull { it.level }
    }

    private fun eatsIntoSavings(
        cost: Map<ResourceType, Double>,
        target: BodyId
    ): Boolean {
        val goal = Catalog.bodyDef(target).unlockCost
        return cost.any { (resource, amount) -> amount > (goal[resource] ?: Double.MAX_VALUE) * SAVING_SHARE }
    }

    private fun supplyOutpost(
        id: BodyId,
        leavingSoon: Boolean
    ) {
        val upgrade = nextUpgrade(body(id))
        val type = upgrade?.moduleType
        val need = if (type == null) emptyMap() else Catalog.moduleCostForLevel(type, upgrade.level + 1)
        for (resource in listOf(ResourceType.ALLOYS, ResourceType.COMPONENTS)) {
            val short = !leavingSoon && (body(id).stockpiles[resource] ?: 0.0) < (need[resource] ?: 0.0)
            setRoute(BodyId.EARTH, RouteDestination.BodyTarget(id), resource, short)
        }
    }

    private fun shipToDyson(leavingSoon: Boolean) {
        val exports =
            BodyId.entries.mapNotNull { id -> Catalog.bodyDef(id).specialtyResource?.let { id to it } } +
                listOf(ResourceType.ALLOYS, ResourceType.COMPONENTS, ResourceType.HULLS).map { BodyId.EARTH to it }
        val left = state.dyson.totalSegments - state.dyson.segmentsCompleted
        for ((id, resource) in exports) {
            val wanted = (Catalog.dysonSegmentCost()[resource] ?: 0.0) * left
            val stillNeeded = (state.dyson.escrow[resource] ?: 0.0) < wanted
            val spentOnUpgrades = resource == ResourceType.ALLOYS || resource == ResourceType.COMPONENTS
            val maxed = nextUpgrade(body(BodyId.EARTH)) == null
            val send = stillNeeded && (!spentOnUpgrades || leavingSoon || maxed)
            if (hasPad(id)) setRoute(id, RouteDestination.DysonEscrow, resource, send)
        }
    }

    private fun setRoute(
        source: BodyId,
        destination: RouteDestination,
        resource: ResourceType,
        enabled: Boolean
    ) {
        val existing =
            state.routes.firstOrNull {
                it.sourceBody == source && it.destination == destination && it.resource == resource
            }
        if (existing == null) {
            if (enabled) send(SimInputEvent.CreateOrUpdateRoute(null, source, destination, resource, BATCH))
        } else if (existing.enabled != enabled) {
            send(SimInputEvent.ToggleRoute(existing.id, enabled))
        }
    }

    private fun hasPad(id: BodyId): Boolean = body(id).slots.any { it.moduleType == ModuleType.LAUNCH_PAD }

    companion object {
        private const val PLAY_MINUTES_PER_DAY = 120
        private const val WRAP_UP_MINUTES = 5
        private const val MINUTE_SEC = 60.0
        private const val DAY_SEC = 86_400.0
        private const val UPGRADES_PER_MINUTE = 4
        private const val SAVING_SHARE = 0.4
        private const val BATCH = 40.0

        private val powerTypes = setOf(ModuleType.SOLAR_ARRAY, ModuleType.FUSION_REACTOR)
        private val coolingTypes = setOf(ModuleType.RADIATOR_FIN, ModuleType.CRYO_SINK)

        private val earthPlan =
            listOf(
                ModuleType.SOLAR_ARRAY,
                ModuleType.ORE_EXTRACTOR,
                ModuleType.ALLOY_SMELTER,
                ModuleType.COMPONENT_FAB,
                ModuleType.HULL_SHIPYARD,
                ModuleType.RADIATOR_FIN,
                ModuleType.FUEL_REFINERY,
                ModuleType.LAUNCH_PAD,
                ModuleType.FUSION_REACTOR,
                ModuleType.CRYO_SINK,
                ModuleType.ORE_EXTRACTOR,
                ModuleType.ALLOY_SMELTER
            )

        private fun planFor(id: BodyId): List<ModuleType> {
            val specialty = Catalog.bodyDef(id).specialtyResource?.let { Catalog.producerOf(it) } ?: return earthPlan
            return listOf(
                ModuleType.FUSION_REACTOR,
                ModuleType.RADIATOR_FIN,
                specialty,
                ModuleType.ORE_EXTRACTOR,
                ModuleType.FUEL_REFINERY,
                ModuleType.LAUNCH_PAD
            )
        }
    }
}
