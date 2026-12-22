package com.kidclock.moonrise.ui

import kotlin.math.max
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kidclock.moonrise.core.MoonSunGeometry
import com.kidclock.moonrise.core.NightColor
import com.kidclock.moonrise.core.NightStage
import com.kidclock.moonrise.core.NightState
import com.kidclock.moonrise.core.SkyPalette
import kotlin.math.min

fun rgbColor(rgb: Int, alpha: Float = 1f) = Color(0xFF000000.toInt() or rgb).copy(alpha = alpha)

/**
 * Draws one frame of the sleep trainer on pure #000000. Only thin strokes are lit, so on OLED
 * almost every pixel stays off.
 */
@Composable
fun SkyCanvas(
    state: NightState,
    nightColor: NightColor,
    strokeOpacity: Float,
    starsEnabled: Boolean,
    starCount: Int,
    modifier: Modifier = Modifier,
    burnInX: Dp = 0.dp,
    burnInY: Dp = 0.dp,
) {
    val color = rgbColor(SkyPalette.strokeRgb(state, nightColor))
    val alpha = SkyPalette.opacity(state, strokeOpacity.toDouble()).toFloat()
    val body = remember(state.morph) { MoonSunGeometry.body(state.morph) }
    val face = remember(state.morph) { MoonSunGeometry.face(state.morph) }
    val stars = MoonSunGeometry.starCentres(starCount, if (starsEnabled) state.litStars(starCount) else 0)
    val description = when (state.stage) {
        NightStage.DEEP_NIGHT -> "Sleeping moon. Stay in bed."
        NightStage.WARMUP -> "The moon is getting warmer. Morning is coming soon."
        NightStage.OK_TO_WAKE -> "Smiling sun. OK to wake."
    }

    Canvas(
        modifier
            .background(Color.Black)
            .semantics { contentDescription = description },
    ) {
        val r = min(size.width, size.height) * 0.30f
        val cx = size.width / 2
        val cy = size.height / 2
        fun p(x: Double, y: Double) = Offset(cx + x.toFloat() * r, cy + y.toFloat() * r)
        // Thin on a phone, and in proportion on a tablet so the moon doesn't turn into a hairline.
        val width = max(1.75.dp.toPx(), min(size.width, size.height) * 0.0045f)
        val line = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

        translate(burnInX.toPx(), burnInY.toPx()) {
            // Countdown stars: small four-point sparkles.
            val s = MoonSunGeometry.STAR_SIZE
            for ((x, y) in stars) {
                drawLine(color, p(x, y - s), p(x, y + s), width * 0.72f, StrokeCap.Round, alpha = alpha)
                drawLine(color, p(x - s, y), p(x + s, y), width * 0.72f, StrokeCap.Round, alpha = alpha)
            }

            val outline = Path()
            var i = 0
            while (i < body.size) {
                val x = cx + body[i] * r
                val y = cy + body[i + 1] * r
                if (i == 0) outline.moveTo(x, y) else outline.lineTo(x, y)
                i += 2
            }
            outline.close()
            // The sun fills in softly as it wakes, so it reads from across the room.
            if (state.morph > 0) drawPath(outline, color, alpha = 0.22f * state.morph.toFloat())
            drawPath(outline, color, alpha = alpha, style = line)

            val facePath = Path()
            for (c in face) {
                val a = p(c.ax, c.ay)
                val ctl = p(c.cx, c.cy)
                val b = p(c.bx, c.by)
                facePath.moveTo(a.x, a.y)
                facePath.quadraticTo(ctl.x, ctl.y, b.x, b.y)
            }
            drawPath(facePath, color, alpha = alpha, style = line)
        }
    }
}
