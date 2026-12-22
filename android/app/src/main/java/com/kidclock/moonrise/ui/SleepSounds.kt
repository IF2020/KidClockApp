@file:OptIn(ExperimentalMaterial3Api::class)

package com.kidclock.moonrise.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import com.kidclock.moonrise.ScreenshotScene
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kidclock.moonrise.core.NoiseKind
import com.kidclock.moonrise.core.SleepTimer
import com.kidclock.moonrise.core.SoundCatalog
import com.kidclock.moonrise.core.SoundChoice
import com.kidclock.moonrise.platform.AppSettings
import com.kidclock.moonrise.platform.SoundPlayer
import kotlinx.coroutines.launch

/** The "Sleep sounds" section on the parent screen: choose a sound, play/stop, sleep timer, volume. */
@Composable
fun SleepSoundsSection(settings: AppSettings) {
    var picking by remember { mutableStateOf(ScreenshotScene.current == ScreenshotScene.PICKER) }
    val choice = SoundChoice.fromId(settings.sleepSoundId) ?: SoundCatalog.defaultChoice
    val player = SoundPlayer

    Section(
        "Sleep sounds",
        footer = "Plays on a loop and turns itself off when the sleep timer ends, fading out over the last 30 seconds. " +
            "The lullabies are public-domain classical pieces and the noises are made on this device.",
    ) {
        ValueRow("Sound", choice.title) { picking = true }
        HorizontalDivider()

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Button(onClick = {
                if (player.isPlaying) player.stop()
                else player.play(choice, settings.sleepTimerMinutes, settings.sleepVolume)
            }) { Text(if (player.isPlaying) "Stop" else "Play") }
            Text(
                when {
                    player.isLoading -> ""
                    !player.isPlaying -> ""
                    player.timer == null -> "Playing"
                    else -> "Stops in ${SleepTimer.countdown(player.remainingMs)}"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 16.dp),
            )
            if (player.isLoading) CircularProgressIndicator(Modifier.padding(4.dp), strokeWidth = 2.dp)
        }

        Text("Sleep timer (minutes)")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SleepTimer.OPTIONS.forEachIndexed { i, minutes ->
                SegmentedButton(
                    selected = settings.sleepTimerMinutes == minutes,
                    onClick = {
                        settings.sleepTimerMinutes = minutes
                        player.setTimer(minutes)
                    },
                    shape = SegmentedButtonDefaults.itemShape(i, SleepTimer.OPTIONS.size),
                    icon = {},
                    colors = SegmentedButtonDefaults.colors(inactiveContainerColor = Color.Transparent),
                ) { Text(if (minutes == 0) "Off" else "$minutes", fontSize = 13.sp, maxLines = 1) }
            }
        }

        Text("Volume")
        Slider(
            value = settings.sleepVolume,
            onValueChange = {
                settings.sleepVolume = it
                player.setVolume(it)
            },
            valueRange = 0.05f..1f,
        )

        SwitchRow("Play when Sleep Mode starts", settings.soundWithSleepMode) { settings.soundWithSleepMode = it }

        player.errorMessage?.let { Text(it, color = Color(0xFFFFA040), style = MaterialTheme.typography.bodySmall) }
    }

    if (picking) SoundPickerDialog(settings, onDismiss = { picking = false })
}

/** Lists the bundled lullabies, generated noises and the parent's own imported files. */
@Composable
private fun SoundPickerDialog(settings: AppSettings, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val player = SoundPlayer

    fun select(choice: SoundChoice) {
        settings.sleepSoundId = choice.id
        player.switchTo(choice)
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch { player.importFiles(uris)?.let { select(SoundChoice.File(it)) } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sound") },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item { Header("Lullabies") }
                items(SoundCatalog.lullabies) { l ->
                    val c = SoundChoice.LullabyChoice(l.id)
                    RadioRow(l.title, settings.sleepSoundId == c.id, detail = l.composer) { select(c) }
                }
                item { Header("Soothing sounds") }
                items(NoiseKind.entries) { k ->
                    val c = SoundChoice.Noise(k)
                    RadioRow(k.label, settings.sleepSoundId == c.id) { select(c) }
                }
                item { Header("My sounds") }
                items(player.importedFiles) { name ->
                    val c = SoundChoice.File(name)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            RadioRow(c.title, settings.sleepSoundId == c.id) { select(c) }
                        }
                        TextButton(onClick = {
                            if (settings.sleepSoundId == c.id) settings.sleepSoundId = SoundCatalog.defaultChoice.id
                            player.deleteImported(name)
                        }) { Text("Remove") }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { importer.launch(arrayOf("audio/*", "application/x-midi")) },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    ) { Text("Import audio file…") }
                    Text(
                        "MP3, M4A, AAC, WAV, OGG, FLAC or MIDI. A copy is kept inside MoonRise on this device only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(
                        "Lullabies: Brahms, Mozart, Bach and Pachelbel (all public domain) and the traditional Greensleeves, " +
                            "arranged for MoonRise and released under CC0. Noises are generated by the app. Nothing is downloaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}
