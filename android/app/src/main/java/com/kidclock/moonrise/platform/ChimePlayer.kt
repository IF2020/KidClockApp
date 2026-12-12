package com.kidclock.moonrise.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.kidclock.moonrise.core.ChimeSynth
import com.kidclock.moonrise.core.WakeSound

/** Plays the synthesised wake sounds through a one-shot static AudioTrack. */
object ChimePlayer {
    private const val SAMPLE_RATE = 44_100
    private var track: AudioTrack? = null
    private val handler = Handler(Looper.getMainLooper())

    fun play(sound: WakeSound) {
        if (sound == WakeSound.SILENT) return
        val samples = ChimeSynth.render(sound, SAMPLE_RATE)
        if (samples.isEmpty()) return
        stop()
        runCatching {
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 4)
                .build()
            t.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            t.setVolume(0.6f)
            t.play()
            track = t
            val lengthMs = samples.size * 1000L / SAMPLE_RATE
            handler.postDelayed({ if (track === t) stop() }, lengthMs + 300)
        }
    }

    fun stop() {
        track?.let { runCatching { it.stop() }; it.release() }
        track = null
    }
}
