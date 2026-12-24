package com.kidclock.moonrise.ui

import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kidclock.moonrise.core.Ambient
import com.kidclock.moonrise.core.ClockMath
import com.kidclock.moonrise.core.DesignStyle
import com.kidclock.moonrise.core.MoonSunGeometry
import com.kidclock.moonrise.core.NightColor
import com.kidclock.moonrise.core.NightStage
import com.kidclock.moonrise.core.NightState
import com.kidclock.moonrise.core.SkyPalette
import com.kidclock.moonrise.core.clamp01
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Everything a style's child screen draws from, for one frame. */
data class SceneInput(
    val state: NightState,
    /** 0 when the session started, 1 at wake. */
    val progress: Double,
    val now: Long,
    val wake: Long,
    val warmupStart: Long,
    val nightColor: NightColor,
    /** The parent's moon-brightness setting (0.01..1). */
    val dim: Float,
    val starsEnabled: Boolean,
    val starCount: Int,
    val burnInX: Dp = 0.dp,
    val burnInY: Dp = 0.dp,
    /** Reads the seconds since the session started, for the lively screens shown while charging. Null on battery. */
    val time: (() -> Double)? = null,
) {
    /** Brightness of the night artwork: the parent's setting through the night, full at wake. */
    val nightAlpha: Float get() = SkyPalette.opacity(state, dim.toDouble()).toFloat()
    /** 0 at night, 1 once the sun is fully up. */
    val day: Float get() = state.morph.toFloat()
    val ink: Color
        get() = if (time == null) rgbColor(SkyPalette.strokeRgb(state, nightColor)) else rgbColor(
            SkyPalette.mix(SkyPalette.mix(LivelyPalette.ink(nightColor), 0xF0A040, state.warmth), 0xFFE08A, state.morph),
        )
    val litStars: Int get() = if (starsEnabled) state.litStars(starCount) else 0
}

/** Picks the child-facing artwork for the chosen look. */
@Composable
fun StyledSky(style: DesignStyle, input: SceneInput, modifier: Modifier = Modifier) {
    if (style == DesignStyle.CLASSIC && input.time == null) {
        SkyCanvas(
            state = input.state,
            nightColor = input.nightColor,
            strokeOpacity = input.dim,
            starsEnabled = input.starsEnabled,
            starCount = input.starCount,
            modifier = modifier,
            burnInX = input.burnInX,
            burnInY = input.burnInY,
        )
        return
    }
    val measurer = rememberTextMeasurer()
    val description = when (input.state.stage) {
        NightStage.DEEP_NIGHT -> "Night time. Stay in bed."
        NightStage.WARMUP -> "Morning is coming soon. Stay in bed quietly."
        NightStage.OK_TO_WAKE -> "The sun is up. OK to wake."
    }
    Canvas(
        modifier
            .background(Color.Black)
            .semantics { contentDescription = description },
    ) {
        translate(input.burnInX.toPx(), input.burnInY.toPx()) {
            val t = input.time?.invoke()
            if (t != null && style != DesignStyle.CLASSIC) drawLivelySky(input, t, style.brightMorning)
            when (style) {
                DesignStyle.STORYBOOK -> drawStorybook(input, measurer, t)
                DesignStyle.DIAL -> drawDial(input, t)
                DesignStyle.SKY -> drawSkyJourney(input, t)
                DesignStyle.BUDDY -> drawBuddy(input, measurer, t)
                DesignStyle.CLOCK -> drawClockScene(input, measurer, t)
                DesignStyle.CLASSIC -> if (t != null) drawLivelyClassic(input, t)
            }
        }
    }
}

// region Drawing helpers

fun hex(v: Long): Color = Color(0xFF000000L or v)
fun mixHex(a: Int, b: Int, t: Float): Color = rgbColor(SkyPalette.mix(a, b, t.toDouble()))

/** A point at [angle] radians clockwise from 12 o'clock. */
fun polar(c: Offset, angle: Double, r: Float) = Offset(c.x + r * sin(angle).toFloat(), c.y - r * cos(angle).toFloat())

fun DrawScope.fillCrescent(c: Offset, r: Float, color: Color, alpha: Float = 1f) {
    val outer = Path().apply { addOval(Rect(c, r)) }
    val inner = Path().apply { addOval(Rect(Offset(c.x + r * 0.48f, c.y - r * 0.12f), r * 0.82f)) }
    val moon = Path().apply { op(outer, inner, PathOperation.Difference) }
    drawPath(moon, color, alpha = alpha)
}

/** Horizon light: transparent at [top], full colour at [bottom]. */
internal fun DrawScope.fillGlow(top: Float, bottom: Float, color: Color, alpha: Float) = drawRect(
    Brush.verticalGradient(listOf(color.copy(alpha = 0f), color), startY = top, endY = bottom),
    topLeft = Offset(-8f, top), size = Size(size.width + 16f, bottom - top), alpha = alpha,
)

/** Draws [content] as one flat picture at [alpha], so overlapping shapes don't show through each other. */
private fun DrawScope.fadedLayer(alpha: Float, content: DrawScope.() -> Unit) {
    drawContext.canvas.saveLayer(Rect(-8f, -8f, size.width + 8f, size.height + 8f), Paint().apply { this.alpha = alpha })
    content()
    drawContext.canvas.restore()
}

/** A tiny sun icon (disc and eight rays) that fits inside radius [r]. */
fun DrawScope.fillSunGlyph(c: Offset, r: Float, color: Color) {
    drawCircle(color, radius = r * 0.5f, center = c)
    for (i in 0 until 8) {
        val a = i * PI / 4
        drawLine(color, polar(c, a, r * 0.76f), polar(c, a, r), strokeWidth = r * 0.2f, cap = StrokeCap.Round)
    }
}

/** The Storybook moon: a sleeping crescent in a floppy nightcap. */
fun DrawScope.drawNightcapMoon(c: Offset, r: Float) {
    fun x(v: Float) = c.x + v * r
    fun y(v: Float) = c.y + v * r
    fillCrescent(c, r, hex(0xF2C55C))
    val face = Path().apply {
        moveTo(x(-0.72f), y(-0.12f)); quadraticTo(x(-0.6f), y(0f), x(-0.48f), y(-0.12f))
        moveTo(x(-0.74f), y(0.3f)); quadraticTo(x(-0.6f), y(0.46f), x(-0.46f), y(0.3f))
    }
    drawPath(face, hex(0x2B2540), style = Stroke(width = max(1.5f, r * 0.06f), cap = StrokeCap.Round))
    val cap = Path().apply {
        moveTo(x(-0.86f), y(-0.56f))
        cubicTo(x(-0.78f), y(-1.25f), x(-0.1f), y(-1.72f), x(0.52f), y(-1.5f))
        cubicTo(x(0.86f), y(-1.38f), x(1.02f), y(-1.1f), x(1f), y(-0.78f))
        cubicTo(x(0.84f), y(-1.08f), x(0.62f), y(-1.16f), x(0.3f), y(-0.98f))
        quadraticTo(x(-0.35f), y(-1.1f), x(-0.86f), y(-0.56f))
        close()
    }
    drawPath(cap, hex(0x5B6BB5))
    val brim = Path().apply { moveTo(x(-0.84f), y(-0.6f)); quadraticTo(x(-0.4f), y(-1.1f), x(0.26f), y(-1f)) }
    drawPath(brim, hex(0xE6E3F0), style = Stroke(width = r * 0.17f, cap = StrokeCap.Round))
    drawCircle(hex(0xE6E3F0), radius = r * 0.13f, center = Offset(x(1f), y(-0.7f)))
}

/** Two eyes and a mouth: happy arcs when awake, closed sleepy ones otherwise. */
fun DrawScope.drawFace(c: Offset, r: Float, awake: Boolean, color: Color, alpha: Float = 1f) {
    val p = Path()
    for (side in listOf(-1f, 1f)) {
        val ex = c.x + side * r * 0.32f
        val ey = c.y - r * 0.12f
        p.moveTo(ex - r * 0.13f, ey)
        p.quadraticTo(ex, ey + if (awake) -r * 0.18f else r * 0.18f, ex + r * 0.13f, ey)
    }
    if (awake) {
        p.moveTo(c.x - r * 0.3f, c.y + r * 0.22f)
        p.quadraticTo(c.x, c.y + r * 0.62f, c.x + r * 0.3f, c.y + r * 0.22f)
    } else {
        p.moveTo(c.x - r * 0.1f, c.y + r * 0.3f)
        p.quadraticTo(c.x, c.y + r * 0.42f, c.x + r * 0.1f, c.y + r * 0.3f)
    }
    drawPath(p, color, alpha = alpha, style = Stroke(width = max(2f, r * 0.08f), cap = StrokeCap.Round))
}

/** A round sun with a face and eight rays, turned by [spin] radians. */
fun DrawScope.drawSun(c: Offset, r: Float, fill: Color, ray: Color, line: Color, alpha: Float = 1f, rays: Boolean = true, spin: Double = 0.0) {
    if (rays) {
        for (i in 0 until 8) {
            val a = i * PI / 4 + spin
            drawLine(ray, polar(c, a, r * 1.28f), polar(c, a, r * 1.62f), strokeWidth = r * 0.12f, cap = StrokeCap.Round, alpha = alpha)
        }
    }
    drawCircle(fill, radius = r, center = c, alpha = alpha)
    drawCircle(line, radius = r, center = c, alpha = alpha, style = Stroke(width = max(2f, r * 0.04f)))
    drawFace(c, r, awake = true, color = line, alpha = alpha)
}

/** A five-point star (stickers, rewards). */
fun starPath(c: Offset, r: Float): Path = Path().apply {
    for (i in 0 until 10) {
        val pt = polar(c, i * PI / 5, if (i % 2 == 0) r else r * 0.45f)
        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
    }
    close()
}

private val STAR_SPOTS = listOf(
    0.14f to 0.10f, 0.84f to 0.09f, 0.70f to 0.20f, 0.24f to 0.24f, 0.90f to 0.33f, 0.08f to 0.40f,
    0.50f to 0.06f, 0.36f to 0.14f, 0.60f to 0.13f, 0.94f to 0.18f, 0.18f to 0.50f, 0.82f to 0.48f,
)

/** Countdown stars: small dots spread over the sky that go out through the night. */
fun DrawScope.drawNightStars(lit: Int, color: Color, alpha: Float) {
    val r = max(1.5f, min(size.width, size.height) * 0.006f)
    STAR_SPOTS.take(lit).forEachIndexed { i, (x, y) ->
        drawCircle(color, radius = if (i % 3 == 0) r * 1.4f else r, center = Offset(size.width * x, size.height * y), alpha = alpha)
    }
}

internal fun DrawScope.drawZzz(measurer: TextMeasurer, at: Offset, px: Float, color: Color) {
    drawText(measurer, "z", topLeft = at, style = TextStyle(color = color, fontSize = px.toSp(), fontWeight = FontWeight.Bold))
    drawText(measurer, "z", topLeft = Offset(at.x + px * 0.8f, at.y - px * 0.9f),
        style = TextStyle(color = color, fontSize = (px * 0.75f).toSp(), fontWeight = FontWeight.Bold))
}

private fun DrawScope.fillAll(color: Color, alpha: Float) =
    drawRect(color, topLeft = Offset(-8f, -8f), size = Size(size.width + 16f, size.height + 16f), alpha = alpha)

/**
 * A hill filling the screen below its top edge, in fractions of the screen: the height at the left,
 * then for each curve its control point and its end. Runs past the edges, to cover the burn-in shift.
 */
internal fun DrawScope.hillPath(left: Float, vararg curves: Float): Path {
    val w = size.width; val h = size.height
    return Path().apply {
        moveTo(-8f, h + 8); lineTo(-8f, h * left); lineTo(0f, h * left)
        for (i in curves.indices step 4) quadraticTo(w * curves[i], h * curves[i + 1], w * curves[i + 2], h * curves[i + 3])
        lineTo(w + 8, h * curves.last()); lineTo(w + 8, h + 8); close()
    }
}

// endregion

// region 1 Storybook

private fun DrawScope.drawStorybook(input: SceneInput, measurer: TextMeasurer, t: Double?) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val day = input.day; val a = input.nightAlpha; val warmth = input.state.warmth.toFloat()
    val breath = if (t == null) 0f else Ambient.breath(t).toFloat()
    if (day > 0) {
        fillAll(hex(0xFFE3A3), day)
        if (t != null) drawClouds(t, Color.White, 0.8f * day)
    }
    if (warmth > 0 && day < 1) {
        fillGlow(h * 0.46f, h * 0.82f, hex(0x3A1E05), warmth * a * (1 - day))
    }
    if (day < 1) {
        val na = (1 - day) * a
        drawNightStars(input.litStars, hex(0x8A6A2A), na)
        val mc = Offset(w * 0.5f + u * 0.03f, h * 0.36f + breath * u * 0.008f)
        val r = u * 0.2f
        if (t != null) fillHalo(mc, r * 2.1f, hex(0xF2C55C), (0.3f + 0.03f * breath) * na)
        fadedLayer(na) { drawNightcapMoon(mc, r) }
        driftingZzz(measurer, Offset(mc.x + r * 0.85f, mc.y - r * 0.25f), u * 0.07f,
            hex(if (t == null) 0x8A6A2A else 0xD9B56A).copy(alpha = na), t)
    }
    if (day > 0) {
        val sc = Offset(w * 0.5f, h * 0.34f + (1 - day) * u * 0.3f)
        if (t != null) fillHalo(sc, u * 0.42f, hex(0xFFC23D), 0.6f * day)
        drawSun(sc, u * 0.16f, hex(0xFFB938), hex(0xE8931F), hex(0x2B2540), alpha = day, spin = (t ?: 0.0) * 0.12)
    }
    val back = hillPath(0.80f, 0.28f, 0.70f, 0.53f, 0.78f, 0.78f, 0.84f, 1f, 0.76f)
    drawPath(back, mixHex(if (t == null) 0x0C0F1E else 0x1C1730, 0x7DB36A, day))

    val hw = u * 0.2f; val hx = w * 0.36f; val hb = h * 0.785f
    val wallTL = Offset(hx - hw / 2, hb - hw * 0.8f); val wallSize = Size(hw, hw * 0.8f)
    val roof = Path().apply {
        moveTo(hx - hw * 0.62f, hb - hw * 0.78f); lineTo(hx, hb - hw * 1.38f); lineTo(hx + hw * 0.62f, hb - hw * 0.78f); close()
    }
    drawRect(mixHex(if (t == null) 0x121629 else 0x3A2E4C, 0xF7EBD6, day), wallTL, wallSize)
    drawPath(roof, mixHex(if (t == null) 0x101326 else 0x52293A, 0xD9694A, day))
    val winTL = Offset(hx - hw * 0.15f, hb - hw * 0.55f); val winSize = Size(hw * 0.3f, hw * 0.26f)
    // A night light: steady on battery, a candle's flicker while charging.
    val lamp = if (t == null) (warmth * 0.7f * a).toDouble() else 0.6 + 0.06 * sin(t * 2.3) + 0.04 * sin(t * 5.1)
    val nightWindow = SkyPalette.mix(0x2A1E08, 0xFFC24A, lamp)
    if (t != null) fillHalo(Offset(hx, hb - hw * 0.42f), hw * 0.8f, hex(0xFFC24A), 0.3f * lamp.toFloat() * (1 - day))
    drawRect(rgbColor(SkyPalette.mix(nightWindow, 0xFFD36B, day.toDouble())), winTL, winSize)
    if (day > 0) {
        val ink = hex(0x2B2540)
        val line = Stroke(width = 2.dp.toPx())
        drawRect(ink, wallTL, wallSize, alpha = day, style = line)
        drawPath(roof, ink, alpha = day, style = line)
        drawRect(ink, winTL, winSize, alpha = day, style = line)
        // The bird crosses the sky while charging, and sits still on battery.
        val bx = if (t == null) w * 0.72f else w * (Ambient.loop(t, 45.0, 0.4) * 1.2 - 0.1).toFloat()
        val by = h * 0.62f + (if (t == null) 0f else sin(t * 0.9).toFloat()) * u * 0.012f
        val bird = Path().apply {
            moveTo(bx, by)
            quadraticTo(bx + u * 0.02f, by - u * 0.03f, bx + u * 0.04f, by)
            quadraticTo(bx + u * 0.06f, by - u * 0.03f, bx + u * 0.08f, by)
        }
        drawPath(bird, ink, alpha = day, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
    val front = hillPath(0.90f, 0.4f, 0.82f, 1f, 0.88f)
    drawPath(front, mixHex(if (t == null) 0x080A14 else 0x130F22, 0x5E9A50, day))
    if (t != null) drawFireflies(t, 1 - day)
}

// endregion

// region 2 The Dial

private fun DrawScope.drawDial(input: SceneInput, t: Double?) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val a = input.nightAlpha
    val c = Offset(w / 2, h / 2)
    val r = u * 0.40f
    val lw = max(4.dp.toPx(), u * 0.022f) * (1 + input.day * 0.6f)
    val ink = input.ink
    val sr = lw * 1.5f
    if (t != null) drawMeadow(input.day, 0.86f, t)
    // The ring leaves a gap at the top for the marker, so the sky shows through behind it.
    val gap = (sr * 1.6f / r) * 180f / PI.toFloat()
    val ringTL = Offset(c.x - r, c.y - r); val ringSize = Size(2 * r, 2 * r)
    drawArc(ink, startAngle = -90f + gap, sweepAngle = 360f - 2 * gap, useCenter = false, topLeft = ringTL, size = ringSize,
        alpha = 0.2f * a, style = Stroke(width = lw))
    val p = input.progress.toFloat()
    val tipShows = 360f * p > gap && 360f * p < 360f - gap
    val sweep = min(360f * p, 360f - gap) - gap
    if (sweep > 0) {
        if (t != null) {
            for ((width, glow) in listOf(3.4f to 0.13f, 2.1f to 0.16f)) {
                drawArc(ink, startAngle = -90f + gap, sweepAngle = sweep, useCenter = false, topLeft = ringTL, size = ringSize,
                    alpha = glow * a, style = Stroke(width = lw * width))
            }
        }
        drawArc(ink, startAngle = -90f + gap, sweepAngle = sweep, useCenter = false, topLeft = ringTL, size = ringSize,
            alpha = a, style = Stroke(width = lw))
    }
    if (tipShows && t != null) fillHalo(polar(c, p * 2 * PI, r), lw * (4 + Ambient.breath(t).toFloat()), ink, 0.55f * a)
    if (tipShows) drawCircle(ink, radius = lw * 0.9f, center = polar(c, p * 2 * PI, r), alpha = a)
    // The marker the ring is heading for: a plain ring at night, with sun rays only after wake.
    val top = polar(c, 0.0, r)
    if (input.day > 0) {
        for (i in 0 until 8) {
            val ang = i * PI / 4
            drawLine(ink, polar(top, ang, sr * 1.15f), polar(top, ang, sr * 1.5f), strokeWidth = max(1.5f, lw * 0.25f), cap = StrokeCap.Round, alpha = input.day)
        }
    }
    drawCircle(ink, radius = sr * 0.8f, center = top, alpha = a, style = Stroke(width = max(1.5f, lw * 0.3f)))

    // Moon → sun in the middle, reusing the Classic morph (unit radius = 30% of the box).
    if (t != null) {
        drawLivelyMoonSun(c, u * 0.62f, input, t)
        return
    }
    val scale = u * 0.62f * 0.30f
    val body = MoonSunGeometry.body(input.state.morph)
    val outline = Path()
    var i = 0
    while (i < body.size) {
        val x = c.x + body[i] * scale
        val y = c.y + body[i + 1] * scale
        if (i == 0) outline.moveTo(x, y) else outline.lineTo(x, y)
        i += 2
    }
    outline.close()
    if (input.day > 0) drawPath(outline, ink, alpha = 0.22f * input.day)
    val line = Stroke(width = max(2f, u * 0.006f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(outline, ink, alpha = a, style = line)
    val facePath = Path()
    for (f in MoonSunGeometry.face(input.state.morph)) {
        facePath.moveTo(c.x + f.ax.toFloat() * scale, c.y + f.ay.toFloat() * scale)
        facePath.quadraticTo(c.x + f.cx.toFloat() * scale, c.y + f.cy.toFloat() * scale, c.x + f.bx.toFloat() * scale, c.y + f.by.toFloat() * scale)
    }
    drawPath(facePath, ink, alpha = a, style = line)
}

// endregion

// region 3 Sky Journey

private fun DrawScope.drawSkyJourney(input: SceneInput, live: Double?) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val day = input.day; val a = input.nightAlpha; val warmth = input.state.warmth.toFloat()
    if (day > 0) {
        fillAll(hex(0xFCE7C1), day)
        fillGlow(h * 0.3f, h * 0.74f, hex(0xFBCB80), day)
        if (live != null) drawClouds(live, Color.White, 0.8f * day)
    }
    if (warmth > 0 && day < 1) {
        fillGlow(h * 0.36f, h * 0.74f, hex(0x4A2606), warmth * a * (1 - day))
    }
    if (day < 1) {
        val na = (1 - day) * a
        drawNightStars(input.litStars, hex(0x6A5A3A), na)
        val p0 = Offset(w * 0.08f, h * 0.62f); val ctl = Offset(w * 0.5f, -h * 0.18f); val p2 = Offset(w * 0.92f, h * 0.62f)
        val arc = Path().apply { moveTo(p0.x, p0.y); quadraticTo(ctl.x, ctl.y, p2.x, p2.y) }
        drawPath(arc, input.ink, alpha = 0.45f * na,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 10.dp.toPx()))))
        val breath = if (live == null) 0f else Ambient.breath(live).toFloat()
        // The moon reaches the far hill as the warm-up starts, rests there until wake, then sinks as the sun comes up.
        val t = clamp01(1 - input.state.starsRemaining).toFloat()
        val mt = 1 - t
        val moon = Offset(
            mt * mt * p0.x + 2 * mt * t * ctl.x + t * t * p2.x,
            mt * mt * p0.y + 2 * mt * t * ctl.y + t * t * p2.y + day * u * 0.12f + breath * u * 0.004f,
        )
        if (live != null) fillHalo(moon, u * 0.2f, hex(0xF2C55C), (0.35f + 0.04f * breath) * na)
        fillCrescent(moon, u * 0.075f, hex(0xF2C55C), na)
    }
    if (day > 0) {
        val y = h * 0.74f - day * h * 0.32f
        if (live != null) fillHalo(Offset(w * 0.5f, y), u * 0.4f, hex(0xFFB53D), 0.6f * day)
        drawSun(Offset(w * 0.5f, y), u * 0.15f, hex(0xF6A623), hex(0xF6A623).copy(alpha = day), hex(0x5B3304),
            alpha = day, rays = day > 0.2f, spin = (live ?: 0.0) * 0.12)
    }
    drawPath(hillPath(0.70f, 0.2f, 0.62f, 0.45f, 0.68f, 0.75f, 0.74f, 1f, 0.67f), mixHex(if (live == null) 0x0A0C14 else 0x1C1730, 0x8DBF73, day))
    drawPath(hillPath(0.80f, 0.55f, 0.70f, 1f, 0.78f), mixHex(if (live == null) 0x06070C else 0x130F22, 0x5F9A55, day))
    if (live != null) drawFireflies(live, 1 - day)
}

// endregion

// region 5 Sleepy Buddy

/** Draws Pip, the round sleepy buddy, centred on [c] with body radius [s]. */
fun DrawScope.drawPip(c: Offset, s: Float, body: Color, innerEar: Color, line: Color, awake: Boolean) {
    for (side in listOf(-1f, 1f)) {
        drawCircle(body, radius = s * 0.26f, center = Offset(c.x + side * s * 0.58f, c.y - s * 0.75f))
        drawCircle(innerEar, radius = s * 0.13f, center = Offset(c.x + side * s * 0.6f, c.y - s * 0.78f))
    }
    drawOval(body, topLeft = Offset(c.x - s, c.y - s * 0.88f), size = Size(s * 2, s * 1.76f))
    if (awake) {
        for (side in listOf(-1f, 1f)) {
            drawOval(hex(0xF4A9A0), topLeft = Offset(c.x + side * s * 0.5f - s * 0.11f, c.y + s * 0.085f), size = Size(s * 0.22f, s * 0.15f))
        }
    }
    drawFace(Offset(c.x, c.y + s * 0.05f), s * 0.7f, awake, line)
}

/** Pip's spotty blanket, tucked up to the chin. */
private fun DrawScope.drawBlanket(c: Offset, s: Float, fill: Color, trim: Color, alpha: Float) {
    fun x(v: Float) = c.x + v * s
    fun y(v: Float) = c.y + v * s
    val cover = Path().apply {
        moveTo(x(-1.3f), y(0.62f))
        quadraticTo(x(0f), y(0.3f), x(1.3f), y(0.62f))
        cubicTo(x(1.42f), y(1f), x(1.46f), y(1.2f), x(1.36f), y(1.36f))
        quadraticTo(x(0f), y(1.56f), x(-1.36f), y(1.36f))
        cubicTo(x(-1.46f), y(1.2f), x(-1.42f), y(1f), x(-1.3f), y(0.62f))
        close()
    }
    drawPath(cover, fill, alpha = alpha)
    val hem = Path().apply { moveTo(x(-1.26f), y(0.66f)); quadraticTo(x(0f), y(0.34f), x(1.26f), y(0.66f)) }
    drawPath(hem, trim, alpha = alpha, style = Stroke(width = s * 0.2f, cap = StrokeCap.Round))
    for ((sx, sy) in listOf(-0.8f to 1.02f, 0f to 0.92f, 0.8f to 1.02f, -0.4f to 1.24f, 0.4f to 1.24f)) {
        drawCircle(trim, radius = s * 0.055f, center = Offset(x(sx), y(sy)), alpha = alpha)
    }
}

private fun DrawScope.drawBuddy(input: SceneInput, measurer: TextMeasurer, t: Double?) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val day = input.day; val a = input.nightAlpha
    if (day > 0) {
        fillAll(hex(0xCDEFE3), day)
        if (t != null) {
            drawClouds(t, Color.White, 0.8f * day)
            drawSparkles(t, day)
        }
    }
    // While charging, Pip breathes while asleep and bounces in the morning.
    val breath = if (t == null) 0f else Ambient.breath(t).toFloat()
    val bounce = if (t == null) 0f else abs(sin(t * 1.6)).toFloat() * u * 0.02f * day
    val wave = if (t == null) 0f else sin(t * 2.6).toFloat()
    val c = Offset(w / 2, h * 0.54f - bounce)
    val s = u * 0.24f * (1 + 0.014f * breath * (1 - day))
    if (t != null) drawMeadow(day, 0.54f + 0.23f * u / h, t)
    // A moon hangs above Pip all night; the sun takes its place at wake.
    val headroom = h * 0.54f - u * 0.2424f
    val sunC = Offset(w / 2, headroom * 0.58f)
    val sunR = min(u * 0.085f, headroom * 0.2f)
    if (day > 0) {
        if (t != null) fillHalo(sunC, sunR * 2.6f, hex(0xFFC94A), 0.6f * day)
        drawCircle(hex(0xFFC94A), radius = sunR, center = sunC, alpha = day)
        for (i in 0 until 8) {
            val ang = i * PI / 4 + (t ?: 0.0) * 0.12
            drawLine(hex(0xFFC94A), polar(sunC, ang, sunR * 1.3f), polar(sunC, ang, sunR * 1.6f), strokeWidth = sunR * 0.14f, cap = StrokeCap.Round, alpha = day)
        }
    }
    if (day < 1) {
        val na = (1 - day) * a
        drawNightStars(input.litStars, hex(0x5A4C9A), na)
        if (t != null) fillHalo(sunC, sunR * 2.6f, hex(0xF2C55C), (0.35f + 0.04f * breath) * na)
        fillCrescent(sunC, sunR, hex(0xF2C55C), na)
        driftingZzz(measurer, Offset(c.x + s * 0.95f, c.y - s * 1.45f), u * 0.08f, hex(if (t == null) 0x6A5CB0 else 0xB9A8F0).copy(alpha = na), t)
    }
    if (day > 0) {
        val arm = Stroke(width = s * 0.28f, cap = StrokeCap.Round)
        drawLine(hex(0x8FDCC0), Offset(c.x - s * 0.9f, c.y + s * 0.05f), Offset(c.x - s * (1.35f + 0.12f * wave), c.y - s * 0.7f), strokeWidth = arm.width, cap = StrokeCap.Round, alpha = day)
        drawLine(hex(0x8FDCC0), Offset(c.x + s * 0.9f, c.y + s * 0.05f), Offset(c.x + s * (1.35f - 0.12f * wave), c.y - s * 0.7f), strokeWidth = arm.width, cap = StrokeCap.Round, alpha = day)
    }
    // Pre-dimmed colours rather than alpha, so the ears don't show through the body.
    val bodyRgb = SkyPalette.mix(if (t == null) 0x1F3A33 else 0x4C8A78, 0x8FDCC0, day.toDouble())
    fun dimmed(rgb: Int) = rgbColor(SkyPalette.mix(0x000000, rgb, a.toDouble()))
    drawPip(c, s, dimmed(bodyRgb), dimmed(SkyPalette.mix(if (t == null) 0x2B4A42 else 0x5FA08C, 0x6CC4A6, day.toDouble())), dimmed(0x2A1E5C), awake = day > 0.5f)
    if (day < 1) drawBlanket(c, s, dimmed(if (t == null) 0x211850 else 0x57409C), dimmed(if (t == null) 0x3A2D78 else 0x8570CC), alpha = 1 - day)
    if (day > 0) {
        // Clear of Pip on a tablet held sideways too.
        val star = starPath(Offset(w / 2, max(h * 0.82f, c.y + s * 0.88f + u * 0.1f)), u * 0.08f)
        drawPath(star, hex(0xFFC94A), alpha = day)
        drawPath(star, hex(0x2A1E5C), alpha = day, style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round))
    }
}

// endregion

// region 7 Learn the Clock

private fun minutesOfDay(millis: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

/**
 * Draws a clock face: minute dots, numbers, an "almost" band on the rim from [bandFrom] to the sun
 * sticker at [sunAt] (minutes of the day), and hands at [handsAt]. The hands stop short of the
 * numbers so none is covered.
 */
fun DrawScope.drawClockFace(
    measurer: TextMeasurer,
    c: Offset,
    r: Float,
    ink: Color,
    sunFill: Color,
    band: Color,
    bandFrom: Int,
    sunAt: Int,
    handsAt: Int,
    alpha: Float = 1f,
    faceFill: Color? = null,
) {
    val u = r / 0.38f
    if (faceFill != null) drawCircle(faceFill, radius = r, center = c, alpha = alpha)
    drawCircle(ink, radius = r, center = c, alpha = 0.4f * alpha, style = Stroke(width = max(2f, u * 0.01f)))
    for (i in 0 until 60) {
        if (i % 5 != 0) drawCircle(ink, radius = max(0.6.dp.toPx(), u * 0.0035f), center = polar(c, i / 60.0 * 2 * PI, r * 0.91f), alpha = alpha)
    }
    val a0 = ClockMath.clock12Angle(bandFrom).toFloat()
    var a1 = ClockMath.clock12Angle(sunAt).toFloat()
    if (a1 < a0) a1 += 360f
    drawArc(band, startAngle = a0 - 90f, sweepAngle = max(1f, a1 - a0), useCenter = false,
        topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r), alpha = alpha,
        style = Stroke(width = u * 0.026f, cap = StrokeCap.Round))
    val numberStyle = TextStyle(color = ink.copy(alpha = alpha), fontSize = (u * 0.068f).toSp(), fontWeight = FontWeight.SemiBold)
    for (i in 1..12) {
        val p = polar(c, i * PI / 6, r * 0.77f)
        val layout = measurer.measure(i.toString(), numberStyle)
        drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
    }
    val sp = polar(c, ClockMath.clock12Angle(sunAt) * PI / 180, r)
    drawCircle(sunFill, radius = u * 0.05f, center = sp, alpha = alpha)
    drawCircle(ink, radius = u * 0.05f, center = sp, alpha = alpha, style = Stroke(width = 2.dp.toPx()))
    val hourA = ClockMath.clock12Angle(handsAt) * PI / 180
    val minA = (handsAt % 60) / 60.0 * 2 * PI
    drawLine(ink, c, polar(c, hourA, r * 0.4f), strokeWidth = u * 0.03f, cap = StrokeCap.Round, alpha = alpha)
    drawLine(ink, c, polar(c, minA, r * 0.62f), strokeWidth = u * 0.014f, cap = StrokeCap.Round, alpha = alpha)
    drawCircle(ink, radius = u * 0.022f, center = c, alpha = alpha)
}

private fun DrawScope.drawClockScene(input: SceneInput, measurer: TextMeasurer, t: Double?) {
    val u = min(size.width, size.height)
    val day = input.day; val a = input.nightAlpha
    if (day > 0) {
        fillAll(hex(0xFFF6DA), day)
        if (t != null) {
            drawClouds(t, Color.White, day)
            drawSparkles(t, 0.8f * day)
        }
    }
    if (t != null) drawMeadow(day, 0.86f, t)
    val c = Offset(size.width / 2, size.height / 2)
    // Not every child can read a clock yet, so the moon and sun sit beside the face:
    // above it when the screen is tall, to its left when it is wide.
    val room = max(size.width, size.height) / 2 - u * 0.43f
    val spotR = min(u * 0.11f, room * 0.34f)
    val spot = if (size.height >= size.width) Offset(size.width / 2, room * 0.62f) else Offset(room * 0.5f, size.height / 2)
    if (day < 1) {
        val na = (1 - day) * a
        if (t != null) {
            fillHalo(spot, spotR * 2.4f, hex(0xF2C55C), (0.35f + 0.04f * Ambient.breath(t).toFloat()) * na)
            fillHalo(c, u * 0.5f, input.ink, 0.14f * na)
        }
        fillCrescent(spot, spotR, if (t == null) input.ink else hex(0xF2C55C), na)
    }
    if (day > 0) {
        if (t != null) fillHalo(spot, spotR * 1.9f, hex(0xFFC23D), 0.6f * day)
        drawSun(spot, spotR * 0.62f, hex(0xFFB21E), hex(0xF3A04A), hex(0x1F3B5A), alpha = day, spin = (t ?: 0.0) * 0.12)
    }
    val from = minutesOfDay(input.warmupStart); val to = minutesOfDay(input.wake); val now = minutesOfDay(input.now)
    if (day < 1) drawClockFace(measurer, c, u * 0.38f, input.ink, input.ink, input.ink, from, to, now, alpha = (1 - day) * a)
    if (day > 0) drawClockFace(measurer, c, u * 0.38f, hex(0x1F3B5A), hex(0xFFB21E), hex(0xF3A04A), from, to, now, alpha = day)
}

// endregion
