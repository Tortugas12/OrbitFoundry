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
            when (event) {
                is SimEmittedEvent.ModuleBuilt,
                is SimEmittedEvent.ModuleSwapped,
                is SimEmittedEvent.ModuleMoved,
                is SimEmittedEvent.SlotExpanded -> {
                    soundPlayer.play(SoundCue.BUILD, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.CONFIRM, settings.hapticsMuted)
                }
                is SimEmittedEvent.ModuleUpgraded, is SimEmittedEvent.BodyUnlocked -> {
                    soundPlayer.play(SoundCue.UPGRADE, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.MILESTONE, settings.hapticsMuted)
                }
                is SimEmittedEvent.ModuleDismantled -> {
                    soundPlayer.play(SoundCue.DISMANTLE, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.TAP, settings.hapticsMuted)
                }
                SimEmittedEvent.OverdriveActivated, SimEmittedEvent.BoostShuttleClaimed -> {
                    soundPlayer.play(SoundCue.OVERDRIVE, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.MILESTONE, settings.hapticsMuted)
                }
                is SimEmittedEvent.FtlJumpCompleted -> {
                    soundPlayer.play(SoundCue.FTL_JUMP, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.MILESTONE, settings.hapticsMuted)
                    message = StatusMessage.FtlArrived(event.newSystemName)
                }
                is SimEmittedEvent.DysonMilestoneReached -> {
                    soundPlayer.play(SoundCue.UPGRADE, settings.sfxMuted)
                    hapticsPlayer.perform(HapticCue.MILESTONE, settings.hapticsMuted)
                    message = StatusMessage.MilestoneReached(event.milestone)
                }
                is SimEmittedEvent.AchievementUnlocked -> {
                    onAchievement(event.achievementId)
                }
                is SimEmittedEvent.ActionRejected -> {
                    soundPlayer.play(SoundCue.REJECT, settings.sfxMuted)
                    message =
                        if (event.reason == RejectionReason.INSUFFICIENT_RESOURCES) {
                            StatusMessage.InsufficientResources
                        } else {
                            StatusMessage.ActionRejected
                        }
                }
                else -> Unit
            }
        }
        return message
    }
}
