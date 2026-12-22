package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.ui.common.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun mmss(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)

/** The chosen day's breathing practices with their heart line; several are picked by their time. */
@Composable
internal fun BreathingHeart(day: Long, alone: Boolean) {
    val context = LocalContext.current
    val data by remember { PracticeStore(context).data }.collectAsState()
    val mine = remember(data, day) { data.history.filter { ReadingTrends.dayStart(it.timestamp) == day }.sortedBy { it.timestamp } }
    var chosen by remember(day, mine.size) { mutableIntStateOf(mine.indexOfLast { it.hrLine != null }.takeIf { it >= 0 } ?: (mine.size - 1)) }
    val record = mine.getOrNull(chosen) ?: return
    // Practices done before the line was saved can still use what Samsung Health measured then.
    val samples by produceState<List<Pair<Long, Int>>?>(null, record.timestamp) {
        value = null
        value = record.hrLine?.map { record.timestamp + it[0] * 1000L to it[1] } ?: HealthConnectRepository.heartRate(context, record.timestamp, record.endTs)
    }
    Column(Modifier.padding(top = 12.dp)) {
        if (mine.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val time = SimpleDateFormat("h:mm a", Locale.getDefault())
            mine.forEachIndexed { i, r -> FilterChip(selected = i == chosen, onClick = { chosen = i }, label = { Text(time.format(Date(r.timestamp)), fontSize = 14.sp) }, modifier = Modifier.heightIn(min = 48.dp)) }
        }
        val have = samples
        if (have != null && have.size >= 2) BreathingHeartCard(record, have)
        else if (alone && have != null) Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
            Text("No heart line was saved for this practice. New practices keep it when the watch is worn and connected, with the breathing screen open.",
                color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
internal fun BreathingHeartCard(record: PracticeRecord, samples: List<Pair<Long, Int>>) =
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            val from = record.timestamp; val to = maxOf(record.endTs, samples.last().first)
            val out = HealthColors.teal; val into = HealthColors.zones[0]
            val inhaling = record.hrLine?.associate { record.timestamp + it[0] * 1000L to (it[2] == 1) }
            fun colorAt(t: Long) = if (inhaling?.get(t) == true) into else out
            val minutes = (record.durationSec + 30) / 60
            val lines = remember(samples) { HeartTimeline.lines(samples, stepMs = 1000L, gapMs = if (record.hrLine != null) 20_000L else 6 * 60_000L) }
            HeartCard(
                pill = "Breathing", pillColor = out, title = "${record.name ?: "Breathing practice"} ${if (minutes > 0) "$minutes min" else "${record.durationSec} s"}",
                lines = lines, from = from, to = to,
                colorAt = { t, _ -> colorAt(t) },
                xLabels = (0..4).map { from + (to - from) * it / 4 }.map { it to mmss(((it - from) / 1000).toInt()) },
                reading = { at ->
                    val near = samples.minByOrNull { kotlin.math.abs(it.first - at) }?.first
                    val word = near?.let { t -> inhaling?.get(t)?.let { if (it) "In" else "Out" } }
                    CardReading(listOfNotNull(mmss(((at - from) / 1000).toInt()), word).joinToString(" · "), HeartTimeline.at(samples, at, withinMs = 5 * 60_000L), near?.let(::colorAt) ?: out)
                },
                description = "Heart rate during the practice, from ${samples.minOf { it.second }} to ${samples.maxOf { it.second }} bpm",
                legend = if (inhaling == null) emptyList() else listOf(
                    CardLegend("In-breath", into, record.inSec?.let { mmss(it) } ?: ""),
                    CardLegend("Out-breath", out, record.outSec?.let { mmss(it) } ?: "")),
                totals = listOf("Before" to (record.hrBefore?.let { "$it bpm" } ?: "–"), "After" to (record.hrAfter?.let { "$it bpm" } ?: "–"), "Breaths" to "${record.completedCycles}"),
                note = if (record.hrLine != null) "Heart rate usually rises a little on each in-breath and falls on each out-breath."
                    else "From Samsung Health, which measures only now and then, so single breaths do not show."
            )
        }
    }
