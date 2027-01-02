package com.orbitfoundry.sim

import kotlin.math.max
import kotlin.math.min

object BodyProductionStep {
    /**
     * Raw materials first, so one tick can carry ore all the way to hulls. Reactors come before everything, because
     * their power rests on what was in stock when the tick began.
     */
    val stageOrder: List<ModuleType> =
        listOf(
            ModuleType.FUSION_REACTOR,
            ModuleType.ORE_EXTRACTOR,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.SILICA_SIFTER,
            ModuleType.TITANIUM_MINER,
            ModuleType.ICE_DRILL,
            ModuleType.FUEL_REFINERY,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD
        )

    /** [pace] is how fast the factories work. Power, batteries and rebuilding go on as always. */
    fun advanceBodies(
        state: GameState,
        deltaSec: Double,
        pace: Double = 1.0
    ): Map<BodyId, BodyState> =
        if (deltaSec <= 0.0) {
            state.bodies
        } else {
            state.bodies.mapValues { (_, body) ->
                if (body.unlocked) {
                    Evolutions.advanceRefits(
                        advanceBody(body, state, deltaSec, pace),
                        deltaSec
                    )
                } else {
                    body
                }
            }
        }

    /** What the planet makes and uses at this moment if no building runs out of input. */
    fun computeNetRatesPerSec(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        if (!body.unlocked) return emptyMap()
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val rates = mutableMapOf<ResourceType, Double>()
        for (pad in body.builtPads()) {
            val def = Evolutions.workingDef(pad) ?: continue
            val work = workRate(body, pad, budget, state)
            val boost = DistrictLinks.outputMultiplier(body, pad.index)
            val need = DistrictLinks.inputMultiplier(body, pad.index)
            for ((resource, amount) in def.inputsPerSec) {
                rates[resource] = (rates[resource] ?: 0.0) - amount * work * need
            }
            for ((resource, amount) in def.outputsPerSec) {
                rates[resource] = (rates[resource] ?: 0.0) + amount * work * boost
            }
        }
        return rates
    }

    /** How fast the stock really changes right now, with shortages and full storage counted in. */
    fun observedRatesPerSec(
        body: BodyState,
        state: GameState
    ): Map<ResourceType, Double> {
        if (!body.unlocked) return emptyMap()
        val after = advanceBody(body, state, deltaSec = 1.0)
        return ResourceType.entries.associateWith { after.stock(it) - body.stock(it) }
    }

    /** For each building, how much of its full speed it really works at right now. 0 means it stands still. */
    fun activity(
        body: BodyState,
        state: GameState
    ): Map<Int, Double> {
        if (!body.unlocked) return emptyMap()
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        val busy = mutableMapOf<Int, Double>()
        advanceBody(body, state, deltaSec = 1.0) { job, done -> busy[job.pad.index] = done / job.work }
        return body.builtPads().associate { pad ->
            val def = Evolutions.workingDef(pad) ?: return@associate pad.index to 0.0
            val district = Districts.districtOf(body.id, pad.index)
            val speed = district?.let { budget.throttleFor(it) } ?: 1.0
            val heatSpeed = budget.districts[district]?.thermalThrottle ?: 1.0
            val cold = Ice.workFactor(pad.activeType, budget.districts[district])
            pad.index to
                when {
                    pad.activeType == ModuleType.SOLAR_ARRAY -> Nights.sunAt(body, state, district) * heatSpeed
                    def.powerProduced > 0.0 -> heatSpeed
                    def.storage > 0.0 -> 1.0
                    def.coolingProvided > 0.0 -> coolingShare(budget.districts[district])
                    def.help + def.saves + def.savesPower > 0.0 -> speed
                    def.outputsPerSec.isEmpty() -> 0.0
                    else -> speed * cold * (busy[pad.index] ?: 0.0)
                }
        }
    }

    /** What every building really makes and uses per second right now. */
    fun workloads(
        body: BodyState,
        state: GameState
    ): List<Workload> {
        if (!body.unlocked) return emptyList()
        val loads = mutableListOf<Workload>()
        advanceBody(body, state, deltaSec = 1.0) { job, done ->
            val made = job.def.outputsPerSec.mapValues { (_, rate) -> rate * done * job.boost }
            loads += Workload(job.pad.index, made, job.needs.mapValues { (_, rate) -> rate * done })
        }
        return loads
    }

    private fun coolingShare(district: DistrictBudget?): Double =
        if (district == null || district.cooling <= 0.0) 0.0 else (district.heat / district.cooling).coerceIn(0.0, 1.0)

    private fun workRate(
        body: BodyState,
        pad: Pad,
        budget: BodyBudget,
        state: GameState
    ): Double {
        val district = Districts.districtOf(body.id, pad.index)
        // A reactor doesn't wait for its own power.
        val isReactor = pad.activeType == ModuleType.FUSION_REACTOR
        val throttle = if (isReactor || district == null) 1.0 else budget.throttleFor(district)
        val weather = Weather.workFactor(pad.activeType, body, state)
        val cold = Ice.workFactor(pad.activeType, budget.districts[district])
        val nature = weather * cold * Deposits.workFactor(pad.activeType, body, pad.index)
        val dyson = DysonSphere.productionFactor(state, pad.activeType)
        val scale = Catalog.outputScale(pad.level, body.id) * throttle * nature
        return scale * Overdrive.outputFactor(state, district) * dyson
    }

    /** What one building could do in this tick. */
    private class Job(
        val pad: Pad,
        val def: ModuleDefinition,
        val work: Double,
        val boost: Double,
        /** What it uses per second, after a Reclaimer has taken its share. */
        val needs: Map<ResourceType, Double>
    ) {
        /** What there is room for. */
        var wanted = work

        fun made(resource: ResourceType): Double = (def.outputsPerSec[resource] ?: 0.0) * work * boost
    }

    private fun jobsOf(
        body: BodyState,
        state: GameState,
        budget: BodyBudget,
        workSec: Double
    ): List<List<Job>> =
        stageOrder.map { stage ->
            body.pads.filter { it.activeType == stage }.mapNotNull { pad ->
                Evolutions.workingDef(pad)?.let { def ->
                    val work = workRate(body, pad, budget, state) * workSec
                    val need = DistrictLinks.inputMultiplier(body, pad.index)
                    val needs = if (need < 1.0) def.inputsPerSec.mapValues { it.value * need } else def.inputsPerSec
                    Job(pad, def, work, DistrictLinks.outputMultiplier(body, pad.index), needs)
                }
            }
        }

    /**
     * From the last stage back to the first, so each one knows how much the next will take. Without any room in the
     * silo a factory makes just what the next one takes. If nobody takes it, it waits and uses nothing up. Makers of
     * the same thing slow down together.
     */
    private fun limitToRoom(
        body: BodyState,
        stages: List<List<Job>>
    ) {
        val taken = mutableMapOf<ResourceType, Double>()
        for (jobs in stages.asReversed()) {
            val open =
                jobs.flatMap { it.def.outputsPerSec.keys }.distinct().associateWith { resource ->
                    val space = CommonSilo.spaceFor(body.silo, resource)
                    val room = space - body.stock(resource) + (taken[resource] ?: 0.0)
                    val made = jobs.sumOf { it.made(resource) }
                    if (made <= 0.0) 1.0 else (room / made).coerceIn(0.0, 1.0)
                }
            for (job in jobs) {
                job.wanted = job.work * (job.def.outputsPerSec.keys.maxOfOrNull { open.getValue(it) } ?: 1.0)
                for ((resource, rate) in job.needs) {
                    taken[resource] = (taken[resource] ?: 0.0) + rate * job.wanted
                }
            }
        }
    }

    /** [onRun] is told how much work each building really got done. */
    private fun advanceBody(
        body: BodyState,
        state: GameState,
        deltaSec: Double,
        pace: Double = 1.0,
        onRun: (job: Job, done: Double) -> Unit = { _, _ -> }
    ): BodyState {
        val budget = ThrottleCalculator.computeBodyBudget(body, state, deltaSec)
        val stages = jobsOf(body, state, budget, deltaSec * pace)
        limitToRoom(body, stages)
        val pool = body.stockpiles.toMutableMap()
        val held = mutableMapOf<ResourceType, Double>()
        val worked = mutableMapOf<Int, Double>()
        for (jobs in stages) {
            // Whatever makes a resource runs before anything that uses it, so all of this tick's output is in by now.
            for (resource in jobs.flatMap { it.def.inputsPerSec.keys }) {
                held.getOrPut(resource) {
                    val stock = body.stock(resource)
                    BuilderReserve.held(BuilderReserve.target(body, resource), stock, (pool[resource] ?: 0.0) - stock)
                }
            }
            for (job in jobs) {
                val done = run(job, pool, held)
                worked[job.pad.index] = done / fullSpeed(body, job.pad)
                if (job.work > 0.0) onRun(job, done)
            }
        }
        // Production never fills past the space there is, but stock already above it (a refund) is kept.
        val capped =
            pool.mapValues { (resource, value) ->
                val limit = max(CommonSilo.spaceFor(body.silo, resource), body.stock(resource))
                if (value.isNaN() || value < 0.0) 0.0 else min(value, limit)
            }
        val charge = min(body.charge, budget.batteryCapacity) + budget.batteryFlow * deltaSec
        return body.copy(
            stockpiles = capped,
            charge = charge.coerceIn(0.0, budget.batteryCapacity),
            rocks = Deposits.advance(body, state, deltaSec, worked)
        )
    }

    /** What a miner gets done in a second when nothing holds it up, on the rock it has now. */
    private fun fullSpeed(
        body: BodyState,
        pad: Pad
    ): Double = Catalog.outputScale(pad.level, body.id) * Deposits.workFactor(pad.activeType, body, pad.index)

    /** Returns how much work the building got done with the materials there are. */
    private fun run(
        job: Job,
        pool: MutableMap<ResourceType, Double>,
        held: Map<ResourceType, Double>
    ): Double {
        val fed =
            job.needs.entries.minOfOrNull { (resource, rate) ->
                val needed = rate * job.wanted
                val free = (pool[resource] ?: 0.0) - (held[resource] ?: 0.0)
                if (needed <= 0.0) 1.0 else (free / needed).coerceIn(0.0, 1.0)
            } ?: 1.0
        val done = job.wanted * fed
        for ((resource, rate) in job.needs) {
            pool[resource] = ((pool[resource] ?: 0.0) - rate * done).coerceAtLeast(0.0)
        }
        for ((resource, rate) in job.def.outputsPerSec) {
            pool[resource] = (pool[resource] ?: 0.0) + rate * done * job.boost
        }
        return done
    }
}
