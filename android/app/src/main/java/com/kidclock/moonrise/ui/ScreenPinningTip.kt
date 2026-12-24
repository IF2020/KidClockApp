package com.kidclock.moonrise.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One-tap helper explaining how to stop a toddler pressing Home or swiping out of the app. */
@Composable
fun ScreenPinningTip(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Screen pinning") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Set up once")
                Step(1, "Open Settings → Security (or Security & privacy → More security settings) → App pinning.")
                Step(2, "Turn App pinning on. Also turn on \"Ask for PIN before unpinning\" if you see it.")
                Step(3, "In MoonRise, turn on \"Pin MoonRise to the screen in Sleep Mode\".")
                Heading("Every bedtime")
                Step(1, "Tap Start Sleep Mode.")
                Step(2, "Android asks to pin the app. Tap Got it / Pin.")
                Heading("If the phone isn't plugged in")
                Step(1, "Turn on Airplane mode if you don't need calls. It saves battery and keeps notifications away.")
                Heading("In the morning")
                Step(1, "Hold the padlock for 3 seconds. MoonRise unpins itself and shows the battery receipt.")
                Text(
                    "Tip: pinning also stops little fingers pulling down the brightness or notification shade.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Step(n: Int, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(22.dp).background(Color(0x40FF9500), CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
