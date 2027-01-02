package com.orbitfoundry.sim

sealed interface SimInputEvent {
    data class BuildModule(val bodyId: BodyId, val padIndex: Int, val moduleType: ModuleType) : SimInputEvent

    data class UpgradeModule(val bodyId: BodyId, val padIndex: Int) : SimInputEvent

    data class DismantleModule(val bodyId: BodyId, val padIndex: Int) : SimInputEvent

    data class SwapModule(val bodyId: BodyId, val padIndex: Int, val newModuleType: ModuleType) : SimInputEvent

    /** Trades the contents of two pads, levels included, for free. The target may be empty. */
    data class MoveModule(val bodyId: BodyId, val fromPad: Int, val toPad: Int) : SimInputEvent

    data class OpenDistrict(val districtId: DistrictId) : SimInputEvent

    /** Turns a solar panel into a Fusion Reactor. It keeps its level and its choices. */
    data class ConvertToFusion(val bodyId: BodyId, val padIndex: Int) : SimInputEvent

    data class ConfigureShipment(
        val bodyId: BodyId,
        val padIndex: Int,
        val target: BodyId,
        val manifest: Map<ResourceType, Double>,
        val toDysonStation: Boolean = false
    ) : SimInputEvent

    data class ClearShipment(val bodyId: BodyId, val padIndex: Int) : SimInputEvent

    data class PauseShipment(val bodyId: BodyId, val padIndex: Int, val isPaused: Boolean) : SimInputEvent

    data class LaunchShipmentNow(val bodyId: BodyId, val padIndex: Int) : SimInputEvent

    data class TriggerOverdrive(val districtId: DistrictId) : SimInputEvent

    data class ChooseEvolution(
        val bodyId: BodyId,
        val padIndex: Int,
        val tier: EvolutionTier,
        val option: EvolutionOption
    ) : SimInputEvent

    data class DeliverToProject(val projectId: ProjectId) : SimInputEvent

    data class LaunchProject(val projectId: ProjectId) : SimInputEvent

    data class StartDysonPartBuild(val part: ProjectId) : SimInputEvent

    data class DeployDysonPart(val part: ProjectId) : SimInputEvent

    data object CatchSupplyShuttle : SimInputEvent

    data class UpdateSettings(val settings: SettingsState) : SimInputEvent

    /** See [CheatCodes]. */
    data class EnterCode(val text: String) : SimInputEvent
}

/** Everything the player can do with the common silo. */
sealed interface SiloInputEvent : SimInputEvent {
    val bodyId: BodyId

    data class Upgrade(override val bodyId: BodyId) : SiloInputEvent

    data class ChooseVersion(override val bodyId: BodyId, val option: EvolutionOption) : SiloInputEvent

    /** Splits the space anew. Has to name every resource the silo knows, and may leave some space unused. */
    data class AssignSpace(override val bodyId: BodyId, val shares: Map<ResourceType, Double>) : SiloInputEvent
}

sealed interface SimEmittedEvent {
    data class ActionRejected(val reason: RejectionReason) : SimEmittedEvent

    data class ModuleBuilt(val bodyId: BodyId, val padIndex: Int, val moduleType: ModuleType) : SimEmittedEvent

    data class ModuleUpgraded(
        val bodyId: BodyId,
        val padIndex: Int,
        val moduleType: ModuleType,
        val newLevel: Int
    ) : SimEmittedEvent

    data class ModuleDismantled(
        val bodyId: BodyId,
        val padIndex: Int,
        val refunded: Map<ResourceType, Double>
    ) : SimEmittedEvent

    data class ModuleSwapped(val bodyId: BodyId, val padIndex: Int, val newModuleType: ModuleType) : SimEmittedEvent

    data class ModuleMoved(val bodyId: BodyId, val fromPad: Int, val toPad: Int) : SimEmittedEvent

    data class SiloUpgraded(val bodyId: BodyId, val newLevel: Int) : SimEmittedEvent

    data class SiloVersionChosen(val bodyId: BodyId, val option: EvolutionOption) : SimEmittedEvent

    /** [lost] is what no longer fitted. */
    data class SpaceAssigned(val bodyId: BodyId, val lost: Map<ResourceType, Double>) : SimEmittedEvent

    data class DistrictOpened(val districtId: DistrictId) : SimEmittedEvent

    data class ConvertedToFusion(val bodyId: BodyId, val padIndex: Int) : SimEmittedEvent

    /** The first landing on a new world. */
    data class WorldReached(val bodyId: BodyId) : SimEmittedEvent

    data class ShuttleLaunched(val shuttle: ShuttleInFlight) : SimEmittedEvent

    data class ShuttleDelivered(val shuttle: ShuttleInFlight) : SimEmittedEvent

    data class OverdriveActivated(val districtId: DistrictId) : SimEmittedEvent

    data class EvolutionChosen(
        val bodyId: BodyId,
        val padIndex: Int,
        val moduleType: ModuleType,
        val tier: EvolutionTier,
        val option: EvolutionOption
    ) : SimEmittedEvent

    data class IdeaFound(val projectId: ProjectId) : SimEmittedEvent

    data class ProjectDelivered(val projectId: ProjectId, val delivered: Int) : SimEmittedEvent

    /** A flight that falls short may be tried again right away. */
    data class ProjectLaunched(val projectId: ProjectId, val reachedGoal: Boolean) : SimEmittedEvent

    data class ProjectDone(val projectId: ProjectId) : SimEmittedEvent

    data class DysonBuildCompleted(val part: ProjectId) : SimEmittedEvent

    data class CrewSpoke(val line: CrewLine) : SimEmittedEvent

    data class SupplyCaught(
        val kind: SupplyKind,
        val rewards: Map<ResourceType, Double>,
        val wasCapped: Boolean
    ) : SimEmittedEvent

    data object CodeWorked : SimEmittedEvent

    data class AchievementUnlocked(val achievementId: String) : SimEmittedEvent
}

data class StepResult(
    val state: GameState,
    val emittedEvents: List<SimEmittedEvent>
)
