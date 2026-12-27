package com.pulsehrv.app.mobile

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Home-screen widget: latest Energy score with its state, and today's RMSSD against the baseline. */
class PulseWidget : GlanceAppWidget() {

    data class Snapshot(val energy: Int?, val state: String, val time: String, val todayLine: String, val trend: List<Int>)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = load(context)
        provideContent { Content(snap) }
    }

    private suspend fun load(context: Context): Snapshot {
        val all = com.pulsehrv.app.mobile.strap.StrapPairs.counted(PulseDatabase.get(context).sessions().all().mapNotNull { MeasurementSession.fromJson(it.json) })
        val clean = all.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
        val latest = clean.maxByOrNull { it.timestamp } ?: return Snapshot(null, "No reading yet", "", "Open PulseHRV to measure", emptyList())
        val b = ReadingInsights.baseline(all)
        val today = clean.filter { it.timestamp >= ReadingTrends.dayStart(System.currentTimeMillis()) }.sortedBy { it.timestamp }
        val todayLine = if (today.isEmpty()) "No readings today yet" else {
            val avg = today.map { it.rmssdStandard }.average().toFloat()
            val pct = ReadingInsights.pct(avg, b.rmssd)
            "Today RMSSD ${avg.roundToInt()} ms · ${if (pct >= 0) "▲ +$pct" else "▼ $pct"}% vs usual"
        }
        return Snapshot(
            latest.energyWelltory,
            ReadingInsights.state(latest, b).title,
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(latest.timestamp)),
            todayLine,
            today.takeLast(8).map { it.energyWelltory }
        )
    }

    @Composable
    private fun Content(s: Snapshot) {
        val bg = ColorProvider(Color(0xFF161B22))
        val title = ColorProvider(Color(0xFFF1F5F9))
        val sub = ColorProvider(Color(0xFFA3B1C2))
        val teal = ColorProvider(Color(0xFF2DD4BF))
        Column(
            GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(14.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("PulseHRV Energy", style = TextStyle(color = sub, fontSize = TypeScale.caption))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.energy?.toString() ?: "--", style = TextStyle(color = teal, fontSize = TypeScale.display, fontWeight = FontWeight.Bold))
                Spacer(GlanceModifier.width(10.dp))
                Column {
                    Text(s.state, style = TextStyle(color = title, fontSize = TypeScale.body, fontWeight = FontWeight.Medium))
                    if (s.time.isNotEmpty()) Text(s.time, style = TextStyle(color = sub, fontSize = TypeScale.caption))
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(s.todayLine, style = TextStyle(color = title, fontSize = TypeScale.caption))
            if (s.trend.size >= 2) {
                Text("Today: " + s.trend.joinToString(" → "), style = TextStyle(color = sub, fontSize = TypeScale.caption), maxLines = 1)
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        /** Called whenever readings change. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            scope.launch { try { PulseWidget().updateAll(app) } catch (_: Exception) {} }
        }
    }
}

class PulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PulseWidget()
}
