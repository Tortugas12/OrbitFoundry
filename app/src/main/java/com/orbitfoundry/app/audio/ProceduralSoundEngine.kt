package com.orbitfoundry.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

enum class SoundCue(val freqHz: Double, val durationMs: Int, val amplitude: Double) {
    BUILD(520.0, 75, 0.22),
    UPGRADE(660.0, 90, 0.24),
    DISMANTLE(320.0, 80, 0.18),
    ZOOM(440.0, 55, 0.15),
    OVERDRIVE(780.0, 140, 0.26),
    REJECT(180.0, 65, 0.16)
}

interface SoundPlayer {
    fun play(
        cue: SoundCue,
        muted: Boolean
    )
}

class ProceduralSoundEngine(
    private val audioDispatcher: CoroutineDispatcher = Dispatchers.Default
) : SoundPlayer {
    private val scope = CoroutineScope(SupervisorJob() + audioDispatcher)

    override fun play(
        cue: SoundCue,
        muted: Boolean
    ) {
        if (muted) return
        scope.launch {
            playTone(cue)
        }
    }

    private suspend fun playTone(cue: SoundCue) {
        val sampleCount = (SAMPLE_RATE * cue.durationMs) / MILLIS_PER_SEC
        if (sampleCount <= 0) return
        val buffer = ShortArray(sampleCount)
        for (idx in 0 until sampleCount) {
            val env = 1.0 - (idx.toDouble() / sampleCount)
            val phase = TWO_PI * cue.freqHz * idx / SAMPLE_RATE
            buffer[idx] = (sin(phase) * Short.MAX_VALUE * cue.amplitude * env).toInt().toShort()
        }
        val track = createTrack(buffer.size * BYTES_PER_SHORT) ?: return
        try {
            track.write(buffer, 0, buffer.size)
            track.play()
            // Releasing (or stopping) a static track cuts it off at once, so wait for the tone to finish.
            delay(cue.durationMs + RELEASE_TAIL_MS)
        } catch (stateEx: IllegalStateException) {
            Log.w(TAG, "Tone playback failed", stateEx)
        } finally {
            track.release()
        }
    }

    private fun createTrack(sizeInBytes: Int): AudioTrack? {
        val attributes =
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        val format =
            AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        return try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(sizeInBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (unsupported: UnsupportedOperationException) {
            Log.w(TAG, "No audio output available", unsupported)
            null
        } catch (argEx: IllegalArgumentException) {
            Log.w(TAG, "Audio format rejected", argEx)
            null
        } catch (stateEx: IllegalStateException) {
            Log.w(TAG, "Audio output refused", stateEx)
            null
        }
    }

    companion object {
        private const val TAG = "ProceduralSoundEngine"
        private const val RELEASE_TAIL_MS = 60L
        private const val SAMPLE_RATE = 22_050
        private const val MILLIS_PER_SEC = 1000
        private const val BYTES_PER_SHORT = 2
        private const val TWO_PI = 2.0 * PI
    }
}
