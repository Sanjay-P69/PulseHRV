package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsehrv.app.mobile.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One reading in full, with its PDF and Delete. Opened from Today's list and from the cards in History. */
@Composable
fun ReadingDetailDialog(
    s: MeasurementSession, baseline: ReadingInsights.Baseline,
    onExportPdf: () -> Unit, onDelete: () -> Unit, onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
            val state = ReadingInsights.state(s, baseline)
            Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClose, contentPadding = PaddingValues(0.dp)) { Text("Close", color = HealthColors.teal, fontSize = TypeScale.body) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onExportPdf) { Text("PDF", color = HealthColors.teal, fontSize = TypeScale.body) }
                    TextButton(onClick = onDelete) { Text("Delete", color = HealthColors.strained, fontSize = TypeScale.body) }
                }
                Text("${SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()).format(Date(s.timestamp))} · ${s.getTriggerLabel()}", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                Text(if (s.isLowQuality) "Not clear" else state.title, color = toneColor(state.tone), fontSize = TypeScale.display, fontWeight = FontWeight.SemiBold)
                Text(ReadingInsights.placeText(s, baseline), color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                ReadingWriteUp(s, baseline)
                HorizontalDivider(color = HealthColors.divider)
                ReadingExtras(s)
            }
        }
    }
}
