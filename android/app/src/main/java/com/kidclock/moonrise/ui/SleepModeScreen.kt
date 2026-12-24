package com.kidclock.moonrise.ui

import androidx.compose.foundation.layout.widthIn
import android.app.Activity
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import com.kidclock.moonrise.core.Ambient
import com.kidclock.moonrise.core.BurnInShift
import com.kidclock.moonrise.core.NightStage
import com.kidclock.moonrise.core.SessionKind
import com.kidclock.moonrise.core.SkyPalette
import com.kidclock.moonrise.core.SleepSchedule
import com.kidclock.moonrise.core.SleepTimeline
import com.kidclock.moonrise.core.progress
import com.kidclock.moonrise.platform.AppSettings
import com.kidclock.moonrise.platform.ChimePlayer
import com.kidclock.moonrise.platform.SoundPlayer
import com.kidclock.moonrise.platform.ScreenControl
import com.kidclock.moonrise.platform.SessionController
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/** The child-facing screen. Every touch is swallowed except a 3-second hold on the corner padlock. */
@Composable
fun SleepModeScreen(schedule: SleepSchedule, settings: AppSettings, session: SessionController) {
    val activity = LocalContext.current as Activity
    val isDemo = schedule.kind == SessionKind.DEMO
    var showPin by remember { mutableStateOf(false) }
    var playedWake by remember(schedule) { mutableStateOf(false) }

    // Window effects: 1% brightness, no timeout, hidden bars, optional pinning.
    DisposableEffect(schedule) {
        ScreenControl.enterSleepMode(activity, dimHardware = !isDemo, pinScreen = !isDemo && settings.pinScreen)
        onDispose { ScreenControl.exitSleepMode(activity) }
    }
    // Toddlers can't back out of the app.
    BackHandler(enabled = true) {}

    // Restart the redraw loop whenever the app comes back to the foreground, since a delay
    // doesn't count time the device spent with its screen off.
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumeTick++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // The overnight redraw schedule: a frame every 5 minutes (1 minute with corner digits),
    // 30 fps only during the 20-second sunrise at wake. Nothing at all is drawn in between.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val coarse = if (settings.showDigits || settings.designStyle.needsMinuteRedraws) 60_000L else 300_000L
    LaunchedEffect(schedule, coarse, resumeTick) {
        now = System.currentTimeMillis()
        while (true) {
            val next = SleepTimeline.nextRedraw(now, schedule, coarse)
            delay(max(1L, next - System.currentTimeMillis()))
            now = System.currentTimeMillis()
        }
    }

    // While charging, the lively screens move gently. The clock is read only while drawing, so each
    // frame repaints the picture without rebuilding the screen, and it stops when the app is hidden.
    val lively = session.isCharging && settings.livelyWhenCharging
    val still = remember { Settings.Global.getFloat(activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    var seconds by remember(schedule) { mutableDoubleStateOf(3.0) }
    if (lively && !still) {
        LaunchedEffect(schedule, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    seconds = (System.currentTimeMillis() - schedule.start) / 1000.0
                    delay(Ambient.FRAME_INTERVAL)
                }
            }
        }
    }

    val state = schedule.state(now)
    val (sx, sy) = BurnInShift.offset(now)
    val keepAwake = schedule.keepsScreenOn(now)
    LaunchedEffect(schedule, keepAwake) { ScreenControl.setKeepAwake(activity, keepAwake) }
    val brightMorning = settings.designStyle.brightMorning

    val sunUp = state.stage == NightStage.OK_TO_WAKE
    LaunchedEffect(schedule, sunUp, lively) {
        if (!isDemo) ScreenControl.setLevel(activity, morning = sunUp, lively = lively)
    }

    LaunchedEffect(state.stage) {
        if (state.stage != NightStage.OK_TO_WAKE || playedWake) return@LaunchedEffect
        playedWake = true
        if (isDemo) return@LaunchedEffect
        // The sun is up: any lullaby or noise still playing gives way to the wake sound.
        SoundPlayer.stop()
        // Only chime if we reached wake time recently (not when relaunched hours later).
        if (System.currentTimeMillis() - schedule.wake < 10 * 60_000L) ChimePlayer.play(settings.wakeSound)
    }

    if (isDemo) {
        // The demo ends by itself a few seconds after the sun appears.
        LaunchedEffect(schedule) {
            delay(schedule.duration + schedule.morph + 4_200)
            session.finishDemoIfNeeded()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            // Swallow every tap and swipe so toddlers can't change anything.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final).consume()
                }
            },
    ) {
        StyledSky(
            style = settings.designStyle,
            input = SceneInput(
                state = state,
                progress = schedule.progress(now),
                now = now,
                wake = schedule.wake,
                warmupStart = schedule.warmupStart,
                nightColor = settings.nightColor,
                dim = if (isDemo) max(settings.strokeOpacity, 0.8f) else settings.strokeOpacity,
                starsEnabled = settings.starsEnabled,
                starCount = settings.starCount,
                burnInX = sx.dp,
                burnInY = sy.dp,
                time = if (lively) ({ seconds }) else null,
            ),
            modifier = Modifier.fillMaxSize(),
        )

        if (settings.showDigits && !isDemo) {
            val is24 = DateFormat.is24HourFormat(activity)
            val text = SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now))
            Text(
                text,
                color = when {
                    !lively -> rgbColor(SkyPalette.strokeRgb(state, settings.nightColor), max(0.25f, settings.strokeOpacity))
                    state.morph > 0.5 -> hex(0x2B2540)
                    else -> rgbColor(LivelyPalette.ink(settings.nightColor), max(0.25f, settings.strokeOpacity))
                },
                fontSize = 18.sp,
                fontWeight = FontWeight.Light,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(sx.dp, sy.dp)
                    .padding(28.dp),
            )
        }

        if (isDemo) {
            Text(
                when (state.stage) {
                    NightStage.DEEP_NIGHT -> "The moon is sleeping. Stay in bed while the stars go out."
                    NightStage.WARMUP -> "The moon is getting warm. Morning is coming. Stay in bed quietly."
                    NightStage.OK_TO_WAKE -> "The sun is awake! Now you can come and get Mummy and Daddy."
                },
                // The bright morning sky needs dark words.
                color = if (brightMorning && state.morph > 0.5) hex(0x2B2540) else Color(0xFF9E9E9E),
                fontSize = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp, start = 24.dp, end = 24.dp)
                    .widthIn(max = 520.dp),
            )
        }

        PadlockHoldButton(
            onUnlock = {
                if (settings.pinEnabled && settings.pin.length == 4) showPin = true
                else session.stop(settings)
            },
            // Barely there at night; easy to find once the sun is up.
            // Near-black already stands out on the bright mornings.
            idleColor = when {
                lively -> if (sunUp) Color(0xFF333333) else Color(0xFF595959)
                sunUp && !brightMorning -> Color(0xFF737373)
                else -> Color(0xFF1F1F1F)
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp),
        )

        if (showPin) {
            PinPad(
                expected = settings.pin,
                onSuccess = { showPin = false; session.stop(settings) },
                onCancel = { showPin = false },
            )
        }
    }
}
