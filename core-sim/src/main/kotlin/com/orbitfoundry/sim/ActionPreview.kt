package com.orbitfoundry.sim

data class Change(
    val before: Double,
    val after: Double
)

/** What an action would change, measured by carrying it out on a copy of the game. */
data class ActionEffect(
    val rates: Map<ResourceType, Double>,
    val powerProduced: Double,
    val powerNeeded: Double,
    val sparePower: Change,
    /** All the space of the common silo together. */
    val storage: Double,
    val space: Map<ResourceType, Double>,
    val power: Change,
    val heat: Map<DistrictId, Change>,
    /** In °F, for every district the action warms or cools. */
    val temperature: Map<DistrictId, Change>,
    /** What the building itself will do. Null if the action isn't about one, or if it would be closed. */
    val building: BuildingReport? = null,
    /** How much more energy the batteries hold, in power for one second. */
    val battery: Double = 0.0,
    /** Only where the sun sets. */
    val night: NightChange? = null,
    /** Null if a push would reach as far and last as long as before. */
    val push: PushChange? = null,
    /** How fast drills are in the districts where the action changes that, see [Ice]. */
    val drills: Map<DistrictId, Change> = emptyMap()
)

data class PushChange(
    val before: OverdriveReach,
    val after: OverdriveReach
)

data class NightChange(
    val before: NightOutlook,
    val after: NightOutlook
)

enum class GrowthChoice {
    UPGRADE,
    BUILD_NEW
}

object ActionPreview {
    private const val EPSILON = 1e-9
    private const val PLENTY = 1e15
    private val worth =
        mapOf(
            ResourceType.ALLOYS to 2.0,
            ResourceType.COMPONENTS to 4.0,
            ResourceType.HULLS to 8.0,
            ResourceType.HELIUM3 to 8.0,
            ResourceType.SILICA to 8.0,
            ResourceType.TITANIUM to 8.0,
            ResourceType.CRYO_ICE to 8.0
        )

    /** Null when the action is impossible for a reason other than its price. */
    fun of(
        state: GameState,
        bodyId: BodyId,
        event: SimInputEvent
    ): ActionEffect? {
        val before = state.body(bodyId)
        val funded = state.withBody(before.copy(stockpiles = ResourceType.entries.associateWith { PLENTY }))
        val events = mutableListOf<SimEmittedEvent>()
        val after = ActionProcessor.processEvent(funded, event, events)
        if (events.any { it is SimEmittedEvent.ActionRejected }) return null
        val changed = after.body(bodyId)
        // A change of version is judged by how the building runs once it is open again.
        val settled =
            when (event) {
                is SimInputEvent.ChooseEvolution ->
                    changed.copy(
                        pads = changed.pads.map { if (it.index == event.padIndex) it.copy(refitSec = 0.0) else it }
                    )
                is SiloInputEvent.ChooseVersion -> changed.copy(silo = changed.silo.copy(refitSec = 0.0))
                else -> changed
            }
        // The building is judged by the goods and the space there really are.
        val real = after.withBody(settled.copy(stockpiles = before.stockpiles))
        val building = padOf(event)?.let { BuildingReport.of(real, bodyId, it) }
        return compare(before, state, settled, after.withBody(settled)).copy(building = building)
    }

    private fun padOf(event: SimInputEvent): Int? =
        when (event) {
            is SimInputEvent.UpgradeModule -> event.padIndex
            is SimInputEvent.ChooseEvolution -> event.padIndex
            is SimInputEvent.SwapModule -> event.padIndex
            is SimInputEvent.BuildModule -> event.padIndex
            is SimInputEvent.ConvertToFusion -> event.padIndex
            else -> null
        }

    /**
     * Which gives more for the price: raising this building, or another one on a free pad. Null when there is no choice,
     * and for a factory that is slowed down, because more power or cooling helps it more than either.
     */
    fun growthChoice(
        now: GameState,
        bodyId: BodyId,
        padIndex: Int
    ): GrowthChoice? {
        val state = Nights.byDay(now, bodyId)
        val body = state.body(bodyId)
        val pad = body.pads.getOrNull(padIndex)
        val type = pad?.activeType
        if (pad == null || type == null || pad.level >= Catalog.MAX_LEVEL) return null
        // A second helper in reach adds nothing.
        if (Catalog.moduleDef(type).let { it.help + it.saves + it.savesPower } > 0.0) return null
        val home = Districts.districtOf(bodyId, padIndex)
        if (home != null && isSlowedFactory(state, body, home, type)) return null
        val cools = Catalog.moduleDef(type).coolingProvided > 0.0
        val places = body.freePads().filter { !cools || Districts.districtOf(bodyId, it.index) == home }
        val best =
            places.maxOfOrNull { gain(state, bodyId, type, home, SimInputEvent.BuildModule(bodyId, it.index, type)) }
        val raise = gain(state, bodyId, type, home, SimInputEvent.UpgradeModule(bodyId, padIndex))
        val raisePrice = worthOf(Modernization.costForLevel(type, pad.level + 1, bodyId))
        val newPrice = worthOf(Catalog.moduleCostForLevel(type, 1))
        return when {
            best == null -> null
            raise / raisePrice >= best / newPrice -> GrowthChoice.UPGRADE
            else -> GrowthChoice.BUILD_NEW
        }
    }

    /** Higher levels take goods from further down the chain, and those are harder to come by. */
    private fun worthOf(price: Map<ResourceType, Double>): Double =
        price.entries.sumOf { (resource, amount) -> amount * (worth[resource] ?: 1.0) }

    private fun isSlowedFactory(
        state: GameState,
        body: BodyState,
        district: DistrictId,
        type: ModuleType
    ): Boolean =
        Catalog.moduleDef(type).outputsPerSec.isNotEmpty() &&
            ThrottleCalculator.computeBodyBudget(body, state).throttleFor(district) < 1.0

    /** How much more of the building's own product an action gives. */
    private fun gain(
        state: GameState,
        bodyId: BodyId,
        type: ModuleType,
        district: DistrictId?,
        event: SimInputEvent
    ): Double {
        val effect = of(state, bodyId, event) ?: return 0.0
        val def = Catalog.moduleDef(type)
        val product = def.outputsPerSec.keys.firstOrNull()
        return when {
            product != null -> effect.rates[product] ?: 0.0
            def.powerProduced > 0.0 -> effect.powerProduced
            def.storage > 0.0 -> effect.battery
            def.coolingProvided > 0.0 -> effect.heat[district]?.let { it.after - it.before } ?: 0.0
            else -> 0.0
        }
    }

    private fun compare(
        before: BodyState,
        beforeState: GameState,
        after: BodyState,
        afterState: GameState
    ): ActionEffect {
        val was = ThrottleCalculator.computeBodyBudget(before, beforeState)
        val now = ThrottleCalculator.computeBodyBudget(after, afterState)
        val oldRates = BodyProductionStep.computeNetRatesPerSec(before, beforeState)
        val newRates = BodyProductionStep.computeNetRatesPerSec(after, afterState)
        val rates =
            ResourceType.entries
                .associateWith { (newRates[it] ?: 0.0) - (oldRates[it] ?: 0.0) }
                .filterValues { kotlin.math.abs(it) > EPSILON }
        val heat =
            now.districts
                .mapValues { (id, district) ->
                    Change(was.districts[id]?.thermalRatio ?: 1.0, district.thermalRatio)
                }.filterValues { kotlin.math.abs(it.after - it.before) > EPSILON }
        val base = Catalog.bodyDef(before.id).baseTemperature
        val temperature =
            now.districts
                .mapValues { (id, district) -> Change(was.districts[id]?.temperature ?: base, district.temperature) }
                .filterValues { kotlin.math.abs(it.after - it.before) > EPSILON }
        val oldPush = Overdrive.reachOf(before)
        val newPush = Overdrive.reachOf(after)
        return ActionEffect(
            rates = rates,
            powerProduced = now.powerProduced - was.powerProduced,
            powerNeeded = now.powerDemand - was.powerDemand,
            sparePower = Change(was.sparePower, now.sparePower),
            storage = CommonSilo.capacity(after.silo) - CommonSilo.capacity(before.silo),
            space =
                after.silo.known
                    .associateWith {
                        CommonSilo.spaceFor(after.silo, it) - CommonSilo.spaceFor(before.silo, it)
                    }.filterValues { kotlin.math.abs(it) > EPSILON },
            power = Change(was.powerRatio, now.powerRatio),
            heat = heat,
            temperature = temperature,
            battery = now.batteryCapacity - was.batteryCapacity,
            night =
                Nights.outlook(before, beforeState)?.let { old ->
                    Nights.outlook(after, afterState)?.let { NightChange(old, it) }
                },
            push = PushChange(oldPush, newPush).takeIf { newPush != oldPush },
            drills =
                now.districts
                    .mapValues { (id, district) -> Change(was.districts[id]?.drillWork ?: 1.0, district.drillWork) }
                    .filter { (id, change) -> change.after != change.before && Ice.hasDrill(after, id) }
        )
    }
}
