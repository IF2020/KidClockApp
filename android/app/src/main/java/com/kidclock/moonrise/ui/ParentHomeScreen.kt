@file:OptIn(ExperimentalMaterial3Api::class)

package com.kidclock.moonrise.ui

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
import androidx.compose.material3.Button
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
import com.kidclock.moonrise.core.WakeCalculator
import com.kidclock.moonrise.core.WakeSound
import com.kidclock.moonrise.platform.AppSettings
import com.kidclock.moonrise.platform.ChimePlayer
import com.kidclock.moonrise.platform.SessionController
import com.kidclock.moonrise.platform.SoundPlayer
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val Gold = Color(0xFFFFB800)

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
        if (scene == ScreenshotScene.SOUNDS) {
            val choice = SoundChoice.fromId(settings.sleepSoundId) ?: SoundCatalog.defaultChoice
            SoundPlayer.play(choice, settings.sleepTimerMinutes, settings.sleepVolume)
        }
    }

    val startNight: () -> Unit = {
        session.startNight(settings)
        SoundPlayer.startForSleepMode(settings)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
            if (settings.designStyle == DesignStyle.CLASSIC) {
                Section("Tonight", footer = "The demo shows Moon → Stars → Sunshine so you can explain the rule: stay in bed while the moon is sleeping; when the sun wakes up, you can get up.") {
                    Button(
                        onClick = startNight,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text("Start Sleep Mode", style = MaterialTheme.typography.titleMedium)
                            Text(nextWakeText(settings, is24), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedButton(onClick = { session.startDemo() }, modifier = Modifier.fillMaxWidth()) {
                        Text("10-Second Bedtime Demo")
                    }
                }
            } else {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    Text(
                        "TONIGHT",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                    )
                    TonightCard(settings.designStyle, settings, is24, onStart = startNight, onDemo = { session.startDemo() })
                }
            }
        }

        item {
            Section("Look", footer = settings.designStyle.blurb) {
                for (style in DesignStyle.entries) {
                    RadioRow(style.label, settings.designStyle == style) { settings.designStyle = style }
                }
            }
        }

        item {
            Section("Wake times") {
                ValueRow("Weekdays", timeText(settings.weekdayWakeMinutes, is24)) { editingWeekend = false }
                HorizontalDivider()
                ValueRow("Weekends", timeText(settings.weekendWakeMinutes, is24)) { editingWeekend = true }
            }
        }

        item {
            Section("Afternoon nap") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    for (minutes in listOf(45, 60, 90, 120)) {
                        OutlinedButton(
                            onClick = {
                                session.startNap(minutes)
                                SoundPlayer.startForSleepMode(settings)
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(4.dp),
                        ) { Text(if (minutes % 60 == 0) "${minutes / 60}h" else "${minutes}m") }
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
                        OutlinedButton(onClick = { if (settings.starCount > 5) settings.starCount -= 1 }) { Text("−") }
                        Spacer(Modifier.size(8.dp))
                        OutlinedButton(onClick = { if (settings.starCount < 12) settings.starCount += 1 }) { Text("+") }
                    }
                }
                Text("Night colour")
                for (c in NightColor.entries) {
                    RadioRow(c.label, settings.nightColor == c) { settings.nightColor = c }
                }
                Text("Moon brightness: ${(settings.strokeOpacity * 100).roundToInt()}%")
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
                for (s in WakeSound.entries) {
                    RadioRow(s.label, settings.wakeSound == s) { settings.wakeSound = s }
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

    if (showPinningTip) ScreenPinningTip(onDismiss = { showPinningTip = false })
}

@Composable
internal fun Section(title: String, footer: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
        if (footer != null) {
            Text(
                footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp, end = 4.dp),
            )
        }
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 12.dp))
    }
}

@Composable
internal fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Text(label, Modifier.weight(1f))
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

/** "Sleep Cycle: 10h 15m • Battery used: 2% (Eco-OLED)" */
@Composable
private fun ReceiptBanner(receipt: BatteryReceipt) {
    Card(
        Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (receipt.wasUnpluggedOnly) "🔋" else "⚡", color = Gold)
            Column(Modifier.padding(start = 12.dp)) {
                Text("Good morning", fontWeight = FontWeight.SemiBold)
                Text(receipt.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun timeText(minutes: Int, is24: Boolean): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (is24) String.format(Locale.getDefault(), "%02d:%02d", h, m)
    else String.format(Locale.getDefault(), "%d:%02d %s", if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")
}

private fun nextWakeText(settings: AppSettings, is24: Boolean): String {
    val wake = WakeCalculator.nextWake(System.currentTimeMillis(), settings.weekdayWakeMinutes, settings.weekendWakeMinutes)
    val pattern = if (is24) "EEEE HH:mm" else "EEEE h:mm a"
    return "Sun rises " + SimpleDateFormat(pattern, Locale.getDefault()).format(Date(wake))
}
