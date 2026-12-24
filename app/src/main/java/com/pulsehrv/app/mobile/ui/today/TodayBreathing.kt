package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.PracticeReadings
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.Space
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))
private val tabular = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")

/** Today's breathing practices, one line each, with the HRV taken during it. A tap opens History. */
@Composable
internal fun TodayBreathing(practices: List<PracticeRecord>, readings: List<MeasurementSession>, onOpen: () -> Unit) {
    val minutes = (practices.sumOf { it.durationSec } + 30) / 60
    Column(Modifier.padding(start = Space.l, end = Space.l, top = Space.xl)) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = Space.s), verticalAlignment = Alignment.Bottom) {
            Heading("Today's breathing", Modifier.weight(1f))
            Text("${practices.size} ${if (practices.size == 1) "time" else "times"} · $minutes min", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
        practices.forEach { r ->
            val hrv = PracticeReadings.hrvDuring(r, readings)
            val heart = if (r.hrBefore != null && r.hrAfter != null) "heart ${r.hrBefore} → ${r.hrAfter}" else null
            RowSurface(Modifier.padding(bottom = 2.dp)) {
                Row(Modifier.clickable(onClickLabel = "Open History", onClick = onOpen).heightIn(min = 64.dp).padding(horizontal = Space.l, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name ?: "Breathing practice", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                        Text(listOfNotNull(fmt("h:mm a", r.timestamp), "${(r.durationSec + 30) / 60} min", heart).joinToString(" · "), color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
                    }
                    if (hrv != null) Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = Space.m)) {
                        Text("HRV $hrv ms", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, style = tabular)
                        Text("during", color = HealthColors.subtitleColor, fontSize = 14.sp)
                    }
                }
            }
        }
        if (practices.any { PracticeReadings.hrvDuring(it, readings) != null })
            Text("Slow breathing raises HRV, so this is not counted in your day's HRV.", color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
    }
}
