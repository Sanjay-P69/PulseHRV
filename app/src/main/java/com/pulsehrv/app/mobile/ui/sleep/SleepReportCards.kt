package com.pulsehrv.app.mobile.ui.sleep

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.NightShape
import com.pulsehrv.app.mobile.insights.ReadingScores
import com.pulsehrv.app.mobile.insights.SleepReport
import com.pulsehrv.app.mobile.insights.SleepTrend
import kotlin.math.roundToInt

private val stageNames = listOf("Deep", "REM", "Light", "Asleep", "Awake")

internal fun scoreWord(total: Int) = if (total >= 80) "Good" else if (total >= 60) "Fair" else "Poor"

/** The whole sleep report for one night, card by card. [summary] carries the night's HRV readings and tonight's bedtime. */
@Composable
internal fun SleepReportCards(r: SleepReport, summary: NightInsight.Summary, stress: Int?, latest: Boolean = true, onMorning: () -> Unit) = Column {
    val hrv = summary.points.filter { !it.lowQuality && it.rmssd > 0f }.sortedBy { it.time }
    val wakes = NightShape.wakeUps(r.night)
    var how by remember { mutableStateOf(false) }
    SleepCard("Sleep score", "Your night, ${clock(r.night.start)} to ${clock(r.night.end)}") {
        Row(Modifier.padding(top = 8.dp)) {
            Text("${r.score.total}", color = HealthColors.titleColor, fontSize = 44.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
            Text("  out of 100, ${scoreWord(r.score.total).lowercase()}", color = listOf(good, fair, poor)[if (r.score.total >= 80) 0 else if (r.score.total >= 60) 1 else 2],
                fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline())
        }
        Text(summary.title, color = HealthColors.teal, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Words(summary.text)
        Tiles(listOf("Sleep time" to hm(r.asleepMin), "Heart range" to (r.lowest?.let { "$it–${r.highest}" } ?: "–"),
            "Night HRV" to (summary.avgRmssd?.let { "${it.roundToInt()} ms" } ?: "–")))
        Tiles(r.score.parts.take(3).map { "${it.name} /25" to (it.points?.toString() ?: "–") })
        Tiles(listOf("Heart /25" to (r.score.parts[3].points?.toString() ?: "–"), "In bed" to hm(r.night.durationMin), "Wake-ups" to (if (NightShape.hasStages(r.night)) "${wakes.size}" else "–")))
        OutlinedButton(onClick = { how = true }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp)) {
            Text("How this score is worked out", color = HealthColors.teal, fontSize = TypeScale.body)
        }
        OutlinedButton(onClick = onMorning, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) {
            Text(if (latest) "This morning" else "The morning after", color = HealthColors.teal, fontSize = TypeScale.body)
        }
    }
    if (how) AlertDialog(onDismissRequest = { how = false }, confirmButton = { TextButton(onClick = { how = false }) { Text("Close") } },
        title = { Text("How ${r.score.total} is worked out") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("This is PulseHRV's own score, not Samsung's. Four parts of 25 each.")
                r.score.parts.forEach { p ->
                    Text("${p.name}: ${p.points?.let { "$it of 25" } ?: "left out"}", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                    Text(p.working); Text(p.rule, fontSize = 14.sp, color = HealthColors.subtitleColor)
                }
                val known = r.score.parts.mapNotNull { it.points }
                Text("Total: ${known.joinToString(" + ")} = ${known.sum()}" + if (known.size < 4) ", out of ${25 * known.size}, scaled to ${r.score.total}" else "",
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            }
        })

    SleepCard("Stages, heart and HRV") {
        if (r.night.timeline == null && r.heart.size < 2) Words("No stages or heart rate were shared for this night.", quiet = true)
        else SleepGraph(r.night, r.heart, hrv)
        Tiles(stageNames.mapNotNull { k -> r.night.stages[k]?.takeIf { it > 0 }?.let { k to hm(it) } })
    }
    if (r.heart.size >= 2) SleepCard("Heart rate wave", if (r.usualCurve.size >= 2) "Shaded: your usual night." else "Your usual night shows after 3 nights of heart rate.") {
        HeartWave(r)
        Tiles(listOf("Lowest" to "${r.lowest} bpm", "Usual lowest" to (r.usualLowest?.let { "$it bpm" } ?: "–"), "Average" to "${r.average} bpm"))
    }
    summary.heart?.let { SleepCard("Heart in your night readings", "From your HRV readings, so it can differ from the graph above.") { Words(heartSentence(it)) } }
    if (summary.last7.any { it.rmssd != null }) SleepCard("Night HRV, last 7 nights", "Green at or above your normal.") { HrvWeek(summary.last7) }
    SleepCard("Week of scores", "Circle good, diamond fair, triangle poor.") { WeekDots(r) }
    SleepCard("Did you sleep enough?", "Shaded: normal for your age, ${r.needMin / 60} to ${r.needMaxMin / 60} hours.") {
        SleepBalance(r)
        val missing = r.week.sumOf { n -> n.sleep?.let { (r.needMin - SleepTrend.asleepMinutes(it)).coerceAtLeast(0) } ?: 0L }
        Words(if (missing == 0L) "No sleep missed in the nights measured." else "Short by ${hm(missing)} over the nights measured (orange).")
    }
    SleepCard("Bed and wake times", "Dashed lines: your usual times.") {
        BedTimes(r)
        Tiles(listOf("Asleep" to clock(r.night.start), "Woke up" to clock(r.night.end), "Usual asleep" to (r.usualBedMin?.let(::eveningClock) ?: "–")))
    }
    if (NightShape.hasStages(r.night)) SleepCard("Broken sleep", "Green brief, yellow medium, red long (8 minutes or more).") {
        BrokenSleep(r)
        Tiles(listOf("Wake-ups" to "${wakes.size}", "Time awake" to hm(r.night.stages["Awake"] ?: 0L),
            "Longest" to (wakes.maxOfOrNull { (it.to - it.from) / 60_000L }?.let(::hm) ?: "–")))
    }
    summary.restPct?.let { rest ->
        SleepCard("Rest vs alert balance") { Words("Rest $rest%, alert ${100 - rest}%. ${ReadingScores.balanceSentence(rest)}") }
    }
    stress?.let { SleepCard("Morning stress", "From your first reading after waking.") {
        StressDial(it)
        Words("$it%, ${if (it >= 70) "high" else if (it >= 45) "raised" else "low"}.")
    } }
    if (latest) summary.tonight?.let { n ->
        SleepCard("Tonight") {
            Text("In bed ${eveningClock(n.bedFromMin)} to ${eveningClock(n.bedToMin)}", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Words("To sleep ${hm(n.needMin)}, which includes some catch-up, and wake at your usual ${eveningClock(n.wakeMin)}.")
        }
    }
    Words("Sleep and heart rate from Samsung Health. Guidance, not a medical device.", quiet = true)
}


internal fun heartSentence(h: NightInsight.HeartNight): String {
    val diff = h.diffBpm
    val level = when {
        diff == null -> "Average ${h.avgHr} bpm overnight."
        diff >= 4 -> "Average ${h.avgHr} bpm, $diff above your normal night: the body was working harder than usual."
        diff <= -3 -> "Average ${h.avgHr} bpm, ${-diff} below your normal night: a restful night."
        else -> "Average ${h.avgHr} bpm, close to your normal night (${h.normalHr})."
    }
    return level + when (h.earlyDip) {
        true -> " It dropped early in the night, the healthy pattern."
        false -> " It only dropped late in the night; a late meal, alcohol or stress often cause this."
        null -> ""
    }
}
