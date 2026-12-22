package com.kidclock.moonrise.ui

import java.util.Date
import java.text.SimpleDateFormat
import com.kidclock.moonrise.core.NightState
import com.kidclock.moonrise.core.NightStage
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kidclock.moonrise.core.ClockMath
import com.kidclock.moonrise.core.DesignStyle
import com.kidclock.moonrise.core.DurationText
import com.kidclock.moonrise.core.SleepSchedule
import com.kidclock.moonrise.core.WakeCalculator
import com.kidclock.moonrise.platform.AppSettings
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Buttons, switches and links on the parent screen. */
val DesignStyle.accent: Color
    get() = when (this) {
        DesignStyle.CLASSIC -> hex(0xFFB800)
        DesignStyle.STORYBOOK -> hex(0x3B3470)
        DesignStyle.DIAL -> hex(0xF5B83D)
        DesignStyle.SKY -> hex(0x22305E)
        DesignStyle.BUDDY -> hex(0x8FDCC0)
        DesignStyle.CLOCK -> hex(0x1F3B5A)
    }

/** Page colour behind the parent screen's cards. */
val DesignStyle.pageColor: Color
    get() = when (this) {
        DesignStyle.CLASSIC -> Color.Black
        DesignStyle.STORYBOOK -> hex(0xF3EBDD)
        DesignStyle.DIAL -> hex(0x0B0C0E)
        DesignStyle.SKY -> hex(0xE6EAF5)
        DesignStyle.BUDDY -> hex(0x2A1E5C)
        DesignStyle.CLOCK -> hex(0xF2ECDF)
    }

val DesignStyle.fontFamily: FontFamily
    get() = if (this == DesignStyle.STORYBOOK) FontFamily.Serif else FontFamily.Default

/** Minutes after midnight as "7:15 AM" or "07:15". */
fun clockLabel(minutes: Int, is24: Boolean): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (is24) String.format(Locale.getDefault(), "%02d:%02d", h, m)
    else String.format(Locale.getDefault(), "%d:%02d %s", if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")
}

private fun nowMinutes(): Int {
    val c = Calendar.getInstance()
    return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
}

/** Calls [onPosition] for the first touch and every drag movement, consuming them so the list doesn't scroll. */
private suspend fun PointerInputScope.trackTouches(onPosition: (Offset) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onPosition(down.position)
        drag(down.id) { change ->
            change.consume()
            onPosition(change.position)
        }
    }
}

/** Tonight's wake time with buttons to move it 15 minutes either way. */
@Composable
private fun WakeNudger(settings: AppSettings, is24: Boolean, family: FontFamily) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Nudge("−", "15 minutes earlier") { settings.tonightWakeMinutes = ClockMath.clampMorning(settings.tonightWakeMinutes - 15) }
        Text(clockLabel(settings.tonightWakeMinutes, is24), fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 40.sp, maxLines = 1)
        Nudge("+", "15 minutes later") { settings.tonightWakeMinutes = ClockMath.clampMorning(settings.tonightWakeMinutes + 15) }
    }
}

/** A round − or + button. */
@Composable
internal fun Nudge(symbol: String, label: String, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(2.dp, primary.copy(alpha = 0.6f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val w = 2.5.dp.toPx()
            drawLine(primary, Offset(0f, center.y), Offset(size.width, center.y), w, StrokeCap.Round)
            if (symbol == "+") drawLine(primary, Offset(center.x, 0f), Offset(center.x, size.height), w, StrokeCap.Round)
        }
    }
}

/** The "Tonight" card at the top of the parent screen, drawn in the chosen look. */
@Composable
fun TonightCard(style: DesignStyle, settings: AppSettings, is24: Boolean, onStart: () -> Unit, onDemo: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (style) {
            DesignStyle.STORYBOOK -> StorybookCard(settings, is24)
            DesignStyle.DIAL -> DialCard(settings, is24)
            DesignStyle.SKY -> SkyCard(settings, is24)
            DesignStyle.BUDDY -> BuddyCard(settings, is24)
            DesignStyle.CLOCK -> ClockCard(settings, is24)
            DesignStyle.CLASSIC -> ClassicCard(settings, is24)
        }
        val (title, fill, text) = when (style) {
            DesignStyle.STORYBOOK -> Triple("Tuck in", hex(0x2B2540), hex(0xFBF6EC))
            DesignStyle.DIAL -> Triple("Start night", hex(0xF5B83D), Color.Black)
            DesignStyle.SKY -> Triple("Start the journey", hex(0x22305E), Color.White)
            DesignStyle.BUDDY -> Triple("Night night, Pip", hex(0x8FDCC0), hex(0x2A1E5C))
            DesignStyle.CLASSIC -> Triple("Start Sleep Mode", hex(0xFFB800), hex(0x2A1A00))
            DesignStyle.CLOCK -> Triple("Start night clock", hex(0x1F3B5A), Color.White)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(27.dp))
                .background(fill)
                .clickable(role = Role.Button, onClick = onStart),
            contentAlignment = Alignment.Center,
        ) {
            Text(title, color = text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = style.fontFamily)
        }
        TextButton(onClick = onDemo) { Text("Show the 10-second bedtime demo") }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

// region Classic

@Composable
private fun ClassicCard(settings: AppSettings, is24: Boolean) {
    val wake = WakeCalculator.nextWake(System.currentTimeMillis(), settings.weekdayWakeMinutes, settings.weekendWakeMinutes)
    SkyCanvas(
        state = NightState(NightStage.DEEP_NIGHT, 1.0, 0.6, 0.0),
        nightColor = settings.nightColor,
        strokeOpacity = 1f,
        starsEnabled = settings.starsEnabled,
        starCount = settings.starCount,
        modifier = Modifier.fillMaxWidth().height(168.dp).clip(RoundedCornerShape(14.dp)).clearAndSetSemantics {},
    )
    Text(
        "Sun rises " + SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(wake)),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
    WakeNudger(settings, is24, FontFamily.Default)
}

// endregion

// region Storybook

@Composable
private fun StorybookCard(settings: AppSettings, is24: Boolean) {
    Canvas(Modifier.size(92.dp)) {
        drawNightcapMoon(Offset(size.width * 0.46f, size.height * 0.62f), size.height * 0.36f)
    }
    Text("Moon sleeps until", fontFamily = FontFamily.Serif, color = MaterialTheme.colorScheme.onSurfaceVariant)
    WakeNudger(settings, is24, FontFamily.Serif)
    Caption(if (settings.tonightIsWeekend) "Weekend morning" else "Weekday morning")
}

// endregion

// region The Dial

@Composable
private fun DialCard(settings: AppSettings, is24: Boolean) {
    val now = System.currentTimeMillis()
    val wake = WakeCalculator.nextWake(now, settings.weekdayWakeMinutes, settings.weekendWakeMinutes)
    val measurer = rememberTextMeasurer()
    val amber = hex(0xF5B83D)
    Box(contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .size(290.dp)
                .semantics { contentDescription = "Wake-up time ${clockLabel(settings.tonightWakeMinutes, is24)}. Drag the sun to change it." }
                .pointerInput(Unit) {
                    trackTouches { p ->
                        val angle = ClockMath.angle((p.x - size.width / 2f).toDouble(), (p.y - size.height / 2f).toDouble())
                        settings.tonightWakeMinutes = ClockMath.clampMorning(ClockMath.minutesForDial24(angle))
                    }
                },
        ) {
            val c = center
            val stroke = 26.dp.toPx()
            val r = size.minDimension / 2 - 49.dp.toPx()
            drawCircle(Color(0xFF292929), radius = r, center = c, style = Stroke(width = stroke))
            val a0 = ClockMath.dial24Angle(nowMinutes()).toFloat()
            var a1 = ClockMath.dial24Angle(settings.tonightWakeMinutes).toFloat()
            if (a1 < a0) a1 += 360f
            drawArc(amber, startAngle = a0 - 90f, sweepAngle = a1 - a0, useCenter = false,
                topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r), style = Stroke(width = stroke, cap = StrokeCap.Round))
            listOf("midnight", "6 am", "noon", "6 pm").forEachIndexed { i, label ->
                val p = polar(c, i * PI / 2, r + (if (i % 2 == 0) 28 else 34).dp.toPx())
                val layout = measurer.measure(label, TextStyle(color = Color(0xFF9A9A9A), fontSize = 11.sp))
                drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
            }
            val moon = polar(c, a0 * PI / 180, r)
            drawCircle(Color.Black, radius = 17.dp.toPx(), center = moon)
            drawCircle(amber, radius = 17.dp.toPx(), center = moon, style = Stroke(width = 3.dp.toPx()))
            fillCrescent(moon, 9.dp.toPx(), amber)
            val sun = polar(c, a1 * PI / 180, r)
            drawCircle(amber, radius = 19.dp.toPx(), center = sun)
            fillSunGlyph(sun, 12.dp.toPx(), Color.Black)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(DurationText.short(wake - now), fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Caption("of night")
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DialTile("Bedtime", clockLabel(nowMinutes(), is24), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        DialTile(if (settings.tonightIsWeekend) "Sun up (weekend)" else "Sun up", clockLabel(settings.tonightWakeMinutes, is24), amber, Modifier.weight(1f))
    }
    Caption("Drag the sun around the ring")
}

@Composable
private fun DialTile(title: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF232427)).padding(12.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

// endregion

// region Sky Journey

@Composable
private fun SkyCard(settings: AppSettings, is24: Boolean) {
    val navy = hex(0x22305E)
    val now = System.currentTimeMillis()
    val wake = WakeCalculator.nextWake(now, settings.weekdayWakeMinutes, settings.weekendWakeMinutes)
    val end = Calendar.getInstance().apply {
        timeInMillis = wake
        set(Calendar.HOUR_OF_DAY, 11); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
    }.timeInMillis
    val span = max(3_600_000L, end - now).toFloat()
    val measurer = rememberTextMeasurer()
    Text("Tonight's sky", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.fillMaxWidth())
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(80.dp)
            .semantics { contentDescription = "Sunrise at ${clockLabel(settings.tonightWakeMinutes, is24)}. Drag the sun to change it." }
            .pointerInput(Unit) {
                trackTouches { p ->
                    val pad = 18.dp.toPx()
                    val frac = ((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                    val cal = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() + (frac * span).toLong() }
                    val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                    settings.tonightWakeMinutes = ClockMath.clampMorning((m / 5f).roundToInt() * 5)
                }
            },
    ) {
        val pad = 18.dp.toPx()
        val tw = size.width - 2 * pad
        val y = 38.dp.toPx()
        fun xFor(t: Long) = pad + tw * ((t - now) / span).coerceIn(0f, 1f)
        val x = xFor(wake)
        val warmX = xFor(wake - SleepSchedule.NIGHT_WARMUP)
        val bar = 8.dp.toPx()
        drawLine(hex(0xDCE2F2), Offset(pad, y), Offset(pad + tw, y), strokeWidth = bar, cap = StrokeCap.Round)
        drawLine(navy, Offset(pad, y), Offset(warmX, y), strokeWidth = bar, cap = StrokeCap.Round)
        drawLine(hex(0xF0A93B), Offset(warmX, y), Offset(x, y), strokeWidth = bar)
        drawCircle(navy, radius = 15.dp.toPx(), center = Offset(pad, y))
        fillCrescent(Offset(pad, y), 8.dp.toPx(), hex(0xFFE08A))
        drawCircle(hex(0xF0A93B), radius = 17.dp.toPx(), center = Offset(x, y))
        fillSunGlyph(Offset(x, y), 10.dp.toPx(), Color.White)
        val small = TextStyle(color = Color(0xFF5D6788), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        drawText(measurer, "now", topLeft = Offset(0f, y + 22.dp.toPx()), style = small)
        val endLayout = measurer.measure("11 AM", small)
        drawText(endLayout, topLeft = Offset(size.width - endLayout.size.width, y + 22.dp.toPx()))
        val wakeLayout = measurer.measure(clockLabel(settings.tonightWakeMinutes, is24), small.copy(color = navy, fontSize = 12.sp))
        drawText(wakeLayout, topLeft = Offset((x - wakeLayout.size.width / 2f).coerceIn(0f, size.width - wakeLayout.size.width), 0f))
    }
    Caption("Drag the sun. The stars start to fade 30 minutes before sunrise.")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(hex(0xEEF1FA)).padding(vertical = 8.dp),
    ) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, d ->
            val weekend = i >= 5
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(d, fontSize = 11.sp, color = Color(0xFF5D6788))
                Text(
                    clockLabel(if (weekend) settings.weekendWakeMinutes else settings.weekdayWakeMinutes, is24).removeSuffix(" AM"),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (weekend) hex(0xB96A0A) else navy, maxLines = 1,
                )
            }
        }
    }
}

// endregion

// region Sleepy Buddy

private val ROUTINE = listOf("Bath", "Pyjamas on", "Brush teeth", "Story")

/** The routine resets each evening (the "evening" runs noon to noon). */
private fun eveningKey(): String {
    val c = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() - 12 * 3_600_000L }
    return "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH) + 1}-${c.get(Calendar.DAY_OF_MONTH)}"
}

@Composable
private fun BuddyCard(settings: AppSettings, is24: Boolean) {
    val purple = hex(0x2A1E5C)
    val mint = hex(0x8FDCC0)
    val today = eveningKey()
    val done = if (settings.routineDay == today) settings.routineDone.split("|").filter { it.isNotEmpty() }.toSet() else emptySet()
    val left = ROUTINE.count { it !in done }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Canvas(Modifier.size(70.dp)) {
            drawPip(Offset(size.width / 2, size.height * 0.6f), size.width * 0.36f, mint, hex(0x6CC4A6), purple, awake = true)
        }
        Text(
            if (left == 0) "All done! Let's go to sleep." else "$left more job${if (left == 1) "" else "s"}, then I'll go to sleep with you!",
            color = purple, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp),
        )
    }
    Text("Bedtime routine", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
    for (step in ROUTINE) {
        val isDone = step in done
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(hex(0x43368A))
                .clickable(role = Role.Checkbox) {
                    val next = if (isDone) done - step else done + step
                    settings.routineDay = today
                    settings.routineDone = ROUTINE.filter { it in next }.joinToString("|")
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Canvas(Modifier.size(26.dp)) {
                if (isDone) {
                    drawCircle(mint)
                    drawLine(purple, Offset(size.width * 0.28f, size.height * 0.52f), Offset(size.width * 0.44f, size.height * 0.68f), 3.dp.toPx(), StrokeCap.Round)
                    drawLine(purple, Offset(size.width * 0.44f, size.height * 0.68f), Offset(size.width * 0.74f, size.height * 0.36f), 3.dp.toPx(), StrokeCap.Round)
                } else {
                    drawCircle(Color(0xFFB9B0E0), style = Stroke(width = 2.dp.toPx()))
                }
            }
            Text(
                step,
                fontWeight = FontWeight.SemiBold,
                color = if (isDone) Color(0xFFB9B0E0) else Color.White,
                textDecoration = if (isDone) TextDecoration.LineThrough else null,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
    Caption("Pip wakes up at ${clockLabel(settings.tonightWakeMinutes, is24)}")
}

// endregion

// region Learn the Clock

@Composable
private fun ClockCard(settings: AppSettings, is24: Boolean) {
    val ink = hex(0x1F3B5A)
    val measurer = rememberTextMeasurer()
    Text("When can we get up?", fontWeight = FontWeight.Bold, fontSize = 20.sp)
    Canvas(
        Modifier
            .size(240.dp)
            .semantics { contentDescription = "Wake-up time ${clockLabel(settings.tonightWakeMinutes, is24)}. Drag the sun sticker to change it." }
            .pointerInput(Unit) {
                trackTouches { p ->
                    val angle = ClockMath.angle((p.x - size.width / 2f).toDouble(), (p.y - size.height / 2f).toDouble())
                    settings.tonightWakeMinutes = ClockMath.clampMorning(ClockMath.morningMinutesForClock12(angle))
                }
            },
    ) {
        val wake = settings.tonightWakeMinutes
        drawClockFace(measurer, center, size.minDimension / 2 - 18.dp.toPx(), ink, hex(0xFFC23D), hex(0xF3A04A),
            bandFrom = wake - 30, sunAt = wake, handsAt = wake, faceFill = Color.White)
    }
    Text(clockLabel(settings.tonightWakeMinutes, is24), fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Caption("Drag the sun sticker to where the little hand points at wake-up.")
}

// endregion
