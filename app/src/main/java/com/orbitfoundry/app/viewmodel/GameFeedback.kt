package com.orbitfoundry.app.viewmodel

import com.orbitfoundry.app.audio.HapticCue
import com.orbitfoundry.app.audio.HapticsPlayer
import com.orbitfoundry.app.audio.SoundCue
import com.orbitfoundry.app.audio.SoundPlayer
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.RejectionReason
import com.orbitfoundry.sim.SettingsState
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
        settings: SettingsState
    ) {
        when (event) {
            is SimEmittedEvent.ModuleBuilt,
            is SimEmittedEvent.ModuleSwapped,
            is SimEmittedEvent.ModuleMoved,
            is SimEmittedEvent.SpaceAssigned,
            is SimEmittedEvent.ProjectDelivered -> playFeedback(SoundCue.BUILD, HapticCue.CONFIRM, settings)
            is SimEmittedEvent.ModuleUpgraded,
            is SimEmittedEvent.DistrictOpened,
            is SimEmittedEvent.EvolutionChosen,
            is SimEmittedEvent.SiloUpgraded,
            is SimEmittedEvent.SiloVersionChosen,
            is SimEmittedEvent.ConvertedToFusion,
            is SimEmittedEvent.CodeWorked,
            is SimEmittedEvent.ProjectDone -> playFeedback(SoundCue.UPGRADE, HapticCue.MILESTONE, settings)
            is SimEmittedEvent.ModuleDismantled -> playFeedback(SoundCue.DISMANTLE, HapticCue.TAP, settings)
            is SimEmittedEvent.OverdriveActivated,
            is SimEmittedEvent.ProjectLaunched,
            is SimEmittedEvent.SupplyCaught -> playFeedback(SoundCue.OVERDRIVE, HapticCue.MILESTONE, settings)
            is SimEmittedEvent.AchievementUnlocked -> onAchievement(event.achievementId)
            is SimEmittedEvent.ActionRejected ->
                if (event.reason != RejectionReason.SHUTTLE_GONE) soundPlayer.play(SoundCue.REJECT, settings.sfxMuted)
            else -> Unit
        }
    }

    private fun messageFor(event: SimEmittedEvent): StatusMessage? =
        when (event) {
            is SimEmittedEvent.SupplyCaught -> StatusMessage.SUPPLY_CAPPED.takeIf { event.wasCapped }
            is SimEmittedEvent.CodeWorked -> StatusMessage.CODE_WORKED
            is SimEmittedEvent.ActionRejected ->
                when (event.reason) {
                    RejectionReason.INSUFFICIENT_RESOURCES -> StatusMessage.NOT_ENOUGH
                    // A tap that came a moment late is no mistake.
                    RejectionReason.SHUTTLE_GONE -> null
                    RejectionReason.UNKNOWN_CODE -> StatusMessage.CODE_UNKNOWN
                    else -> StatusMessage.ACTION_REJECTED
                }
            else -> null
        }

    private fun playFeedback(
        sound: SoundCue,
        haptic: HapticCue,
        settings: SettingsState
    ) {
        soundPlayer.play(sound, settings.sfxMuted)
        hapticsPlayer.perform(haptic, settings.hapticsMuted)
    }
}
