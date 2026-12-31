package com.orbitfoundry.sim

sealed interface SimInputEvent {
    data class BuildModule(
        val bodyId: BodyId,
        val slotIndex: Int,
        val moduleType: ModuleType
    ) : SimInputEvent

    data class UpgradeModule(
        val bodyId: BodyId,
        val slotIndex: Int
    ) : SimInputEvent

    data class DismantleModule(
        val bodyId: BodyId,
        val slotIndex: Int
    ) : SimInputEvent

    data class SwapModule(
        val bodyId: BodyId,
        val slotIndex: Int,
        val newModuleType: ModuleType
    ) : SimInputEvent

    /** Trades the contents of two slots, levels included, for free. The target may be empty. */
    data class MoveModule(
        val bodyId: BodyId,
        val fromSlot: Int,
        val toSlot: Int
    ) : SimInputEvent

    data class ExpandRingSlot(val bodyId: BodyId) : SimInputEvent

    data class UnlockBody(val bodyId: BodyId) : SimInputEvent

    data class CreateOrUpdateRoute(
        val routeId: String? = null,
        val sourceBody: BodyId,
        val destination: RouteDestination,
        val resource: ResourceType,
        val batchSize: Double
    ) : SimInputEvent

    data class ToggleRoute(val routeId: String, val enabled: Boolean) : SimInputEvent

    data class RemoveRoute(val routeId: String) : SimInputEvent

    data class SelectTech(val techChoiceId: TechChoiceId) : SimInputEvent

    data object TriggerOverdrive : SimInputEvent

    data object ClaimBoostShuttle : SimInputEvent

    data object TriggerFtlJump : SimInputEvent

    data class SelectFtlPerk(val perkId: FtlBlueprintPerkId) : SimInputEvent

    data object MarkZoomedOutForFtue : SimInputEvent

    data class UpdateSettings(val settings: SettingsState) : SimInputEvent
}

sealed interface SimEmittedEvent {
    data class ActionRejected(val reason: RejectionReason) : SimEmittedEvent

    data class ModuleBuilt(val bodyId: BodyId, val slotIndex: Int, val moduleType: ModuleType) : SimEmittedEvent

    data class ModuleUpgraded(val bodyId: BodyId, val slotIndex: Int, val newLevel: Int) : SimEmittedEvent

    data class ModuleDismantled(
        val bodyId: BodyId,
        val slotIndex: Int,
        val refunded: Map<ResourceType, Double>
    ) : SimEmittedEvent

    data class ModuleSwapped(
        val bodyId: BodyId,
        val slotIndex: Int,
        val newModuleType: ModuleType
    ) : SimEmittedEvent

    data class ModuleMoved(val bodyId: BodyId, val fromSlot: Int, val toSlot: Int) : SimEmittedEvent

    data class SlotExpanded(val bodyId: BodyId, val newSlotCount: Int) : SimEmittedEvent

    data class BodyUnlocked(val bodyId: BodyId) : SimEmittedEvent

    data class RouteUpdated(val routeId: String) : SimEmittedEvent

    data class ShuttleLaunched(val shuttleId: String, val resource: ResourceType, val amount: Double) : SimEmittedEvent

    data class ShuttleDelivered(val shuttleId: String, val resource: ResourceType, val amount: Double) : SimEmittedEvent

    data class RetroUpgradeUnlocked(
        val upgradeId: RetroUpgradeId,
        val affectedBodies: List<BodyId>
    ) : SimEmittedEvent

    data class DysonSegmentCompleted(val completed: Int, val total: Int) : SimEmittedEvent

    data class DysonMilestoneReached(val milestone: DysonMilestone) : SimEmittedEvent

    data class TechSelected(val techChoiceId: TechChoiceId) : SimEmittedEvent

    data object OverdriveActivated : SimEmittedEvent

    data class BoostShuttleClaimed(
        val rewards: Map<ResourceType, Double> = emptyMap(),
        val wasCapped: Boolean = false
    ) : SimEmittedEvent

    data class FtlJumpCompleted(val newSystemName: String, val jumpsCompleted: Int) : SimEmittedEvent

    data class FtlPerkSelected(val perkId: FtlBlueprintPerkId, val newRank: Int) : SimEmittedEvent

    data class AchievementUnlocked(val achievementId: String) : SimEmittedEvent
}

data class StepResult(
    val state: GameState,
    val emittedEvents: List<SimEmittedEvent>
)
