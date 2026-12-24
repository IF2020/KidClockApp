package com.kidclock.moonrise.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kidclock.moonrise.core.DesignStyle
import com.kidclock.moonrise.core.NightColor
import com.kidclock.moonrise.core.NightStage
import com.kidclock.moonrise.core.NightState
import java.util.Calendar

/** A still at eight minutes past ten at night, shared by every thumbnail so each is drawn only once. */
private val thumbnailInput: SceneInput by lazy {
    val now = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 22); set(Calendar.MINUTE, 8) }.timeInMillis
    SceneInput(
        state = NightState(NightStage.DEEP_NIGHT, 0.7, 0.35, 0.0),
        progress = 0.3,
        now = now,
        wake = now + 532 * 60_000L,
        warmupStart = now + 502 * 60_000L,
        nightColor = NightColor.AMBER,
        dim = 1f,
        starsEnabled = true,
        starCount = 8,
    )
}

/** Every look as a small picture of its night screen, so parents choose by eye rather than by name. */
@Composable
fun LookPicker(selection: DesignStyle, onSelect: (DesignStyle) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 520.dp) 6 else 3
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            for (row in DesignStyle.entries.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (style in row) LookTile(style, style == selection, Modifier.weight(1f)) { onSelect(style) }
                }
            }
        }
    }
}

@Composable
private fun LookTile(style: DesignStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            StyledSky(
                style,
                thumbnailInput,
                Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(shape)
                    .clearAndSetSemantics {},
            )
            Box(
                Modifier
                    .matchParentSize()
                    .border(if (selected) 3.dp else 1.dp, if (selected) colors.primary else colors.outline.copy(alpha = 0.5f), shape),
            )
            if (selected) {
                Canvas(Modifier.align(Alignment.TopEnd).padding(7.dp).size(22.dp)) {
                    drawCircle(colors.primary)
                    val w = 2.5.dp.toPx()
                    val corner = Offset(size.width * 0.44f, size.height * 0.68f)
                    drawLine(colors.onPrimary, Offset(size.width * 0.28f, size.height * 0.52f), corner, w, StrokeCap.Round)
                    drawLine(colors.onPrimary, corner, Offset(size.width * 0.74f, size.height * 0.36f), w, StrokeCap.Round)
                }
            }
        }
        Text(
            style.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
        )
    }
}
