package com.orbitfoundry.sim

/** The one thing most worth fixing on a planet. */
sealed interface Problem {
    data object LowPower : Problem

    /** The dark or a storm slows the planet down, although it has enough power the rest of the time. */
    data object DarkNight : Problem

    data class Overheating(val district: DistrictId) : Problem

    /** Too cold for the drills in this district. */
    data class Freezing(val district: DistrictId) : Problem

    /** The rock under this miner is nearly empty while there is a new one nobody digs in. */
    data class EmptyRock(val padIndex: Int, val miner: ModuleType) : Problem

    data class MissingInput(val consumer: ModuleType, val resource: ResourceType) : Problem

    /** Something makes it, but the common silo has no space for it. */
    data class NoSpace(val resource: ResourceType) : Problem

    /** Something the player could buy next takes more of it than there is space for. */
    data class StorageTooSmall(val resource: ResourceType, val needed: Double) : Problem
}

/** A problem with a fix that the rules allow right now. The player may still have to save up for it. */
data class Advice(
    val problem: Problem,
    val action: SimInputEvent?,
    val affordable: Boolean
)

object BottleneckAdvisor {
    private const val SHORTAGE_BUFFER_SEC = 30.0
    private const val MIN_IMPROVEMENT = 1e-6
    private const val LATER_SPACE = 0.001
    private const val GROUNDWORK_WORTH = 0.05

    fun advise(
        body: BodyState,
        state: GameState
    ): Advice? {
        val problem = findProblem(body, state) ?: return null
        val calm = calmDay(state, body.id)
        val action = bestFix(body, calm, problem)
        val affordable = action != null && isAffordable(body, calm, action)
        return Advice(problem, action, affordable)
    }

    fun findProblem(
        body: BodyState,
        state: GameState
    ): Problem? {
        if (!body.unlocked) return null
        // Quick and free to fix, and everything further down the chain waits for it.
        noSpace(body)?.let { return it }
        val calm = calmDay(state, body.id)
        val budget = ThrottleCalculator.computeBodyBudget(body, calm)
        val hottest = budget.districts.values.filter { it.isHot }.minByOrNull { it.thermalRatio }
        return when {
            budget.powerRatio < 1.0 && budget.powerRatio <= (hottest?.thermalRatio ?: 1.0) -> Problem.LowPower
            hottest != null -> Problem.Overheating(hottest.id)
            Nights.isHardTime(body, state) && Nights.slowsDown(body, calm) -> Problem.DarkNight
            else ->
                Ice.problemOf(body, budget) ?: Deposits.problemOf(body)
                    ?: missingInput(body, calm) ?: StoragePlanner.problemOf(body, calm)
        }
    }

    /** Half a minute of overdrive is no reason to rebuild anything, and nor is a sunset. */
    private fun calmDay(
        state: GameState,
        bodyId: BodyId
    ): GameState = Nights.byDay(state.copy(overdrive = OverdriveState()), bodyId)

    private data class Fix(
        val action: SimInputEvent,
        val affordable: Boolean,
        /** What stands on the pad now and would be torn down for this. */
        val replaced: Double,
        val result: Double,
        val price: Double
    )

    /** Tries every fix on a copy of the game, so advice can never name something the rules would refuse. */
    private fun bestFix(
        body: BodyState,
        state: GameState,
        problem: Problem
    ): SimInputEvent? {
        val fixes =
            candidates(body, state, problem).filter { Modernization.isWithinReach(state, it) }.mapNotNull { action ->
                val gain = ActionPreview.of(state, body.id, action)?.let { improvement(it, problem) } ?: 0.0
                if (gain <= MIN_IMPROVEMENT) {
                    null
                } else {
                    val torn = (action as? SimInputEvent.SwapModule)?.let { body.pads[it.padIndex].investedCost }
                    val price = ActionProcessor.costOf(state, action).values.sum()
                    Fix(action, isAffordable(body, state, action), torn.orEmpty().values.sum(), gain, price)
                }
            }
        val order =
            compareByDescending<Fix> { it.affordable }
                .thenBy { it.replaced }
                .thenByDescending { it.result }
                .thenBy { it.price }
        return fixes.minWithOrNull(order)?.action
    }

    private fun candidates(
        body: BodyState,
        state: GameState,
        problem: Problem
    ): List<SimInputEvent> =
        when (problem) {
            Problem.LowPower -> {
                // In a hot district more panels only make more heat, so cooling them is what gives more power.
                val hot = ThrottleCalculator.computeBodyBudget(body, state).hotDistricts
                addOrRaise(body, ModuleType.SOLAR_ARRAY, body.freePads(), swaps = true) +
                    addOrRaise(body, ModuleType.WIND_TURBINE, body.freePads(), swaps = false) +
                    Fusion.waysToGrow(body, state) +
                    hot.flatMap { candidates(body, state, Problem.Overheating(it)) }
            }
            Problem.DarkNight ->
                addOrRaise(body, ModuleType.BATTERY_BANK, body.freePads(), swaps = false) +
                    addOrRaise(body, ModuleType.WIND_TURBINE, body.freePads(), swaps = false) +
                    addOrRaise(body, ModuleType.SOLAR_ARRAY, body.freePads(), swaps = false) +
                    Fusion.waysToGrow(body, state)
            is Problem.Overheating -> {
                val here = Districts.padIndices(problem.district).toSet()
                val cooler = addOrRaise(body, ModuleType.RADIATOR_FIN, body.pads.filter { it.index in here }, true)
                cooler + movesOut(body, here)
            }
            is Problem.Freezing -> Ice.waysToWarm(body, state, problem.district)
            is Problem.MissingInput ->
                Catalog.producerOf(problem.resource)?.let { addOrRaise(body, it, body.freePads(), false) }.orEmpty()
            is Problem.EmptyRock ->
                Deposits.freshPads(body).map { SimInputEvent.MoveModule(body.id, problem.padIndex, it.index) }
            is Problem.NoSpace -> {
                val fairShare = CommonSilo.capacity(body.silo) / body.silo.shares.size
                roomier(body, state, problem.resource, fairShare)
            }
            is Problem.StorageTooSmall -> roomier(body, state, problem.resource, problem.needed)
        }

    private fun roomier(
        body: BodyState,
        state: GameState,
        resource: ResourceType,
        wanted: Double
    ): List<SimInputEvent> =
        listOfNotNull(StoragePlanner.makeRoom(body, state, resource, wanted), SiloInputEvent.Upgrade(body.id))

    private fun addOrRaise(
        body: BodyState,
        type: ModuleType,
        places: List<Pad>,
        swaps: Boolean
    ): List<SimInputEvent> {
        val builds = places.filter { it.activeType == null }.map { SimInputEvent.BuildModule(body.id, it.index, type) }
        val raises =
            body.pads.filter { it.activeType == type }.map { SimInputEvent.UpgradeModule(body.id, it.index) }
        // Only a building with a twin may be replaced, so the advice never breaks the production chain.
        val counts = body.builtPads().groupingBy { it.activeType }.eachCount()
        val replaceable = if (places.any { it.activeType != null }) places else body.pads
        val trades =
            replaceable
                .filter { it.activeType != null && it.activeType != type && (counts[it.activeType] ?: 0) > 1 }
                .map { SimInputEvent.SwapModule(body.id, it.index, type) }
        return builds + raises + if (swaps) trades else emptyList()
    }

    private fun movesOut(
        body: BodyState,
        from: Set<Int>
    ): List<SimInputEvent> {
        // One free pad per district is enough, because pads within a district are alike.
        val targets =
            body.freePads().filter { it.index !in from }.distinctBy { Districts.districtOf(body.id, it.index) }
        return body.builtPads().filter { it.index in from }.flatMap { hot ->
            targets.map { SimInputEvent.MoveModule(body.id, hot.index, it.index) }
        }
    }

    private fun improvement(
        effect: ActionEffect,
        problem: Problem
    ): Double {
        return when (problem) {
            Problem.LowPower -> lift(effect.power, effect.heat.values)
            Problem.DarkNight -> nightLift(effect)
            is Problem.Overheating -> {
                val others = effect.heat.filterKeys { it != problem.district }.values
                lift(effect.heat[problem.district], others + listOfNotNull(effect.power))
            }
            is Problem.Freezing -> {
                val others = effect.drills.filterKeys { it != problem.district }.values
                lift(effect.drills[problem.district], others + effect.heat.values + effect.power)
            }
            is Problem.MissingInput -> effect.rates[problem.resource] ?: 0.0
            is Problem.EmptyRock -> Deposits.gainOf(effect, problem.miner)
            // A bigger silo gives a resource without any space nothing yet, but then others can spare some. It only
            // comes up when they can't now, so it counts for less than the smallest split worth making.
            is Problem.NoSpace -> (effect.space[problem.resource] ?: 0.0) + effect.storage * LATER_SPACE
            is Problem.StorageTooSmall -> effect.space[problem.resource] ?: 0.0
        }
    }

    private fun nightLift(effect: ActionEffect): Double {
        val night = effect.night ?: return 0.0
        val speed = lift(Change(night.before.speed, night.after.speed), effect.heat.values + effect.power)
        // Batteries and spare power by day only help together, so half of the answer counts a little.
        val groundwork = night.after.groundwork - night.before.groundwork
        return if (speed < 0.0) speed else speed + groundwork * GROUNDWORK_WORTH
    }

    /**
     * How much closer to full speed [target] gets. Anything the fix drags down counts against it, so advice never
     * trades one shortage for one that is just as bad, and following it can't go round in circles.
     */
    private fun lift(
        target: Change?,
        others: Collection<Change>
    ): Double {
        if (target == null) return 0.0
        val dragged = others.filter { it.after < it.before }.minOfOrNull { it.after } ?: 1.0
        return minOf(target.after, dragged, 1.0) - target.before
    }

    private fun isAffordable(
        body: BodyState,
        state: GameState,
        action: SimInputEvent
    ): Boolean {
        val refund = (action as? SimInputEvent.SwapModule)?.let { body.pads[it.padIndex].investedCost }.orEmpty()
        val pool = ActionProcessor.addMaps(body.stockpiles, refund)
        return ActionProcessor.canAfford(pool, ActionProcessor.costOf(state, action))
    }

    /** Walks the chain from raw materials up, so it names the first broken stage and not everything after it. */
    private fun missingInput(
        body: BodyState,
        state: GameState
    ): Problem.MissingInput? {
        val rates = BodyProductionStep.computeNetRatesPerSec(body, state)
        // Reactors keep going without Helium-3, so they come last.
        val stages = BodyProductionStep.stageOrder - ModuleType.FUSION_REACTOR + ModuleType.FUSION_REACTOR
        val installed = stages.filter { type -> body.pads.any { it.activeType == type } }
        return installed.firstNotNullOfOrNull { consumer ->
            Catalog.moduleDef(consumer).inputsPerSec.entries
                .firstOrNull { (resource, perSec) ->
                    val reserve = BuilderReserve.target(body, resource)
                    val short = body.stock(resource) <= reserve + perSec * SHORTAGE_BUFFER_SEC
                    short && (rates[resource] ?: 0.0) < 0.0
                }?.let { Problem.MissingInput(consumer, it.key) }
        }
    }

    /** Having no space is fine as long as another building takes the goods right away. */
    private fun noSpace(body: BodyState): Problem.NoSpace? {
        val built = body.builtPads().mapNotNull { pad -> pad.activeType?.let { Catalog.moduleDef(it) } }
        val passedOn = built.filter { it.type != ModuleType.FUSION_REACTOR }.flatMap { it.inputsPerSec.keys }.toSet()
        return built.flatMap { it.outputsPerSec.keys }
            .firstOrNull { it !in passedOn && CommonSilo.spaceFor(body.silo, it) <= 0.0 }
            ?.let { Problem.NoSpace(it) }
    }
}
