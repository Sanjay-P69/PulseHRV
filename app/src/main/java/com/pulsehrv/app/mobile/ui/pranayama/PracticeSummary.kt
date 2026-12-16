package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.PracticeRecord

/** End of a session: what was done, and a button to take a reading now to compare with before. */
@Composable
fun PracticeSummary(name: String, record: PracticeRecord, onCheckHrv: () -> Unit, onDone: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(HealthColors.background).statusBarsPadding().navigationBarsPadding().padding(Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.l)
    ) {
        Spacer(Modifier.weight(1f))
        Text(if (record.completed) "Well done" else "Session stopped", color = HealthColors.titleColor,
            fontSize = TypeScale.display, fontWeight = FontWeight.Bold)
        Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.title)
        Card(colors = CardDefaults.cardColors(containerColor = HealthColors.cardBackground)) {
            Column(Modifier.fillMaxWidth().padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                SummaryRow("Cycles", record.completedCycles.toString())
                SummaryRow("Time practised", BreathTimeline.durationText(record.durationSec.toDouble()))
                SummaryRow("Inhale base", "${BreathTimeline.fmt(record.baseInhaleSec)} s")
                SummaryRow("Mudra", record.mudraUsed ?: "None")
            }
        }
        Text("Take a 3-minute reading now and compare it with your last one. It will be tagged \"pranayam\".",
            color = HealthColors.bodyColor, fontSize = TypeScale.body)
        Spacer(Modifier.weight(1f))
        Button(onClick = onCheckHrv, modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
            Icon(Icons.Filled.Favorite, contentDescription = null)
            Spacer(Modifier.width(Space.s))
            Text("Check post-practice HRV", fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
        }
        TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done", fontSize = TypeScale.body) }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(label, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
    Text(value, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
}
