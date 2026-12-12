package com.kidclock.moonrise.core

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

enum class WakeSound(val label: String) {
    SILENT("Silent (visual only)"),
    CHIME("Soft chime"),
    BIRDS("Bird chirps"),
    BELLS("Gentle bells"),
}

/** Gentle wake sounds, synthesised on the device so the app ships no audio files and stays tiny. */
object ChimeSynth {
    /** Mono waveform in -1..1. */
    fun render(sound: WakeSound, sampleRate: Int): FloatArray = when (sound) {
        WakeSound.SILENT -> FloatArray(0)
        // Three soft bell notes: C6, E6, G6.
        WakeSound.CHIME -> notes(listOf(1046.5 to 0.0, 1318.5 to 0.45, 1568.0 to 0.9), 3.2, sampleRate) { f, t -> bell(f, t, 2.2) }
        // Lower, slower pair of bells: G5 then C6, repeated.
        WakeSound.BELLS -> notes(listOf(784.0 to 0.0, 1046.5 to 0.8, 784.0 to 1.6, 1046.5 to 2.4), 4.4, sampleRate) { f, t -> bell(f, t, 1.6) }
        // Short rising chirps in two little phrases.
        WakeSound.BIRDS -> notes(
            listOf(2600.0 to 0.0, 2800.0 to 0.18, 2700.0 to 0.36, 3000.0 to 1.2, 2900.0 to 1.38, 3200.0 to 1.56),
            2.2, sampleRate,
        ) { f, t -> chirp(f, t) }
    }

    private inline fun notes(
        notes: List<Pair<Double, Double>>, length: Double, sampleRate: Int,
        voice: (Double, Double) -> Double,
    ): FloatArray {
        val count = (length * sampleRate).toInt()
        val out = FloatArray(count)
        for ((freq, start) in notes) {
            val first = (start * sampleRate).toInt()
            for (i in first until count) {
                val t = (i - first).toDouble() / sampleRate
                out[i] += (voice(freq, t) * 0.25).toFloat()
            }
        }
        // Gentle fade-out at the end to avoid clicks.
        val fade = min(count, (0.2 * sampleRate).toInt())
        for (i in 0 until fade) out[count - 1 - i] *= i.toFloat() / fade
        return out
    }

    private fun bell(f: Double, t: Double, decay: Double): Double {
        val env = min(1.0, t / 0.01) * exp(-t * decay)
        val w = 2 * PI
        return env * (sin(w * f * t) + 0.35 * sin(w * f * 2.0 * t) * exp(-t * 2) + 0.15 * sin(w * f * 3.01 * t) * exp(-t * 3))
    }

    private fun chirp(f: Double, t: Double): Double {
        val dur = 0.12
        if (t >= dur) return 0.0
        val env = sin(PI * t / dur)
        // Frequency glides up ~30% across the chirp.
        val phase = 2 * PI * (f * t + 0.3 * f * t * t / (2 * dur))
        return env * sin(phase)
    }
}
