package com.orbitfoundry.app.viewmodel

import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.RejectionReason
import com.orbitfoundry.sim.SimEmittedEvent

/** Turns simulation events into sound, haptics, achievements and an optional status message. */
internal class GameFeedback(
    private val soundPlayer: SoundPlayer,
    private val hapticsPlayer: HapticsPlayer,
    private val onAchievement: (String) -> Unit
) {
    fun handle(
        events: List<SimEmittedEvent>,
        state: GameState
    ): StatusMessage? {
        val settings = state.settings
        var message: StatusMessage? = null
        for (event in events) {
            playCues(event, settings)
            val emitted = messageFor(event)
            if (emitted != null) message = emitted
        }
        return message
    }

    private fun playCues(
        event: SimEmittedEvent,
        settings: com.orbitfoundry.sim.SettingsState
    ) {
        when (event) {
            is SimEmittedEvent.ModuleBuilt,
            is SimEmittedEvent.ModuleSwapped,
            is SimEmittedEvent.ModuleMoved,
            is SimEmittedEvent.SlotExpanded -> playFeedback(SoundCue.BUILD, HapticCue.CONFIRM, settings)
            is SimEmittedEvent.ModuleUpgraded,
            is SimEmittedEvent.BodyUnlocked,
            is SimEmittedEvent.RetroUpgradeUnlocked,
            is SimEmittedEvent.FtlPerkSelected,
            is SimEmittedEvent.DysonMilestoneReached -> playFeedback(SoundCue.UPGRADE, HapticCue.MILESTONE, settings)
            is SimEmittedEvent.ModuleDismantled -> playFeedback(SoundCue.DISMANTLE, HapticCue.TAP, settings)
            SimEmittedEvent.OverdriveActivated,
            is SimEmittedEvent.BoostShuttleClaimed -> playFeedback(SoundCue.OVERDRIVE, HapticCue.MILESTONE, settings)
            is SimEmittedEvent.FtlJumpCompleted -> playFeedback(SoundCue.FTL_JUMP, HapticCue.MILESTONE, settings)
            is SimEmittedEvent.AchievementUnlocked -> onAchievement(event.achievementId)
            is SimEmittedEvent.ActionRejected -> soundPlayer.play(SoundCue.REJECT, settings.sfxMuted)
            else -> Unit
        }
    }

    private fun messageFor(event: SimEmittedEvent): StatusMessage? =
        when (event) {
            is SimEmittedEvent.BoostShuttleClaimed -> if (event.wasCapped) StatusMessage.BoostCapped else null
            is SimEmittedEvent.RetroUpgradeUnlocked -> StatusMessage.RetroUnlocked(event.upgradeId)
            is SimEmittedEvent.FtlJumpCompleted -> StatusMessage.FtlArrived(event.newSystemName)
            is SimEmittedEvent.FtlPerkSelected -> StatusMessage.FtlPerkChosen(event.perkId)
            is SimEmittedEvent.DysonMilestoneReached -> StatusMessage.MilestoneReached(event.milestone)
            is SimEmittedEvent.ActionRejected ->
                if (event.reason == RejectionReason.INSUFFICIENT_RESOURCES) {
                    StatusMessage.InsufficientResources
                } else {
                    StatusMessage.ActionRejected
                }
            else -> null
        }

    private fun playFeedback(
        sound: SoundCue,
        haptic: HapticCue,
        settings: com.orbitfoundry.sim.SettingsState
    ) {
        soundPlayer.play(sound, settings.sfxMuted)
        hapticsPlayer.perform(haptic, settings.hapticsMuted)
    }
}
