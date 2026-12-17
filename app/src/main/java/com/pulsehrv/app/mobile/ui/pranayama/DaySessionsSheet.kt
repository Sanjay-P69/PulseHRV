package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.PracticeEffects
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The sessions of one calendar day: a sheet with one clear card per session. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySessionsSheet(day: LocalDate, list: List<PracticeRecord>, readings: List<MeasurementSession>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = HealthColors.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.l).padding(bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), color = HealthColors.titleColor,
                fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
            val minutes = list.sumOf { it.durationSec } / 60
            Text(if (list.isEmpty()) "No breathing practice on this day."
                else "${list.size} ${if (list.size == 1) "session" else "sessions"} · $minutes min in total",
                color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            list.sortedBy { it.timestamp }.forEach { r -> SessionCard(r, PracticeEffects.pairFor(r, readings)) }
        }
    }
}

@Composable
private fun SessionCard(r: PracticeRecord, pair: PracticeEffects.Pair?) {
    val time = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(r.timestamp))
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.name ?: PranayamaCatalog.byId(r.practiceId)?.name ?: r.practiceId, color = HealthColors.titleColor,
                        fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                    Text(time, color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                }
                val done = r.completed
                Surface(shape = RoundedCornerShape(50), color = (if (done) HealthColors.optimal else HealthColors.moderate).copy(alpha = 0.15f)) {
                    Text(if (done) "Completed" else "Stopped early", color = if (done) HealthColors.optimal else HealthColors.moderate,
                        fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = Space.m, vertical = Space.xs))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.l)) {
                Fact("Cycles", r.completedCycles.toString())
                Fact("Time", BreathTimeline.durationText(r.durationSec.toDouble()))
                r.mudraUsed?.let { Fact("Hand position", it.removeSuffix(" Mudra")) }
            }
            if (pair != null) {
                HorizontalDivider(color = HealthColors.divider)
                val before = pair.before.rmssdStandard.toInt(); val after = pair.after.rmssdStandard.toInt()
                val change = after - before
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("HRV before → after", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                        Text("$before → $after ms", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                    }
                    Text((if (change >= 0) "+" else "") + "$change ms", color = if (change >= 0) HealthColors.optimal else HealthColors.moderate,
                        fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) = Column {
    Text(label, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
    Text(value, color = HealthColors.bodyColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
}
