package com.kidclock.moonrise.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A dim padlock that unlocks only after being held for 3 full seconds. A thin ring fills while
 * it's held so the parent knows to keep pressing.
 */
@Composable
fun PadlockHoldButton(onUnlock: () -> Unit, modifier: Modifier = Modifier, idleColor: Color = Color(0xFF1F1F1F)) {
    val unlock by rememberUpdatedState(onUnlock)
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var pressing by remember { mutableStateOf(false) }

    Box(
        modifier
            .size(64.dp)
            .semantics { contentDescription = "Parent unlock. Hold for three seconds." }
            .pointerInput(Unit) {
                val slop = 30.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pressing = true
                    val job = scope.launch {
                        progress.animateTo(1f, tween(HOLD_MILLIS, easing = LinearEasing))
                        unlock()
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || (change.position - down.position).getDistance() > slop) break
                    }
                    pressing = false
                    job.cancel()
                    scope.launch { progress.animateTo(0f, tween(200)) }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(40.dp)) {
            val ring = Color(0xFF595959)
            drawArc(ring, -90f, 360f * progress.value, false, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
            // Padlock: a small rounded body and a shackle arc.
            val lock = if (pressing) Color(0xFF666666) else idleColor
            val w = size.width
            val bodyW = w * 0.34f
            val bodyH = w * 0.26f
            val left = (w - bodyW) / 2
            val top = w * 0.48f
            val stroke = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round)
            drawRoundRect(lock, Offset(left, top), Size(bodyW, bodyH), CornerRadius(2.dp.toPx()), style = stroke)
            val sh = bodyW * 0.62f
            drawArc(lock, 180f, 180f, false, Offset((w - sh) / 2, top - sh * 0.62f), Size(sh, sh), style = stroke)
            drawLine(lock, Offset((w - sh) / 2, top - sh * 0.12f), Offset((w - sh) / 2, top), stroke.width)
            drawLine(lock, Offset((w + sh) / 2, top - sh * 0.12f), Offset((w + sh) / 2, top), stroke.width)
        }
    }
}

private const val HOLD_MILLIS = 3_000

/** Optional 4-digit parent PIN asked for after the 3-second hold. */
@Composable
fun PinPad(expected: String, onSuccess: () -> Unit, onCancel: () -> Unit) {
    var entered by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val cancel by rememberUpdatedState(onCancel)

    LaunchedEffect(Unit) {
        // Close by itself if left open, so the screen returns to pure black.
        delay(30_000)
        cancel()
    }

    fun press(key: String) {
        wrong = false
        if (key == "⌫") {
            entered = entered.dropLast(1)
            return
        }
        if (entered.length >= 4) return
        entered += key
        if (entered.length == 4) {
            if (entered == expected) onSuccess() else {
                wrong = true
                entered = ""
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f))
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(
                if (wrong) "Wrong PIN, try again" else "Parent PIN",
                color = Color(if (wrong) 0xFF999999 else 0xFF737373),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .size(14.dp)
                            .border(1.dp, Color(0xFF666666), CircleShape)
                            .background(if (i < entered.length) Color(0xFF666666) else Color.Transparent, CircleShape),
                    )
                }
            }
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫"))
            for (row in rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    for (key in row) {
                        if (key.isEmpty()) {
                            Spacer(Modifier.size(72.dp))
                        } else {
                            Box(
                                Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, Color(0xFF333333), CircleShape)
                                    .clickable(role = Role.Button) { press(key) }
                                    .semantics { if (key == "⌫") contentDescription = "Delete" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(key, color = Color(0xFF808080), fontSize = 28.sp, fontWeight = FontWeight.Light)
                            }
                        }
                    }
                }
            }
            Text(
                "Cancel",
                color = Color(0xFF8C8C8C),
                fontSize = 16.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onCancel() }
                    .padding(horizontal = 32.dp, vertical = 14.dp),
            )
        }
    }
}
