package com.kidclock.moonrise.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Soothing sounds generated on the device (nothing recorded, nothing to license). */
enum class NoiseKind(val label: String) {
    WHITE("White noise"),
    PINK("Pink noise (softer)"),
    BROWN("Brown noise (deep rumble)"),
    RAIN("Gentle rain"),
    OCEAN("Ocean waves"),
    HEARTBEAT("Heartbeat"),
}

/** Same algorithm and random sequence as the iOS NoiseSynth.swift. */
object NoiseSynth {
    const val SAMPLE_RATE = 22_050
    const val LOOP_SECONDS = 30.0

    /** A seamless loop (last sample flows into the first) of mono samples. */
    fun render(kind: NoiseKind, sampleRate: Int = SAMPLE_RATE, seconds: Double = LOOP_SECONDS): FloatArray {
        val sr = sampleRate.toDouble()
        val n = (seconds * sr).toInt()
        val fade = sampleRate // 1 s crossfade joins the end back to the start
        val total = n + fade
        val rng = XorShift(0x9E3779B9.toInt())
        val buf = FloatArray(total)

        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var brown = 0.0; var low = 0.0; var drop = 0.0
        for (i in 0 until total) {
            val w = rng.next()
            val t = (i % n) / sr
            var v: Double
            when (kind) {
                NoiseKind.WHITE -> v = w
                NoiseKind.PINK, NoiseKind.RAIN -> {
                    // Paul Kellet's economy pink filter.
                    b0 = 0.99765 * b0 + w * 0.0990460
                    b1 = 0.96300 * b1 + w * 0.2965164
                    b2 = 0.57000 * b2 + w * 1.0526913
                    v = b0 + b1 + b2 + w * 0.1848
                    if (kind == NoiseKind.RAIN) {
                        // Lighter, hissier bed plus scattered soft droplets.
                        low += 0.35 * (v - low)
                        v = (v - low) * 0.8
                        if (rng.unit() < 25 / sr) drop = 0.6 + 1.4 * rng.unit()
                        v += drop * w * 3
                        drop *= 0.995
                    }
                }
                NoiseKind.BROWN, NoiseKind.OCEAN -> {
                    brown = (brown + 0.02 * w) / 1.02
                    v = brown
                    if (kind == NoiseKind.OCEAN) {
                        // A wave rolls in every 10 s (3 per loop, so the loop is seamless).
                        val swell = 0.5 - 0.5 * cos(2 * PI * t / 10)
                        low += 0.05 * (w - low)
                        v = brown * (0.25 + 0.75 * swell.pow(1.5)) + low * 0.6 * swell.pow(3)
                    }
                }
                NoiseKind.HEARTBEAT -> {
                    // "Lub-dub" at 60 bpm over a quiet womb-like rumble.
                    brown = (brown + 0.02 * w) / 1.02
                    val beat = t % 1.0
                    v = brown * 0.25 + thump(beat) + 0.7 * thump(beat - 0.32)
                }
            }
            buf[i] = v.toFloat()
        }

        // Equal-power crossfade of the tail into the head.
        for (i in 0 until fade) {
            val x = i.toDouble() / fade * PI / 2
            buf[i] = (buf[i] * sin(x) + buf[n + i] * cos(x)).toFloat()
        }
        val out = buf.copyOf(n)

        // Same loudness for every sound.
        var sum = 0.0
        for (v in out) sum += v.toDouble() * v
        val rms = sqrt(sum / n)
        val target = if (kind == NoiseKind.HEARTBEAT) 0.16 else 0.12
        if (rms > 0) {
            val gain = (target / rms).toFloat()
            for (i in out.indices) out[i] = max(-0.95f, min(0.95f, out[i] * gain))
        }
        return out
    }

    private fun thump(t: Double): Double {
        if (t < 0 || t >= 0.15) return 0.0
        return sin(2 * PI * 48 * t) * sin(PI * t / 0.15) * exp(-t * 18) * 2.2
    }
}

/** Small deterministic random generator (xorshift32) so both apps and the tests produce identical noise. */
class XorShift(seed: Int) {
    private var state = if (seed == 0) 1 else seed

    /** Uniform in 0..<1. */
    fun unit(): Double {
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        return (state.toLong() and 0xFFFFFFFFL) / 4_294_967_296.0
    }

    /** Uniform in -1..<1. */
    fun next(): Double = unit() * 2 - 1
}
