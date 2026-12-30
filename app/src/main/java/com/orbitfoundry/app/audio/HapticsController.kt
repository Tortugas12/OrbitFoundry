package com.orbitfoundry.app.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class HapticCue(val durationMs: Long, val amplitude: Int) {
    TAP(14L, 50),
    CONFIRM(24L, 90),
    MILESTONE(40L, 120)
}

interface HapticsPlayer {
    fun perform(
        cue: HapticCue,
        muted: Boolean
    )
}

class HapticsController(context: Context) : HapticsPlayer {
    private val vibrator: Vibrator? = resolveVibrator(context.applicationContext)

    override fun perform(
        cue: HapticCue,
        muted: Boolean
    ) {
        if (muted) return
        val deviceVibrator = vibrator ?: return
        if (!deviceVibrator.hasVibrator()) return
        try {
            val effect = VibrationEffect.createOneShot(cue.durationMs, cue.amplitude)
            deviceVibrator.vibrate(effect)
        } catch (secEx: SecurityException) {
            secEx.message
        } catch (argEx: IllegalArgumentException) {
            argEx.message
        }
    }

    private fun resolveVibrator(appContext: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            resolveLegacyVibrator(appContext)
        }

    private fun resolveLegacyVibrator(appContext: Context): Vibrator? =
        appContext.getSystemService(Vibrator::class.java)
}
