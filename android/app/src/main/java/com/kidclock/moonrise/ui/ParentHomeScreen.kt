@file:OptIn(ExperimentalMaterial3Api::class)

package com.kidclock.moonrise.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Canvas
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import com.kidclock.moonrise.ScreenshotScene
import com.kidclock.moonrise.core.SoundCatalog
import com.kidclock.moonrise.core.SoundChoice
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kidclock.moonrise.core.BatteryReceipt
import com.kidclock.moonrise.core.DesignStyle
import com.kidclock.moonrise.core.NightColor
import com.kidclock.moonrise.core.NightStage
import com.kidclock.moonrise.core.NightState
import com.kidclock.moonrise.core.WakeSound
import com.kidclock.moonrise.platform.AppSettings
import com.kidclock.moonrise.platform.ChimePlayer
import com.kidclock.moonrise.platform.SessionController
import com.kidclock.moonrise.platform.SoundPlayer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The parent control screen: schedules, nap timer, display options, lock settings and the
 * morning battery receipt.
 */
@Composable
fun ParentHomeScreen(settings: AppSettings, session: SessionController, requestReview: () -> Unit) {
    var showPinningTip by remember { mutableStateOf(false) }
    var editingWeekend by remember { mutableStateOf<Boolean?>(null) }
    val context = LocalContext.current
    val is24 = DateFormat.is24HourFormat(context)

    // Debug screenshot runs only (see ScreenshotScene): open at a section and start a sound.
    val scene = ScreenshotScene.current
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = when (scene) {
            ScreenshotScene.SOUNDS, ScreenshotScene.PICKER -> 4
            ScreenshotScene.DISPLAY -> 6
            else -> 0
        },
    )
    LaunchedEffect(scene) {
        if (scene == ScreenshotScene.RECEIPT) session.receipt = BatteryReceipt(36_900_000L, 2, true)
        if (scene == ScreenshotScene.SOUNDS) {
            val choice = SoundChoice.fromId(settings.sleepSoundId) ?: SoundCatalog.defaultChoice
            SoundPlayer.play(choice, settings.sleepTimerMinutes, settings.sleepVolume)
        }
    }

    // Starts straight away, unless the battery looks too low to reach wake time.
    var pendingStart by remember { mutableStateOf<PendingStart?>(null) }
    fun checkThenStart(duration: Long, begin: () -> Unit) {
        val start = {
            begin()
            SoundPlayer.startForSleepMode(settings)
        }
        val warning = session.startWarning(settings, duration)
        if (warning == null) start() else pendingStart = PendingStart(warning, start)
    }
    val startNight: () -> Unit = {
        checkThenStart(session.nextWake(settings) - System.currentTimeMillis()) { session.startNight(settings) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text(
                "MoonRise",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 8.dp),
            )
        }

        session.receipt?.let { receipt ->
            item {
                ReceiptBanner(receipt)
                LaunchedEffect(session.shouldRequestReview) {
                    if (!session.shouldRequestReview) return@LaunchedEffect
                    session.shouldRequestReview = false
                    delay(1_200)
                    requestReview()
                }
            }
        }

        item {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                SectionTitle("Tonight")
                TonightCard(settings.designStyle, settings, is24, onStart = startNight, onDemo = { session.startDemo() })
                if (settings.designStyle == DesignStyle.CLASSIC) {
                    SectionFooter("The demo shows Moon → Stars → Sunshine so you can explain the rule: stay in bed while the moon is sleeping; when the sun wakes up, you can get up.")
                }
            }
        }

        item {
            Section("Look", footer = settings.designStyle.blurb) {
                LookPicker(settings.designStyle) { settings.designStyle = it }
            }
        }

        item {
            Section("Wake times") {
                ValueRow("Weekdays", clockLabel(settings.weekdayWakeMinutes, is24)) { editingWeekend = false }
                HorizontalDivider()
                ValueRow("Weekends", clockLabel(settings.weekendWakeMinutes, is24)) { editingWeekend = true }
            }
        }

        item {
            Section("Afternoon nap", footer = "Tap a length to start the nap now. The sun comes up when it's over.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    for (minutes in listOf(45, 60, 90, 120)) {
                        OutlinedButton(
                            onClick = { checkThenStart(minutes * 60_000L) { session.startNap(minutes) } },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Start a $minutes minute nap" },
                            contentPadding = PaddingValues(4.dp),
                        ) { Text(napLabel(minutes), maxLines = 1) }
                    }
                }
            }
        }

        item { SleepSoundsSection(settings) }

        item {
            Section("Display") {
                SwitchRow("Show small clock digits (big kids)", settings.showDigits) { settings.showDigits = it }
                SwitchRow("Countdown stars", settings.starsEnabled) { settings.starsEnabled = it }
                if (settings.starsEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Stars: ${settings.starCount}", Modifier.weight(1f))
                        Nudge("−", "Fewer stars") { if (settings.starCount > 5) settings.starCount -= 1 }
                        Spacer(Modifier.size(12.dp))
                        Nudge("+", "More stars") { if (settings.starCount < 12) settings.starCount += 1 }
                    }
                }
                Text("Night colour")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    NightColor.entries.forEachIndexed { i, c ->
                        SegmentedButton(
                            selected = settings.nightColor == c,
                            onClick = { settings.nightColor = c },
                            shape = SegmentedButtonDefaults.itemShape(i, NightColor.entries.size),
                            colors = SegmentedButtonDefaults.colors(inactiveContainerColor = Color.Transparent),
                        ) { Text(c.label) }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Moon brightness", Modifier.weight(1f))
                    Text("${(settings.strokeOpacity * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SwitchRow(
                    "Livelier pictures while charging",
                    settings.livelyWhenCharging,
                    detail = "Glowing, gently moving scenes. On battery the screen stays simple, to last the night.",
                ) { settings.livelyWhenCharging = it }
                Slider(value = settings.strokeOpacity, onValueChange = { settings.strokeOpacity = it }, valueRange = 0.01f..1f)
                val previewNow = System.currentTimeMillis()
                StyledSky(
                    style = settings.designStyle,
                    input = SceneInput(
                        state = NightState(NightStage.DEEP_NIGHT, 0.7, 0.0, 0.0),
                        progress = 0.3,
                        now = previewNow,
                        wake = previewNow + 8 * 3_600_000L,
                        warmupStart = previewNow + 15 * 1_800_000L,
                        nightColor = settings.nightColor,
                        dim = settings.strokeOpacity,
                        starsEnabled = settings.starsEnabled,
                        starCount = settings.starCount,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }
        }

        item {
            Section("Wake sound") {
                Column {
                    for (s in WakeSound.entries) {
                        RadioRow(s.label, settings.wakeSound == s) { settings.wakeSound = s }
                    }
                }
                if (settings.wakeSound != WakeSound.SILENT) {
                    TextButton(onClick = { ChimePlayer.play(settings.wakeSound) }) { Text("Preview sound") }
                }
            }
        }

        item {
            Section("Child-proof lock", footer = "In Sleep Mode every tap is ignored. To exit, hold the small padlock in the bottom corner for 3 seconds.") {
                SwitchRow("Also ask for a parent PIN", settings.pinEnabled) { settings.pinEnabled = it }
                if (settings.pinEnabled) {
                    var draft by remember { mutableStateOf(settings.pin) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { v ->
                            draft = v.filter(Char::isDigit).take(4)
                            if (draft.length == 4) settings.pin = draft
                        },
                        label = { Text("4-digit PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (settings.pin.length != 4) {
                        Text("Enter 4 digits to turn the PIN on.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                SwitchRow("Pin MoonRise to the screen in Sleep Mode", settings.pinScreen) { settings.pinScreen = it }
                TextButton(onClick = { showPinningTip = true }) { Text("Stop kids leaving the app (screen pinning)") }
            }
        }

        item {
            Text(
                "100% offline. No internet, location, accounts or analytics. Settings stay on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
    }

    editingWeekend?.let { weekend ->
        WakeTimeDialog(
            title = if (weekend) "Weekend wake time" else "Weekday wake time",
            minutes = if (weekend) settings.weekendWakeMinutes else settings.weekdayWakeMinutes,
            is24 = is24,
            onDismiss = { editingWeekend = null },
            onConfirm = { m ->
                if (weekend) settings.weekendWakeMinutes = m else settings.weekdayWakeMinutes = m
                editingWeekend = null
            },
        )
    }

    pendingStart?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingStart = null },
            title = { Text("Will it last until the sun?") },
            text = { Text(pending.warning) },
            confirmButton = { TextButton(onClick = { pendingStart = null; pending.start() }) { Text("Start anyway") } },
            dismissButton = { TextButton(onClick = { pendingStart = null }) { Text("Not yet") } },
        )
    }

    if (showPinningTip) ScreenPinningTip(onDismiss = { showPinningTip = false })
}

/** A night or nap waiting for the parent to read a battery warning. */
private class PendingStart(val warning: String, val start: () -> Unit)

@Composable
internal fun Section(title: String, footer: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        SectionTitle(title)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
        if (footer != null) {
            SectionFooter(footer)
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun SectionFooter(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp),
    )
}

private fun napLabel(minutes: Int) = when (minutes) {
    60 -> "1 hr"
    90 -> "1½ hr"
    120 -> "2 hr"
    else -> "$minutes min"
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, onValueChange = onChange, role = Role.Switch),
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun RadioRow(label: String, selected: Boolean, detail: String? = null, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(label)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
    ) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Text(value, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun WakeTimeDialog(title: String, minutes: Int, is24: Boolean, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = is24)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "Sleep Cycle: 10h 15m • Battery used: 12%" */
@Composable
private fun ReceiptBanner(receipt: BatteryReceipt) {
    Card(
        Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            PowerIcon(battery = receipt.wasUnpluggedOnly)
            Column(Modifier.padding(start = 12.dp)) {
                Text("Good morning", fontWeight = FontWeight.SemiBold)
                Text(receipt.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A battery (ran unplugged) or a bolt (was charging) for the morning receipt. */
@Composable
private fun PowerIcon(battery: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(28.dp)) {
        val w = size.width
        if (battery) {
            drawRoundRect(color, Offset(w * 0.04f, w * 0.27f), Size(w * 0.82f, w * 0.46f), CornerRadius(w * 0.13f), style = Stroke(w * 0.07f))
            drawRoundRect(color, Offset(w * 0.13f, w * 0.36f), Size(w * 0.64f, w * 0.28f), CornerRadius(w * 0.05f))
            drawLine(color, Offset(w * 0.95f, w * 0.43f), Offset(w * 0.95f, w * 0.57f), w * 0.07f, StrokeCap.Round)
        } else {
            val bolt = Path().apply {
                moveTo(w * 0.58f, w * 0.06f); lineTo(w * 0.2f, w * 0.56f); lineTo(w * 0.46f, w * 0.56f)
                lineTo(w * 0.42f, w * 0.94f); lineTo(w * 0.8f, w * 0.42f); lineTo(w * 0.54f, w * 0.42f); close()
            }
            drawPath(bolt, color)
        }
    }
}
