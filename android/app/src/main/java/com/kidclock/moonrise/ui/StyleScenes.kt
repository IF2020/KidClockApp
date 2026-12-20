package com.kidclock.moonrise.ui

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
) {
    /** Brightness of the night artwork: the parent's setting through the night, full at wake. */
    val nightAlpha: Float get() = SkyPalette.opacity(state, dim.toDouble()).toFloat()
    /** 0 at night, 1 once the sun is fully up. */
    val day: Float get() = state.morph.toFloat()
    val ink: Color get() = rgbColor(SkyPalette.strokeRgb(state, nightColor))
    val litStars: Int get() = if (starsEnabled) state.litStars(starCount) else 0
}

/** Picks the child-facing artwork for the chosen look. */
@Composable
fun StyledSky(style: DesignStyle, input: SceneInput, modifier: Modifier = Modifier) {
    if (style == DesignStyle.CLASSIC) {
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
            when (style) {
                DesignStyle.STORYBOOK -> drawStorybook(input, measurer)
                DesignStyle.DIAL -> drawDial(input)
                DesignStyle.SKY -> drawSkyJourney(input)
                DesignStyle.BUDDY -> drawBuddy(input, measurer)
                DesignStyle.CLOCK -> drawClockScene(input, measurer)
                DesignStyle.CLASSIC -> Unit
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

/** A round sun with a face and eight rays. */
fun DrawScope.drawSun(c: Offset, r: Float, fill: Color, ray: Color, line: Color, alpha: Float = 1f, rays: Boolean = true) {
    if (rays) {
        for (i in 0 until 8) {
            val a = i * PI / 4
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

private fun DrawScope.drawZzz(measurer: TextMeasurer, at: Offset, px: Float, color: Color) {
    drawText(measurer, "z", topLeft = at, style = TextStyle(color = color, fontSize = px.toSp(), fontWeight = FontWeight.Bold))
    drawText(measurer, "z", topLeft = Offset(at.x + px * 0.8f, at.y - px * 0.9f),
        style = TextStyle(color = color, fontSize = (px * 0.75f).toSp(), fontWeight = FontWeight.Bold))
}

private fun DrawScope.fillAll(color: Color, alpha: Float) =
    drawRect(color, topLeft = Offset(-8f, -8f), size = Size(size.width + 16f, size.height + 16f), alpha = alpha)

private fun DrawScope.hills(back: Path, front: Path, backColor: Color, frontColor: Color) {
    drawPath(back, backColor)
    drawPath(front, frontColor)
}

// endregion

// region 1 Storybook

private fun DrawScope.drawStorybook(input: SceneInput, measurer: TextMeasurer) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val day = input.day; val a = input.nightAlpha; val warmth = input.state.warmth.toFloat()
    if (day > 0) fillAll(hex(0xFFE3A3), day)
    if (warmth > 0 && day < 1) {
        drawRect(hex(0x3A1E05), topLeft = Offset(0f, h * 0.62f), size = Size(w, h * 0.2f), alpha = warmth * 0.55f * a * (1 - day))
    }
    if (day < 1) {
        val na = (1 - day) * a
        drawNightStars(input.litStars, hex(0x8A6A2A), na)
        val mc = Offset(w * 0.5f + u * 0.03f, h * 0.36f)
        val r = u * 0.2f
        fillCrescent(mc, r, hex(0xF2C55C), na)
        val face = Path().apply {
            moveTo(mc.x - r * 0.72f, mc.y - r * 0.12f)
            quadraticTo(mc.x - r * 0.6f, mc.y, mc.x - r * 0.48f, mc.y - r * 0.12f)
            moveTo(mc.x - r * 0.74f, mc.y + r * 0.3f)
            quadraticTo(mc.x - r * 0.6f, mc.y + r * 0.46f, mc.x - r * 0.46f, mc.y + r * 0.3f)
        }
        drawPath(face, hex(0x2B2540), alpha = na, style = Stroke(width = max(2f, r * 0.06f), cap = StrokeCap.Round))
        val tip = Offset(mc.x + r * 0.6f, mc.y - r * 1.5f)
        val cap = Path().apply {
            val b1 = polar(mc, -0.95, r); val b2 = polar(mc, 0.22, r * 0.98f)
            moveTo(b1.x, b1.y); lineTo(b2.x, b2.y); lineTo(tip.x, tip.y); close()
        }
        drawPath(cap, hex(0x5B6BB5), alpha = na)
        drawCircle(hex(0xE6E3F0), radius = r * 0.11f, center = tip, alpha = na)
        drawZzz(measurer, Offset(mc.x + r * 0.85f, mc.y - r * 0.4f), u * 0.07f, hex(0x8A6A2A).copy(alpha = na))
    }
    if (day > 0) {
        drawSun(Offset(w * 0.5f, h * 0.34f + (1 - day) * u * 0.3f), u * 0.16f,
            hex(0xFFB938), hex(0xE8931F), hex(0x2B2540), alpha = day)
    }
    val back = Path().apply {
        moveTo(0f, h * 0.80f)
        quadraticTo(w * 0.28f, h * 0.70f, w * 0.53f, h * 0.78f)
        quadraticTo(w * 0.78f, h * 0.84f, w, h * 0.76f)
        lineTo(w, h + 8); lineTo(0f, h + 8); close()
    }
    drawPath(back, mixHex(0x0C0F1E, 0x7DB36A, day))

    val hw = u * 0.2f; val hx = w * 0.36f; val hb = h * 0.785f
    val wallTL = Offset(hx - hw / 2, hb - hw * 0.8f); val wallSize = Size(hw, hw * 0.8f)
    val roof = Path().apply {
        moveTo(hx - hw * 0.62f, hb - hw * 0.78f); lineTo(hx, hb - hw * 1.38f); lineTo(hx + hw * 0.62f, hb - hw * 0.78f); close()
    }
    drawRect(mixHex(0x121629, 0xF7EBD6, day), wallTL, wallSize)
    drawPath(roof, mixHex(0x101326, 0xD9694A, day))
    val winTL = Offset(hx - hw * 0.15f, hb - hw * 0.55f); val winSize = Size(hw * 0.3f, hw * 0.26f)
    val nightWindow = SkyPalette.mix(0x2A1E08, 0xFFC24A, (warmth * 0.7f * a).toDouble())
    drawRect(rgbColor(SkyPalette.mix(nightWindow, 0xFFD36B, day.toDouble())), winTL, winSize)
    if (day > 0) {
        val ink = hex(0x2B2540)
        val line = Stroke(width = 2.dp.toPx())
        drawRect(ink, wallTL, wallSize, alpha = day, style = line)
        drawPath(roof, ink, alpha = day, style = line)
        drawRect(ink, winTL, winSize, alpha = day, style = line)
        val bx = w * 0.72f; val by = h * 0.62f
        val bird = Path().apply {
            moveTo(bx, by)
            quadraticTo(bx + u * 0.02f, by - u * 0.03f, bx + u * 0.04f, by)
            quadraticTo(bx + u * 0.06f, by - u * 0.03f, bx + u * 0.08f, by)
        }
        drawPath(bird, ink, alpha = day, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
    val front = Path().apply {
        moveTo(0f, h * 0.90f); quadraticTo(w * 0.4f, h * 0.82f, w, h * 0.88f); lineTo(w, h + 8); lineTo(0f, h + 8); close()
    }
    drawPath(front, mixHex(0x080A14, 0x5E9A50, day))
}

// endregion

// region 2 The Dial

private fun DrawScope.drawDial(input: SceneInput) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val a = input.nightAlpha
    val c = Offset(w / 2, h / 2)
    val r = u * 0.40f
    val lw = max(4.dp.toPx(), u * 0.022f) * (1 + input.day * 0.6f)
    val ink = input.ink
    drawCircle(ink, radius = r, center = c, alpha = 0.2f * a, style = Stroke(width = lw))
    val p = input.progress.toFloat()
    if (p > 0) {
        drawArc(ink, startAngle = -90f, sweepAngle = 360f * p, useCenter = false,
            topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r), alpha = a, style = Stroke(width = lw, cap = StrokeCap.Round))
    }
    if (p < 1) drawCircle(ink, radius = lw * 0.9f, center = polar(c, p * 2 * PI, r), alpha = a)
    // The little sun the ring is heading for.
    val top = polar(c, 0.0, r)
    val sr = lw * 1.5f
    drawCircle(Color.Black, radius = sr * 1.6f, center = top)
    for (i in 0 until 8) {
        val ang = i * PI / 4
        drawLine(ink, polar(top, ang, sr * 1.15f), polar(top, ang, sr * 1.5f), strokeWidth = max(1.5f, lw * 0.25f), cap = StrokeCap.Round, alpha = a)
    }
    drawCircle(ink, radius = sr * 0.8f, center = top, alpha = a, style = Stroke(width = max(1.5f, lw * 0.3f)))

    // Moon → sun in the middle, reusing the Classic morph (unit radius = 30% of the box).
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

private fun DrawScope.drawSkyJourney(input: SceneInput) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val day = input.day; val a = input.nightAlpha; val warmth = input.state.warmth.toFloat()
    if (day > 0) {
        fillAll(hex(0xFCE7C1), day)
        drawRect(hex(0xFBD79A), topLeft = Offset(-8f, h * 0.48f), size = Size(w + 16, h * 0.22f), alpha = day)
    }
    if (warmth > 0 && day < 1) {
        drawRect(hex(0x4A2606), topLeft = Offset(0f, h * 0.52f), size = Size(w, h * 0.18f), alpha = warmth * 0.6f * a * (1 - day))
    }
    if (day < 1) {
        val na = (1 - day) * a
        drawNightStars(input.litStars, hex(0x6A5A3A), na)
        val p0 = Offset(w * 0.08f, h * 0.62f); val ctl = Offset(w * 0.5f, -h * 0.18f); val p2 = Offset(w * 0.92f, h * 0.62f)
        val arc = Path().apply { moveTo(p0.x, p0.y); quadraticTo(ctl.x, ctl.y, p2.x, p2.y) }
        drawPath(arc, input.ink, alpha = 0.45f * na,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 10.dp.toPx()))))
        // The moon reaches the far hill as the warm-up starts, then sinks behind it.
        val t = clamp01(1 - input.state.starsRemaining).toFloat()
        val mt = 1 - t
        val moon = Offset(
            mt * mt * p0.x + 2 * mt * t * ctl.x + t * t * p2.x,
            mt * mt * p0.y + 2 * mt * t * ctl.y + t * t * p2.y + warmth * u * 0.12f,
        )
        fillCrescent(moon, u * 0.075f, hex(0xF2C55C), na)
    }
    if (warmth > 0) {
        val y = h * 0.74f - day * h * 0.32f
        drawSun(Offset(w * 0.5f, y), u * 0.15f, hex(0xF6A623), hex(0xF6A623).copy(alpha = day), hex(0x5B3304),
            alpha = max(day, warmth * 0.35f * a), rays = day > 0.2f)
    }
    val back = Path().apply {
        moveTo(0f, h * 0.70f)
        quadraticTo(w * 0.2f, h * 0.62f, w * 0.45f, h * 0.68f)
        quadraticTo(w * 0.75f, h * 0.74f, w, h * 0.67f)
        lineTo(w, h + 8); lineTo(0f, h + 8); close()
    }
    val front = Path().apply {
        moveTo(0f, h * 0.80f); quadraticTo(w * 0.55f, h * 0.70f, w, h * 0.78f); lineTo(w, h + 8); lineTo(0f, h + 8); close()
    }
    hills(back, front, mixHex(0x0A0C14, 0x8DBF73, day), mixHex(0x06070C, 0x5F9A55, day))
}

// endregion

// region 5 Sleepy Buddy

/** Draws Pip, the round sleepy buddy, centred on [c] with body radius [s]. */
fun DrawScope.drawPip(c: Offset, s: Float, body: Color, line: Color, awake: Boolean, alpha: Float = 1f) {
    drawCircle(body, radius = s * 0.26f, center = Offset(c.x - s * 0.58f, c.y - s * 0.75f), alpha = alpha)
    drawCircle(body, radius = s * 0.26f, center = Offset(c.x + s * 0.58f, c.y - s * 0.75f), alpha = alpha)
    drawOval(body, topLeft = Offset(c.x - s, c.y - s * 0.88f), size = Size(s * 2, s * 1.76f), alpha = alpha)
    drawFace(Offset(c.x, c.y + s * 0.05f), s * 0.7f, awake, line, alpha)
}

private fun DrawScope.drawBuddy(input: SceneInput, measurer: TextMeasurer) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val day = input.day; val a = input.nightAlpha; val warmth = input.state.warmth.toFloat()
    if (day > 0) fillAll(hex(0xCDEFE3), day)
    val c = Offset(w / 2, h * 0.54f)
    val s = u * 0.24f
    if (warmth > 0) {
        drawCircle(hex(0xFFC94A), radius = u * (0.04f + 0.06f * warmth), center = Offset(w / 2, h * 0.17f), alpha = max(day, warmth * 0.4f * a))
    }
    if (day < 1) {
        val na = (1 - day) * a
        drawNightStars(input.litStars, hex(0x5A4C9A), na)
        drawZzz(measurer, Offset(c.x + s * 0.95f, c.y - s * 1.45f), u * 0.08f, hex(0x6A5CB0).copy(alpha = na))
    }
    if (day > 0) {
        val arm = Stroke(width = s * 0.28f, cap = StrokeCap.Round)
        drawLine(hex(0x8FDCC0), Offset(c.x - s * 0.9f, c.y + s * 0.05f), Offset(c.x - s * 1.35f, c.y - s * 0.7f), strokeWidth = arm.width, cap = StrokeCap.Round, alpha = day)
        drawLine(hex(0x8FDCC0), Offset(c.x + s * 0.9f, c.y + s * 0.05f), Offset(c.x + s * 1.35f, c.y - s * 0.7f), strokeWidth = arm.width, cap = StrokeCap.Round, alpha = day)
    }
    // Pre-dimmed colours rather than alpha, so the ears don't show through the body.
    val bodyRgb = SkyPalette.mix(0x1F3A33, 0x8FDCC0, day.toDouble())
    drawPip(c, s, rgbColor(SkyPalette.mix(0x000000, bodyRgb, a.toDouble())), rgbColor(SkyPalette.mix(0x000000, 0x2A1E5C, a.toDouble())), awake = day > 0.5f)
    if (day < 1) {
        val blanket = Path().apply {
            moveTo(c.x - s * 1.25f, c.y + s * 0.55f)
            quadraticTo(c.x, c.y + s * 1.1f, c.x + s * 1.25f, c.y + s * 0.55f)
        }
        drawPath(blanket, hex(0x3A2D78), alpha = (1 - day) * a, style = Stroke(width = s * 0.35f, cap = StrokeCap.Round))
    }
    if (day > 0) {
        val star = starPath(Offset(w / 2, h * 0.82f), u * 0.08f)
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
 * Draws a clock face centred in the canvas: numbers, an orange "almost" band from [bandFrom] to
 * [bandTo] (minutes of the day), a sun sticker at [sunAt], and hands at [handsAt].
 */
fun DrawScope.drawClockFace(
    measurer: TextMeasurer,
    c: Offset,
    r: Float,
    ink: Color,
    sunFill: Color,
    bandFrom: Int,
    bandTo: Int,
    sunAt: Int,
    handsAt: Int,
    alpha: Float = 1f,
    faceFill: Color? = null,
) {
    val u = r / 0.38f
    if (faceFill != null) drawCircle(faceFill, radius = r, center = c, alpha = alpha)
    drawCircle(ink, radius = r, center = c, alpha = 0.5f * alpha, style = Stroke(width = max(2f, u * 0.01f)))
    val a0 = ClockMath.clock12Angle(bandFrom).toFloat()
    var a1 = ClockMath.clock12Angle(bandTo).toFloat()
    if (a1 < a0) a1 += 360f
    val br = r * 0.9f
    drawArc(hex(0xF3A04A), startAngle = a0 - 90f, sweepAngle = max(1f, a1 - a0), useCenter = false,
        topLeft = Offset(c.x - br, c.y - br), size = Size(2 * br, 2 * br), alpha = 0.75f * alpha,
        style = Stroke(width = u * 0.03f, cap = StrokeCap.Round))
    val numberStyle = TextStyle(color = ink.copy(alpha = alpha), fontSize = (u * 0.068f).toSp(), fontWeight = FontWeight.SemiBold)
    for (i in 1..12) {
        val p = polar(c, i * PI / 6, r * 0.74f)
        val layout = measurer.measure(i.toString(), numberStyle)
        drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
    }
    val sp = polar(c, ClockMath.clock12Angle(sunAt) * PI / 180, r)
    drawCircle(sunFill, radius = u * 0.05f, center = sp, alpha = alpha)
    drawCircle(ink, radius = u * 0.05f, center = sp, alpha = alpha, style = Stroke(width = 2.dp.toPx()))
    val hourA = ClockMath.clock12Angle(handsAt) * PI / 180
    val minA = (handsAt % 60) / 60.0 * 2 * PI
    drawLine(ink, c, polar(c, hourA, r * 0.5f), strokeWidth = u * 0.03f, cap = StrokeCap.Round, alpha = alpha)
    drawLine(ink, c, polar(c, minA, r * 0.78f), strokeWidth = u * 0.014f, cap = StrokeCap.Round, alpha = alpha)
    drawCircle(ink, radius = u * 0.022f, center = c, alpha = alpha)
}

private fun DrawScope.drawClockScene(input: SceneInput, measurer: TextMeasurer) {
    val u = min(size.width, size.height)
    val day = input.day; val a = input.nightAlpha
    if (day > 0) fillAll(hex(0xFFF6DA), day)
    val c = Offset(size.width / 2, size.height / 2)
    val from = minutesOfDay(input.warmupStart); val to = minutesOfDay(input.wake); val now = minutesOfDay(input.now)
    if (day < 1) drawClockFace(measurer, c, u * 0.38f, input.ink, input.ink, from, to, to, now, alpha = (1 - day) * a)
    if (day > 0) drawClockFace(measurer, c, u * 0.38f, hex(0x1F3B5A), hex(0xFFB21E), from, to, to, now, alpha = day)
}

// endregion
