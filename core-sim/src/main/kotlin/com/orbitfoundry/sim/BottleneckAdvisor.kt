package com.orbitfoundry.sim

/** The one thing most worth fixing on a ring. */
sealed interface Bottleneck {
    data class LowPower(val fix: ModuleType) : Bottleneck

    data object StormPower : Bottleneck

    data class Overheating(val fix: ModuleType) : Bottleneck

    data class MissingInput(
        val consumer: ModuleType,
        val resource: ResourceType,
        val producer: ModuleType
    ) : Bottleneck

    data object RoutesNeedFuel : Bottleneck

    data class StorageCapBlocked(
        val moduleType: ModuleType,
        val resource: ResourceType,
        val requiredAmount: Double,
        val currentCap: Double
    ) : Bottleneck

    data class StorageFull(val resource: ResourceType) : Bottleneck
}

object BottleneckAdvisor {
    private const val SHORTAGE_BUFFER_SEC = 30.0
    private const val WORTHWHILE_SOLAR = 0.5

    fun findBottleneck(
        body: BodyState,
        state: GameState
    ): Bottleneck? {
        if (!body.unlocked) return null
        val budget = ThrottleCalculator.computeBodyBudget(body, state)
        return throttleBottleneck(body, state, budget)
            ?: storageCapBlocked(body, budget)
            ?: missingInput(body, state)
            ?: Bottleneck.RoutesNeedFuel.takeIf { routesLackFuel(body, state) }
            ?: fullStorage(body, budget)
    }

    private fun storageCapBlocked(
        body: BodyState,
        budget: BodyBudget
    ): Bottleneck.StorageCapBlocked? =
        body.slots.firstNotNullOfOrNull { slot ->
            val type = slot.moduleType
            if (type == null || slot.level <= 0 || slot.level >= Catalog.moduleDef(type).maxLevel) {
                null
            } else {
                val cost = Catalog.moduleCostForLevel(type, slot.level + 1)
                cost.entries
                    .firstOrNull { (_, needed) -> needed > budget.storageCap }
                    ?.let { (resource, needed) ->
                        Bottleneck.StorageCapBlocked(
                            moduleType = type,
                            resource = resource,
                            requiredAmount = needed,
                            currentCap = budget.storageCap
                        )
                    }
            }
        }

    private fun throttleBottleneck(
        body: BodyState,
        state: GameState,
        budget: BodyBudget
    ): Bottleneck? {
        val powerIsWorse = budget.powerRatio <= budget.thermalRatio
        val storming = BodyRules.stormFraction(body.id, state, 0.0) > 0.0
        val hasSolar = body.slots.any { it.moduleType == ModuleType.SOLAR_ARRAY }
        return when {
            budget.throttleFactor >= 1.0 -> null
            powerIsWorse && storming && hasSolar -> Bottleneck.StormPower
            powerIsWorse -> Bottleneck.LowPower(powerFix(body.id))
            else -> Bottleneck.Overheating(ModuleType.RADIATOR_FIN)
        }
    }

    private fun powerFix(bodyId: BodyId): ModuleType =
        if (Catalog.bodyDef(bodyId).solarMultiplier >= WORTHWHILE_SOLAR) {
            ModuleType.SOLAR_ARRAY
        } else {
            ModuleType.FUSION_REACTOR
        }

    /** Walks the chain from raw materials up, so it names the first broken stage and not everything after it. */
    private fun missingInput(
        body: BodyState,
        state: GameState
    ): Bottleneck.MissingInput? {
        val rates = BodyProductionStep.computeNetRatesPerSec(body, state)
        val installed = BodyProductionStep.stageOrder.filter { type -> body.slots.any { it.moduleType == type } }
        return installed.firstNotNullOfOrNull { consumer ->
            Catalog.moduleDef(consumer).inputsPerSec.firstNotNullOfOrNull { (resource, perSec) ->
                val stock = body.stockpiles[resource] ?: 0.0
                val short = stock < perSec * SHORTAGE_BUFFER_SEC && (rates[resource] ?: 0.0) < 0.0
                val producer = Catalog.producerOf(resource)
                if (short && producer != null) Bottleneck.MissingInput(consumer, resource, producer) else null
            }
        }
    }

    private fun routesLackFuel(
        body: BodyState,
        state: GameState
    ): Boolean {
        val fuel = body.stockpiles[ResourceType.FUEL] ?: 0.0
        return state.routes.any { route ->
            route.enabled &&
                route.sourceBody == body.id &&
                fuel < CargoLogisticsStep.launchFuelCost(body.id, state, route.destination)
        }
    }

    private fun fullStorage(
        body: BodyState,
        budget: BodyBudget
    ): Bottleneck.StorageFull? =
        ResourceType.entries
            .firstOrNull { resource ->
                (body.stockpiles[resource] ?: 0.0) >= budget.storageCap &&
                    body.slots.any { slot -> slot.moduleType?.let { produces(it, resource) } == true }
            }?.let { Bottleneck.StorageFull(it) }

    private fun produces(
        type: ModuleType,
        resource: ResourceType
    ): Boolean = resource in Catalog.moduleDef(type).outputsPerSec
}
