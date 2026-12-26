package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.pulsehrv.app.mobile.BreathingRun
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.PracticeReadings
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.Space
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))
private val tabular = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")

/** How many practices show before "Show more". */
private const val FIRST_PRACTICES = 3

/** Today's breathing practices, the newest first, with the HRV taken during it. A tap opens History. */
@Composable
internal fun TodayBreathing(practices: List<PracticeRecord>, readings: List<MeasurementSession>, onOpen: () -> Unit, running: BreathingRun? = null) {
    var all by rememberSaveable { mutableStateOf(false) }
    val newest = practices.sortedByDescending { it.timestamp }
    val more = newest.size - FIRST_PRACTICES
    val shown = if (all) newest else newest.take(FIRST_PRACTICES)
    val total = BreathTimeline.durationText(practices.sumOf { it.durationSec }.toDouble())
    Column(Modifier.padding(start = Space.l, end = Space.l, top = Space.xl)) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = Space.s), verticalAlignment = Alignment.Bottom) {
            Heading("Today's breathing", Modifier.weight(1f))
            Text("${practices.size} ${if (practices.size == 1) "time" else "times"} · $total", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
        if (running != null) RowSurface(Modifier.padding(bottom = 2.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = 10.dp)) {
                Text(running.config.practice.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                Text("Running now · ${BreathTimeline.durationText(running.totalSec)}", color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
            }
        }
        shown.forEach { r ->
            val hrv = PracticeReadings.hrvDuring(r, readings)
            val heart = if (r.hrBefore != null && r.hrAfter != null) "heart ${r.hrBefore} → ${r.hrAfter}" else null
            RowSurface(Modifier.padding(bottom = 2.dp)) {
                Row(Modifier.clickable(onClickLabel = "Open History", onClick = onOpen).heightIn(min = 64.dp).padding(horizontal = Space.l, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name ?: "Breathing practice", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                        Text(listOfNotNull(fmt("h:mm a", r.timestamp), BreathTimeline.durationText(r.durationSec.toDouble()), "stopped early".takeIf { !r.completed }, heart).joinToString(" · "), color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
                    }
                    if (hrv != null) Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = Space.m)) {
                        Text("HRV $hrv ms", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, style = tabular)
                        Text("during", color = HealthColors.subtitleColor, fontSize = 14.sp)
                    }
                }
            }
        }
        if (more > 0) RowSurface { Box(Modifier.fillMaxWidth().clickable { all = !all }.heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
            Text(if (all) "Show less" else "Show $more more", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        } }
        if (shown.any { PracticeReadings.hrvDuring(it, readings) != null })
            Text("Controlled breathing raises HRV, so this is not counted in your day's HRV.", color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
    }
}
