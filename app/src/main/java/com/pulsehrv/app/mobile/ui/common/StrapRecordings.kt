package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapBeats
import com.pulsehrv.app.mobile.strap.StrapPairs
import com.pulsehrv.app.mobile.strap.StrapSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The strap's breathing and exercise recordings of [day] (readings and nights are shown elsewhere). */
@Composable
internal fun strapRecordings(day: Long): List<StrapSession> {
    val context = LocalContext.current
    val sessions by MeasurementHistoryRepository.allSessions.collectAsState()
    val next = remember(day) { Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, 1); add(Calendar.HOUR_OF_DAY, com.pulsehrv.app.mobile.insights.TodayLayout.DAY_TURNS_H) }.timeInMillis }
    val saved by StrapBeats.changes.collectAsState()
    val pulled by com.pulsehrv.app.mobile.data.Refresh.tick.collectAsState()
    val list by produceState(emptyList<StrapSession>(), day, sessions.size, saved, pulled) {
        value = withContext(Dispatchers.IO) { StrapBeats.all(context).filter { it.start in day until next && (it.kind == "Breathing" || it.kind == "Exercise") }.sortedBy { it.start } }
    }
    return list
}

/** A recording as a point on the day's charts. It is never stored or counted. */
internal fun StrapSession.asPoint(): MeasurementSession? {
    val f = figures() ?: return null
    val rmssd = f.rmssd ?: return null
    return MeasurementSession(id = "strap-$start", timestamp = end, triggerType = StrapPairs.TRIGGER, sensorSource = StrapPairs.SOURCE,
        rmssdStandard = rmssd.toFloat(), sdnnStandard = (f.sdnn ?: 0).toFloat(), heartRateAvg = f.average,
        durationSeconds = ((end - start) / 1000).toInt())
}

@Composable
internal fun StrapRecordingList(day: Long, modifier: Modifier = Modifier) {
    val list = strapRecordings(day)
    if (list.isEmpty()) return
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text("Strap recordings", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            list.forEach { s ->
                val f = remember(s) { s.figures() }
                Text("${time.format(Date(s.start))} · ${s.kind}, ${maxOf(1, (s.end - s.start) / 60_000)} min" +
                    (f?.let { " · heart ${it.average}" + (it.rmssd?.let { r -> " · HRV $r ms" } ?: "") } ?: ""), color = HealthColors.titleColor, fontSize = TypeScale.body)
            }
        }
    }
}
