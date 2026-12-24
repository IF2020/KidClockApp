package com.kidclock.moonrise.core

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * The slow movement on the lively screens, shown while the device is charging. Everything is a pure
 * function of t (seconds since the session started), so both platforms move the same way and a
 * restart carries on in place. Kept slow and small: a child who wakes should drift off again.
 */
object Ambient {
    /** 15 frames a second is enough for movement this slow. The sunrise itself still runs at 30. */
    const val FRAME_INTERVAL: Long = 66

    /** Position as a fraction of the screen, size 0.5..1. */
    data class Star(val x: Double, val y: Double, val size: Double, val phase: Double)

    /** Small background stars, the same ones every night. */
    val stars: List<Star> by lazy {
        var seed = 20_261_224u
        fun next(): Double {
            seed = seed * 1_664_525u + 1_013_904_223u
            return (seed shr 8).toDouble() / 16_777_216
        }
        List(60) { Star(next(), next() * 0.7, 0.5 + next() * 0.5, next() * 2 * PI) }
    }

    /** Star brightness, 0.4..1. */
    fun twinkle(star: Star, t: Double): Double = 0.7 + 0.3 * sin(t * 0.7 + star.phase)

    /** -1..1, one sleepy breath every six seconds. */
    fun breath(t: Double): Double = sin(t * 2 * PI / 6)

    /** 0 up to 1, going round once every [period] seconds. */
    fun loop(t: Double, period: Double, offset: Double = 0.0): Double {
        val v = t / period + offset
        return v - floor(v)
    }

    /** A slow shooting star every two and a half minutes: how far it has travelled (0..1), or null. */
    fun shootingStar(t: Double): Double? {
        val p = loop(t, 150.0) * 150 / 2.5
        return p.takeIf { t >= 0 && it <= 1 }
    }
}
