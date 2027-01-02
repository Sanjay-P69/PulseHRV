package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.ui.common.AppIcons

/** The longer reports, offered under the PDF button when History shows Sleep or Exercise. */
internal enum class LongReport(val label: String) {
    SLEEP_30("Last 30 nights"), SLEEP_60("Last 60 nights"), EXERCISE("Exercise, last 5 weeks")
}

/** One tap makes the report where there is only one; otherwise a short list names them. */
@Composable
internal fun HistoryPdfButton(kind: HistoryKind, view: HistoryView, has: Boolean, onPdf: () -> Unit, onLong: (LongReport) -> Unit) {
    val long = when (kind) {
        HistoryKind.SLEEP -> listOf(LongReport.SLEEP_30, LongReport.SLEEP_60)
        HistoryKind.EXERCISE -> listOf(LongReport.EXERCISE)
        else -> emptyList()
    }
    val night = kind == HistoryKind.SLEEP && view == HistoryView.DAY && has
    if (long.isEmpty() && !kind.showsHrv) return
    var open by remember { mutableStateOf(false) }
    val enabled = long.isNotEmpty() || has
    Box {
        IconButton(onClick = { if (long.isEmpty()) onPdf() else open = true }, enabled = enabled, modifier = Modifier.size(48.dp)) {
            Icon(AppIcons.pdf, "PDF report", tint = if (enabled) HealthColors.teal else HealthColors.subtitleColor, modifier = Modifier.size(24.dp))
        }
        DropdownMenu(open, { open = false }) {
            if (night) DropdownMenuItem(text = { Text("This night", fontSize = TypeScale.body) }, onClick = { open = false; onPdf() })
            long.forEach { r -> DropdownMenuItem(text = { Text(r.label, fontSize = TypeScale.body) }, onClick = { open = false; onLong(r) }) }
        }
    }
}
