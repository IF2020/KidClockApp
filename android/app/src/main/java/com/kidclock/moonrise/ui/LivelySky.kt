package com.kidclock.moonrise.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.kidclock.moonrise.core.Ambient
import com.kidclock.moonrise.core.MoonSunGeometry
import com.kidclock.moonrise.core.NightColor
import com.kidclock.moonrise.core.SkyPalette
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Scenery for the lively screens, used only while the device is charging. On battery none of this
// is drawn. The rule for the child is the same on both: no sun before wake time.

/** The sky's colours. The parent's "Night colour" is respected: warm plum by default, blue if chosen. */
object LivelyPalette {
    fun top(night: NightColor) = if (night == NightColor.AMBER) 0x0C0612 else 0x060C22
    fun bottom(night: NightColor) = if (night == NightColor.AMBER) 0x34182A else 0x1D2854
    fun cloud(night: NightColor) = if (night == NightColor.AMBER) 0x5A3346 else 0x34407A
    fun star(night: NightColor) = if (night == NightColor.AMBER) 0xFFE3B8 else 0xD6DEFF
    fun ink(night: NightColor) = if (night == NightColor.AMBER) 0xC98A45 else 0x7FA3D8

    /** Morning sky for the two looks that keep a black morning on battery. */
    const val DAY_TOP = 0x4C6FB0
    const val DAY_BOTTOM = 0xF7B267
}

private fun DrawScope.fillSky(top: Int, bottom: Int, alpha: Float) = drawRect(
    Brush.verticalGradient(listOf(rgbColor(top), rgbColor(bottom)), startY = 0f, endY = size.height),
    topLeft = Offset(-8f, -8f), size = Size(size.width + 16f, size.height + 16f), alpha = alpha,
)

/** Soft light around the moon, the sun or a lamp. */
fun DrawScope.fillHalo(c: Offset, r: Float, color: Color, strength: Float) {
    if (r <= 0f || strength <= 0f) return
    drawCircle(
        Brush.radialGradient(0.2f to color.copy(alpha = min(1f, strength)), 1f to color.copy(alpha = 0f), center = c, radius = r),
        radius = r, center = c,
    )
}

private class CloudSpec(val y: Float, val s: Float, val period: Double, val offset: Double)

private val CLOUDS = listOf(CloudSpec(0.15f, 0.085f, 260.0, 0.1), CloudSpec(0.07f, 0.06f, 340.0, 0.55), CloudSpec(0.23f, 0.07f, 420.0, 0.8))

/** Three clouds drifting right. Each is a single path, so its puffs don't show through each other. */
fun DrawScope.drawClouds(t: Double, color: Color, alpha: Float) {
    val u = min(size.width, size.height)
    for (cloud in CLOUDS) {
        val s = u * cloud.s
        val x = Ambient.loop(t, cloud.period, cloud.offset).toFloat() * (size.width + 4 * s) - 2 * s
        val y = size.height * cloud.y
        val p = Path().apply {
            addOval(Rect(Offset(x - 1.45f * s, y - 0.35f * s), Size(1.1f * s, 1.1f * s)))
            addOval(Rect(Offset(x - 0.9f * s, y - 0.95f * s), Size(1.5f * s, 1.5f * s)))
            addOval(Rect(Offset(x + 0.1f * s, y - 0.5f * s), Size(1.25f * s, 1.25f * s)))
            addRect(Rect(Offset(x - 0.9f * s, y), Size(1.6f * s, 0.75f * s)))
        }
        drawPath(p, color, alpha = alpha)
    }
}

/**
 * The backdrop: sky, twinkling stars, drifting clouds, a rare shooting star, and a warm horizon
 * before wake. The stars fade away with the countdown stars, so an emptier sky still means later.
 */
fun DrawScope.drawLivelySky(input: SceneInput, t: Double, brightMorning: Boolean) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val day = input.day
    val n = 1 - day
    if (n > 0) {
        fillSky(LivelyPalette.top(input.nightColor), LivelyPalette.bottom(input.nightColor), n)
        val warmth = input.state.warmth.toFloat()
        if (warmth > 0) fillGlow(h * 0.5f, h + 8, hex(0x8A4315), n * warmth * 0.8f)
        val left = if (input.starsEnabled) min(1.0, input.state.starsRemaining * 4).toFloat() else 0f
        if (left > 0) {
            val color = rgbColor(LivelyPalette.star(input.nightColor))
            for (star in Ambient.stars) {
                val strength = 0.55f * left * (star.size * Ambient.twinkle(star, t)).toFloat()
                drawCircle(color, radius = max(0.7.dp.toPx(), u * 0.0028f * star.size.toFloat()),
                    center = Offset(w * star.x.toFloat(), h * star.y.toFloat()), alpha = n * strength)
            }
            Ambient.shootingStar(t)?.toFloat()?.let { p ->
                val head = Offset(w * (0.2f + 0.5f * p), h * (0.08f + 0.12f * p))
                val tail = Offset(head.x - w * 0.1f, head.y - h * 0.024f)
                val faded = color.copy(alpha = 0.7f * left * sin(PI.toFloat() * p).coerceIn(0f, 1f))
                drawLine(Brush.linearGradient(listOf(color.copy(alpha = 0f), faded), start = tail, end = head), tail, head,
                    strokeWidth = max(1.5.dp.toPx(), u * 0.004f), cap = StrokeCap.Round, alpha = n)
            }
        }
        drawClouds(t, rgbColor(LivelyPalette.cloud(input.nightColor)), 0.4f * n)
    }
    if (day > 0 && !brightMorning) {
        fillSky(LivelyPalette.DAY_TOP, LivelyPalette.DAY_BOTTOM, day)
        drawClouds(t, Color.White, 0.55f * day)
    }
}

/** Hills and fireflies along the bottom, for the looks whose battery version floats on black. [top] is where the grass starts. */
fun DrawScope.drawMeadow(day: Float, top: Float, t: Double) {
    val d = 1 - top
    val k = min(d, 0.14f) // Gentle slopes, however tall the hill.
    drawPath(hillPath(top + 0.15f * k, 0.25f, top - 0.3f * k, 0.5f, top + 0.1f * k, 0.78f, top + 0.5f * k, 1f, top), mixHex(0x1C1730, 0x8DBF73, day))
    drawPath(hillPath(top + 0.6f * d, 0.55f, top + 0.2f * d, 1f, top + 0.5f * d), mixHex(0x130F22, 0x5F9A55, day))
    drawFireflies(t, 1 - day)
}

/** A few fireflies wandering over the hills. They go to bed when the sun gets up. */
fun DrawScope.drawFireflies(t: Double, strength: Float) {
    if (strength <= 0) return
    val u = min(size.width, size.height)
    for (i in 0 until 6) {
        val light = max(0.0, sin(t * 0.6 + i * 1.7)).toFloat() * strength
        if (light <= 0) continue
        val fx = 0.12 + 0.76 * Ambient.loop(i * 0.37, 1.0) + 0.03 * sin(t * 0.21 + i)
        val fy = 0.72 + 0.16 * Ambient.loop(i * 0.61, 1.0) + 0.015 * sin(t * 0.33 + 2 * i)
        val c = Offset(size.width * fx.toFloat(), size.height * fy.toFloat())
        fillHalo(c, u * 0.03f, hex(0xFFD97A), 0.5f * light)
        drawCircle(hex(0xFFE9A8), radius = max(1.dp.toPx(), u * 0.004f), center = c, alpha = light)
    }
}

/** Little gold stars floating up on a happy morning. */
fun DrawScope.drawSparkles(t: Double, strength: Float) {
    if (strength <= 0) return
    val u = min(size.width, size.height)
    for (i in 0 until 8) {
        val p = Ambient.loop(t, 11.0, i / 8.0)
        val c = Offset(
            size.width * (0.08 + 0.84 * Ambient.loop(i * 0.618, 1.0)).toFloat(),
            size.height * (1.02 - 1.04 * p).toFloat(),
        )
        drawPath(starPath(c, u * 0.016f), hex(0xFFC94A), alpha = (0.85 * strength * sin(PI * p)).toFloat().coerceIn(0f, 1f))
    }
}

/** "z z" drifting up and fading, or holding still on battery. */
fun DrawScope.driftingZzz(measurer: TextMeasurer, at: Offset, px: Float, color: Color, t: Double?) {
    if (t == null) return drawZzz(measurer, at, px, color)
    val k = Ambient.loop(t, 6.0).toFloat()
    val fade = sin(PI.toFloat() * k).coerceIn(0f, 1f)
    drawZzz(measurer, Offset(at.x + px * 0.3f * k, at.y + px * (0.3f - 0.7f * k)), px, color.copy(alpha = color.alpha * fade))
}

/** The Classic moon and sun as a glowing solid shape instead of a thin line. [side] is the box it is drawn in. */
fun DrawScope.drawLivelyMoonSun(c: Offset, side: Float, input: SceneInput, t: Double) {
    val day = input.day
    val a = input.nightAlpha
    val r = side * 0.30f
    val fill = rgbColor(SkyPalette.mix(SkyPalette.mix(0xD9AE5F, 0xE8A040, input.state.warmth), 0xFFC53D, day.toDouble()))
    val breath = Ambient.breath(t).toFloat()
    fillHalo(c, r * (1.9f + 0.08f * breath), fill, (0.28f + 0.03f * breath) * a)
    val body = MoonSunGeometry.body(input.state.morph)
    val outline = Path()
    var i = 0
    while (i < body.size) {
        val x = c.x + body[i] * r
        val y = c.y + body[i + 1] * r
        if (i == 0) outline.moveTo(x, y) else outline.lineTo(x, y)
        i += 2
    }
    outline.close()
    val face = Path()
    for (f in MoonSunGeometry.face(input.state.morph)) {
        face.moveTo(c.x + f.ax.toFloat() * r, c.y + f.ay.toFloat() * r)
        face.quadraticTo(c.x + f.cx.toFloat() * r, c.y + f.cy.toFloat() * r, c.x + f.bx.toFloat() * r, c.y + f.by.toFloat() * r)
    }
    // The sun rocks from side to side; the moon only bobs.
    translate(0f, breath * (1 - day) * r * 0.025f) {
        rotate((day * 0.1 * sin(t * 0.8) * 180 / PI).toFloat(), c) {
            drawPath(outline, fill, alpha = a)
            drawPath(face, hex(0x3B2415), alpha = a,
                style = Stroke(width = max(2.dp.toPx(), r * 0.03f), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Classic, while charging. */
fun DrawScope.drawLivelyClassic(input: SceneInput, t: Double) {
    drawLivelySky(input, t, brightMorning = false)
    drawMeadow(input.day, 0.86f, t)
    val u = min(size.width, size.height)
    val r = u * 0.30f
    val c = Offset(size.width / 2, size.height / 2)
    val width = max(1.75.dp.toPx(), u * 0.0045f)
    val s = MoonSunGeometry.STAR_SIZE.toFloat() * r
    for ((x, y) in MoonSunGeometry.starCentres(input.starCount, input.litStars)) {
        val p = Offset(c.x + x.toFloat() * r, c.y + y.toFloat() * r)
        drawLine(hex(0xFFD98A), Offset(p.x, p.y - s), Offset(p.x, p.y + s), width, StrokeCap.Round, alpha = input.nightAlpha)
        drawLine(hex(0xFFD98A), Offset(p.x - s, p.y), Offset(p.x + s, p.y), width, StrokeCap.Round, alpha = input.nightAlpha)
    }
    drawLivelyMoonSun(c, u, input, t)
    drawSparkles(t, input.day)
}
