package com.pulsehrv.app.mobile

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.*

private fun stateColor(s: MeasurementSession, b: ReadingInsights.Baseline): Color = when (ReadingInsights.state(s, b).tone) {
    ReadingInsights.Tone.GOOD -> HealthColors.optimal
    ReadingInsights.Tone.MID -> HealthColors.moderate
    ReadingInsights.Tone.LOW -> HealthColors.strained
}

/**
 * Day's readings as a stack: the selected reading is shown in full, the next readings sit
 * behind it as a layered stack showing only their top edge. Tap the stack to bring the front
 * reading forward; "Show all" fans the stack out into a plain list.
 * With [selectMode], every reading shows a checkbox and the list is always fanned out.
 */
@Composable
fun StackedReadings(
    readings: List<MeasurementSession>,
    onExportPdf: (MeasurementSession) -> Unit,
    onDelete: (MeasurementSession) -> Unit,
    selectMode: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    onToggleSelect: (MeasurementSession) -> Unit = {}
) {
    if (readings.isEmpty()) return
    val b = rememberBaseline()
    var featuredId by remember { mutableStateOf<String?>(null) }
    var fanned by remember { mutableStateOf(false) }
    val featured = readings.firstOrNull { it.id == featuredId } ?: readings.first()
    val rest = readings.filter { it.id != featured.id }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (fanned || selectMode) {
            readings.forEach { s ->
                ReadingSurface(s, onExportPdf, onDelete, selectMode, s.id in selectedIds, onToggleSelect)
            }
            if (!selectMode && readings.size > 1) {
                TextButton(onClick = { fanned = false }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Stack readings", color = HealthColors.teal, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            ReadingSurface(featured, onExportPdf, onDelete, false, false, onToggleSelect)
            if (rest.isNotEmpty()) {
                val shown = rest.take(4)
                val strip = 14.dp
                // Back cards first (narrow, top), front card last (full width, bottom, on top).
                Box(
                    Modifier.fillMaxWidth().height(56.dp + strip * (shown.size - 1))
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { featuredId = shown.first().id }
                ) {
                    shown.reversed().forEachIndexed { i, s ->
                        val depth = shown.size - 1 - i // 0 = front
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = HealthColors.cardBackground,
                            border = BorderStroke(1.dp, stateColor(s, b).copy(alpha = 0.55f)),
                            modifier = Modifier
                                .padding(top = strip * i, start = 10.dp * depth, end = 10.dp * depth)
                                .fillMaxWidth().height(56.dp).zIndex(i.toFloat())
                        ) {
                            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(timeFmt.format(Date(s.timestamp)), color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("  ·  ${s.getTriggerLabel()}", color = HealthColors.subtitleColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(ReadingInsights.state(s, b).title, color = stateColor(s, b), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tap the stack for the next reading", color = HealthColors.captionColor, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { fanned = true }) {
                        Text("Show all ${readings.size}", color = HealthColors.teal, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingSurface(
    s: MeasurementSession,
    onExportPdf: (MeasurementSession) -> Unit,
    onDelete: (MeasurementSession) -> Unit,
    selectMode: Boolean,
    selected: Boolean,
    onToggleSelect: (MeasurementSession) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) HealthColors.teal else HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth().then(if (selectMode) Modifier.clickable { onToggleSelect(s) } else Modifier)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (selectMode) {
                Checkbox(
                    checked = selected, onCheckedChange = { onToggleSelect(s) },
                    colors = CheckboxDefaults.colors(checkedColor = HealthColors.teal),
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp)
                )
            }
            Box(Modifier.weight(1f)) {
                StoryReadingCardContent(session = s, onExportPdf = { onExportPdf(s) }, onDelete = { onDelete(s) })
            }
        }
    }
}
