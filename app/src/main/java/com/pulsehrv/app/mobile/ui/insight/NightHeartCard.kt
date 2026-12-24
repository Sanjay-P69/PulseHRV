package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.insights.HistoryMetric
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.NightWindow
import com.pulsehrv.app.mobile.ui.common.SlimSlider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun hm(min: Long) = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"

/** The sleep that ended on the chosen day. */
internal fun nightSleep(state: InsightUiState, day: Long): HealthConnectRepository.Sleep? =
    state.sleep.filter { it.end in (day - 6 * 3600_000L)..(day + 14 * 3600_000L) }.maxByOrNull { it.durationMin }

/** The night in one card: its word, three numbers, and heart rate, HRV and sleep stages on one clock. */
@Composable
internal fun NightHeart(state: InsightUiState, night: HealthConnectRepository.Sleep, summary: NightInsight.Summary, hrv: List<NightInsight.Point>, band: PersonalNormal.Range?) {
    val context = LocalContext.current
    val (from, to) = NightWindow.of(night.start, night.end)
    val samples by produceState<List<Pair<Long, Int>>?>(null, from, to) { value = null; value = HealthConnectRepository.heartRate(context, from, to) }
    NightHeartCard(night, samples, summary, hrv, band)
}

@Composable
internal fun NightHeartCard(
    night: HealthConnectRepository.Sleep, samples: List<Pair<Long, Int>>?, summary: NightInsight.Summary,
    hrv: List<NightInsight.Point>, band: PersonalNormal.Range?
) = Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
    Column(Modifier.padding(14.dp)) {
        val time = SimpleDateFormat("h:mm a", Locale.getDefault())
        val ink = HealthColors.titleColor; val sub = HealthColors.subtitleColor
        val asleep = (night.durationMin - (night.stages["Awake"] ?: 0L)).coerceAtLeast(0L)
        Text("Your night · ${time.format(Date(night.start))} – ${time.format(Date(night.end))}", color = sub, fontSize = 14.sp)
        Text(summary.title, color = HealthColors.teal, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        Text(summary.text, color = ink, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 2.dp))
        val lowest = samples?.filter { it.first in night.start..night.end }?.minOfOrNull { it.second } ?: summary.lowestHr
        Numbers(listOf("Asleep" to "${asleep / 60} h ${"%02d".format(asleep % 60)}", "Night HRV" to (summary.avgRmssd?.let { HistoryMetric.HRV.show(it) } ?: "–"),
            "Lowest heart" to (lowest?.let { "$it bpm" } ?: "–")), Modifier.padding(top = 12.dp))

        NightChart(night, samples, hrv, band)
        val stages = listOf("Deep", "REM", "Light", "Asleep", "Awake").mapNotNull { k -> night.stages[k]?.takeIf { it > 0 }?.let { "$k ${hm(it)}" } }
        if (stages.isNotEmpty()) Text(stages.joinToString(" · "), color = sub, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
        Text("Wake-ups ${night.awakenings} · asleep ${if (night.durationMin > 0) (asleep * 100.0 / night.durationMin).roundToInt() else 0}% of the time in bed",
            color = sub, fontSize = 14.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun Numbers(items: List<Pair<String, String>>, modifier: Modifier) =
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (name, value) ->
            Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.row, modifier = Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.padding(10.dp)) {
                    Text(name, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 18.sp)
                    Text(value, color = HealthColors.titleColor, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
