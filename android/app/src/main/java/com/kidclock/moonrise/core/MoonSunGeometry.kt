package com.kidclock.moonrise.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Vector geometry for the moon-to-sun morph, in unit coordinates (x right, y down) where 1 is
 * the moon's outer radius. The renderer scales by R = 30% of the shorter screen side.
 *
 * The morph is a point-by-point interpolation of paths that share the same samples: first half,
 * the crescent "waxes" into a full round moon (the inner arc swings out to close the circle);
 * second half, the circle grows sunshine rays.
 */
object MoonSunGeometry {
    const val SAMPLES = 720

    // Crescent: outer circle (radius 1, centre 0) minus inner circle (radius 0.85, centre +0.5),
    // then shifted right by 0.24 so the crescent sits visually centred.
    private const val MOON_SHIFT = 0.24
    private const val INNER_R = 0.85
    private const val INNER_D = 0.5
    private val ix = (1 - INNER_R * INNER_R + INNER_D * INNER_D) / (2 * INNER_D)
    private val iy = sqrt(max(0.0, 1 - ix * ix))
    private val outerStart = atan2(iy, ix)            // ≈ 58°
    private val innerStart = atan2(iy, ix - INNER_D)  // ≈ 88°

    /** One sample of the contour: where it sits on the crescent (m), the full moon (c) and the sun (s). */
    class Sample(val mx: Double, val my: Double, angle: Double) {
        val cx = 0.8 * cos(angle)
        val cy = -0.8 * sin(angle)
        val sx: Double
        val sy: Double

        init {
            val (x, y) = sunPoint(angle)
            sx = x
            sy = y
        }
    }

    val contour: List<Sample> by lazy { contour(SAMPLES) }

    fun contour(n: Int): List<Sample> {
        // Split samples proportionally to arc length.
        val outerSweep = 2 * PI - 2 * outerStart
        val innerSweep = 2 * PI - 2 * innerStart
        val nOuter = max(2, (n * outerSweep / (outerSweep + innerSweep * INNER_R)).roundToInt())
        val nInner = max(2, n - nOuter)
        val out = ArrayList<Sample>(nOuter + nInner)
        // Outer arc, counter-clockwise from the top tip, round the left, to the bottom tip.
        for (i in 0 until nOuter) {
            val a = outerStart + outerSweep * i / nOuter
            out += Sample(cos(a) + MOON_SHIFT, -sin(a), a)
        }
        // Inner arc back from the bottom tip to the top tip. On the full moon these samples
        // become the missing right-hand part of the circle.
        for (i in 0 until nInner) {
            val a = (2 * PI - innerStart) - innerSweep * i / nInner
            val fullAngle = (2 * PI - outerStart) + 2 * outerStart * i / nInner
            out += Sample(INNER_D + INNER_R * cos(a) + MOON_SHIFT, -INNER_R * sin(a), fullAngle)
        }
        return out
    }

    private fun sunPoint(angle: Double): Pair<Double, Double> {
        val core = 0.62
        val rayLength = 0.36
        val rays = 10.0
        val spike = ((1 + cos(rays * (angle - PI / 2))) / 2).pow(8)
        val r = core + rayLength * spike
        return r * cos(angle) to -r * sin(angle)
    }

    /**
     * The closed outer contour at morph progress [t] (0 = crescent, 1 = sun), written into
     * [out] as x0, y0, x1, y1, … in unit coordinates.
     */
    fun body(t: Double, out: FloatArray = FloatArray(contour.size * 2)): FloatArray {
        val k = clamp01(t)
        val wax = smoothstep(min(1.0, k * 2))          // crescent → full moon
        val shine = smoothstep(max(0.0, k * 2 - 1))    // full moon → sun
        contour.forEachIndexed { i, s ->
            out[i * 2] = lerp(lerp(s.mx, s.cx, wax), s.sx, shine).toFloat()
            out[i * 2 + 1] = lerp(lerp(s.my, s.cy, wax), s.sy, shine).toFloat()
        }
        return out
    }

    /** A quadratic curve from a to b with control point c (unit coordinates). */
    data class Curve(val ax: Double, val ay: Double, val cx: Double, val cy: Double, val bx: Double, val by: Double) {
        fun mix(o: Curve, t: Double) = Curve(
            lerp(ax, o.ax, t), lerp(ay, o.ay, t), lerp(cx, o.cx, t),
            lerp(cy, o.cy, t), lerp(bx, o.bx, t), lerp(by, o.by, t),
        )
    }

    private fun eye(cx: Double, cy: Double, width: Double, bend: Double) =
        Curve(cx - width / 2, cy, cx, cy + bend, cx + width / 2, cy)

    // Moon face sits in the thick part of the crescent; sleeping eyes curve down like eyelashes,
    // happy sun eyes curve up.
    private val moonEye = eye(-0.50, -0.16, 0.13, 0.045)
    private val moonEye2 = eye(-0.50, -0.16, 0.0, 0.0)
    private val moonMouth = Curve(-0.60, 0.16, -0.49, 0.28, -0.38, 0.16)
    private val sunEyeL = eye(-0.20, -0.10, 0.15, -0.09)
    private val sunEyeR = eye(0.20, -0.10, 0.15, -0.09)
    private val sunMouth = Curve(-0.24, 0.14, 0.0, 0.40, 0.24, 0.14)

    /** Eyes and mouth at morph progress [t]. The second eye is skipped until it has grown. */
    fun face(t: Double): List<Curve> {
        val k = clamp01(t)
        return listOf(moonEye.mix(sunEyeL, k), moonEye2.mix(sunEyeR, k), moonMouth.mix(sunMouth, k))
            .filter { abs(it.bx - it.ax) >= 0.005 }
    }

    const val STAR_RING = 1.45
    const val STAR_SIZE = 0.07

    /** Centres of the lit countdown stars. Stars go out one by one; the last left are nearest the top. */
    fun starCentres(total: Int, lit: Int): List<Pair<Double, Double>> {
        if (total <= 0 || lit <= 0) return emptyList()
        return (0 until min(lit, total)).map { i ->
            val index = total - 1 - i
            val a = -PI / 2 + 2 * PI * index / total
            STAR_RING * cos(a) to STAR_RING * sin(a)
        }
    }

    private fun smoothstep(x: Double) = x * x * (3 - 2 * x)
}

fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

/** Night colours from the spec, and the warm-up / sunshine golds. Packed 0xRRGGBB. */
enum class NightColor(val label: String, val rgb: Int) {
    AMBER("Warm amber", 0x663300),
    BLUE("Soft blue", 0x0D2B45),
}

object SkyPalette {
    const val WARMUP_GOLD = 0xCC6A00
    const val SUN_GOLD = 0xFFB800

    /** Night colour → golden-orange during the warm-up → sunshine gold as the morph completes. */
    fun strokeRgb(state: NightState, night: NightColor): Int =
        mix(mix(night.rgb, WARMUP_GOLD, state.warmth), SUN_GOLD, state.morph)

    /** Software dimming applies through the night; the sun brightens to full strength. */
    fun opacity(state: NightState, strokeOpacity: Double): Double {
        val night = strokeOpacity.coerceIn(0.01, 1.0)
        return night + (1 - night) * state.morph
    }

    fun mix(a: Int, b: Int, t: Double): Int {
        val k = clamp01(t)
        fun ch(shift: Int): Int {
            val x = (a shr shift) and 0xFF
            val y = (b shr shift) and 0xFF
            return (x + (y - x) * k).roundToInt().coerceIn(0, 255)
        }
        return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
