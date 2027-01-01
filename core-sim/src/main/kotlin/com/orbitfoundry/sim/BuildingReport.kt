package com.orbitfoundry.sim

/** Why a building makes less than its power and cooling allow. */
enum class WaitReason {
    MATERIALS,
    SPACE
}

/** What a building does right now, as the simulation itself works it out. */
data class BuildingReport(
    val made: Map<ResourceType, Double>,
    /** What it would make with enough power, cooling, materials and space. */
    val possible: Map<ResourceType, Double>,
    val used: Map<ResourceType, Double>,
    val powerMade: Double,
    val powerUsed: Double,
    val cooling: Double,
    /** The temperature of its district without it and with it, in °F. */
    val temperature: Change,
    val waitsFor: WaitReason?,
    /** For a battery, the energy it can hold. */
    val storage: Double = 0.0,
    /** For a Launch Pad, what one ship carries. */
    val cargo: Double = 0.0,
    /** For a Robot Hub, how much more the factories in reach make. */
    val help: Double = 0.0,
    /** For a Reclaimer, how much less the factories in reach need. */
    val saves: Double = 0.0,
    /** For a Superconductor, how much less power the buildings in reach need. */
    val savesPower: Double = 0.0
) {
    companion object {
        private const val NEARLY = 0.99

        /** Null for an empty pad and for a building that is closed at the moment. */
        fun of(
            state: GameState,
            bodyId: BodyId,
            padIndex: Int
        ): BuildingReport? {
            val body = state.body(bodyId)
            val pad = body.pads.getOrNull(padIndex) ?: return null
            val district = Districts.districtOf(bodyId, padIndex)
            val load = ThrottleCalculator.padLoad(body, state, pad)
            val def = Evolutions.workingDef(pad)
            if (district == null || load == null || def == null) return null
            val budget = ThrottleCalculator.computeBodyBudget(body, state)
            val work = BodyProductionStep.workloads(body, state).firstOrNull { it.padIndex == padIndex }
            val scale =
                Catalog.outputScale(pad.level, bodyId) * Overdrive.outputFactor(state, district) *
                    Weather.workFactor(pad.activeType, body, state) *
                    Deposits.workFactor(pad.activeType, body, padIndex)
            val boost = DistrictLinks.outputMultiplier(body, padIndex)
            val possible = def.outputsPerSec.mapValues { (_, rate) -> rate * scale * boost }
            val made = possible.mapValues { (resource, _) -> work?.made?.get(resource) ?: 0.0 }
            val cold = Ice.workFactor(pad.activeType, budget.districts[district])
            val allowed = budget.throttleFor(district) * cold * NEARLY
            val isWaiting = possible.any { (resource, rate) -> made.getValue(resource) < rate * allowed }
            val isFull = made.keys.any { body.stock(it) >= CommonSilo.spaceFor(body.silo, it) * NEARLY }
            return BuildingReport(
                made = made,
                possible = possible,
                used = def.inputsPerSec.mapValues { (resource, _) -> work?.used?.get(resource) ?: 0.0 },
                powerMade = load.produced * (budget.districts[district]?.thermalThrottle ?: 1.0),
                powerUsed = load.demand,
                cooling = load.cooling,
                temperature = warming(bodyId, budget.districts[district], load),
                waitsFor =
                    when {
                        !isWaiting -> null
                        isFull -> WaitReason.SPACE
                        else -> WaitReason.MATERIALS
                    },
                storage = load.storage,
                cargo = Shipping.cargoOf(body, pad),
                help = DistrictLinks.helpOf(body, pad),
                saves = DistrictLinks.savingOf(body, pad),
                savesPower = DistrictLinks.powerSavingOf(body, pad)
            )
        }

        private fun warming(
            bodyId: BodyId,
            district: DistrictBudget?,
            load: PadLoad
        ): Change {
            if (district == null) return Change(0.0, 0.0)
            val without = Temperature.of(bodyId, district.heat - load.heat, district.cooling - load.cooling - load.ice)
            return Change(without, district.temperature)
        }
    }
}
