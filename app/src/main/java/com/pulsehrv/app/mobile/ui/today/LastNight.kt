package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.NightInsight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.data.loadSleepReport
import com.pulsehrv.app.mobile.insights.NightShape
import com.pulsehrv.app.mobile.insights.nightSummary
import kotlin.math.roundToInt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))
private fun hm(min: Long) = if (min < 60) "${min}m" else "${min / 60}h ${"%02d".format(min % 60)}"

/** Last night's figures for Today; worked out with the sleep report so they agree. */
data class NightGist(val score: Int?, val heart: Int?, val hrv: Int?, val wakeUps: Int?, /** The day it was worked out for. */ val day: Long = 0L,
    /** True when [heart] and [hrv] are the strap's. */ val strap: Boolean = false,
    val watch: String? = null)

/** Last night in four figures and the stages. A tap opens the full report. */
@Composable
internal fun LastNight(n: NightInsight.SleepInfo, gist: NightGist?, onOpen: () -> Unit, divider: Boolean = true, title: String = "Last night") {
    if (divider) HorizontalDivider(Modifier.padding(top = Space.m), color = HealthColors.divider)
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open the sleep report", onClick = onOpen).padding(vertical = 14.dp)) {
        Row {
            Text(title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text("${fmt("h:mm a", n.start)} to ${fmt("h:mm a", n.end)}", color = HealthColors.subtitleColor, fontSize = 14.sp)
        }
        val tiles = listOfNotNull(gist?.score?.let { "$it" to "sleep score" }, hm(n.asleepMinutes) to "slept", gist?.hrv?.let { "$it" to "night HRV" }, gist?.heart?.let { "$it" to "low heart" })
        Row(Modifier.fillMaxWidth().padding(top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            tiles.forEach { (value, name) ->
                Surface(shape = RoundedCornerShape(14.dp), color = HealthColors.row, modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                    Column(Modifier.padding(vertical = Space.s), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1)
                        Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        if (gist?.strap == true) com.pulsehrv.app.mobile.ui.common.StrapStamp("Strap: night HRV and low heart", Modifier.padding(top = Space.s))
        gist?.watch?.let { com.pulsehrv.app.mobile.ui.common.WatchBeside(it, Modifier.padding(top = Space.xs)) }
        val stages = listOfNotNull("Deep", "REM", "Light").mapNotNull { k -> n.stages[k]?.takeIf { it > 0 }?.let { "$k ${hm(it)}" } }
        val second = stages + listOfNotNull(gist?.wakeUps?.let { "Woke $it×" })
        if (second.isNotEmpty()) Text(second.joinToString(" · "), color = HealthColors.titleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = Space.s))
        Text("Tap for the full sleep report.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Last night's figures, worked out as the sleep report does it, so the two never disagree. */
@Composable
internal fun rememberNightGist(day: Long, night: HealthConnectRepository.Sleep?, sessions: List<MeasurementSession>, during: Set<String>, baseline: ReadingInsights.Baseline,
    onScore: (com.pulsehrv.app.mobile.insights.SleepScore.Score?) -> Unit = {}): NightGist? {
    val context = LocalContext.current
    val strapPieces by com.pulsehrv.app.mobile.strap.StrapNights.pieces.collectAsState()
    val gist by produceState<NightGist?>(null, day, night, sessions, during, strapPieces) {
        value = night?.let {
            val report = loadSleepReport(context, day, HealthConnectRepository.sleep.value)
            onScore(report?.score)
            val summary = nightSummary(sessions.filterNot { s -> s.id in during }, baseline, listOf(it), day)
            val watch = if (!summary.strapLed) null else listOfNotNull(summary.watchRmssd?.let { v -> "HRV ${v.roundToInt()} ms" }, (report?.lowest ?: summary.watchLowestHr)?.let { v -> "low heart $v bpm" })
                .takeIf { w -> w.isNotEmpty() }?.joinToString(", ", prefix = "Watch: ")
            NightGist(report?.score?.total, if (summary.strapLed) summary.lowestHr else report?.lowest, summary.avgRmssd?.roundToInt(), NightShape.wakeUps(it).size.takeIf { _ -> NightShape.hasStages(it) }, day, summary.strapLed, watch)
        }
    }
    return gist
}
