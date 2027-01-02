package com.pulsehrv.app.mobile.ui.sleep

import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import com.pulsehrv.app.mobile.ui.common.strapNight
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import androidx.compose.runtime.saveable.rememberSaveable
import com.pulsehrv.app.mobile.ui.common.FoldLine
import com.pulsehrv.app.mobile.ui.guide.InfoButton
import com.pulsehrv.app.mobile.insights.HowItWorks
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
    var fold by rememberSaveable(r.day) { mutableStateOf("") }
    fun toggle(name: String) { fold = if (fold == name) "" else name }
    val strap = strapNight(r.day, r.night.start to r.night.end)
    val strapHeart = strap?.takeIf { it.good && it.windows.size >= 2 }?.windows?.map { it.time to it.heart }.orEmpty()
    SleepCard("Sleep score", "Your night, ${clock(r.night.start)} to ${clock(r.night.end)}", info = { InfoButton(HowItWorks.Topic.SLEEP_SCORE, "How this score is worked out", score = r.score) }) {
        Row(Modifier.padding(top = 8.dp)) {
            Text("${r.score.total}", color = HealthColors.titleColor, fontSize = 44.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
            Text("  out of 100, ${scoreWord(r.score.total).lowercase()}", color = listOf(good, fair, poor)[if (r.score.total >= 80) 0 else if (r.score.total >= 60) 1 else 2],
                fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline())
        }
        if (!summary.strapLed) Tiles(listOf("Slept" to hm(r.asleepMin), "Night HRV" to (summary.avgRmssd?.let { "${it.roundToInt()} ms" } ?: "–"), "Lowest heart" to (r.lowest?.let { "$it bpm" } ?: "–")))
        else {
            Tiles(listOf("Slept" to hm(r.asleepMin)))
            Pair2("", "Strap", "Watch", head = true)
            Pair2("Night HRV (ms)", summary.avgRmssd?.roundToInt()?.toString(), summary.watchRmssd?.roundToInt()?.toString())
            Pair2("Lowest heart (bpm)", summary.lowestHr?.toString(), (r.lowest ?: summary.watchLowestHr)?.toString())
            Pair2("Average heart (bpm)", strap?.average?.toString(), r.average?.toString())
        }
    }
    SleepCard("Your night") {
        val strapHrv = strap?.takeIf { it.good }?.windows?.mapNotNull { w -> w.hrv?.let { w.time to it.toFloat() } }.orEmpty()
        if (r.night.timeline == null && r.heart.size < 2 && strapHeart.isEmpty()) Words("No stages or heart rate were shared for this night.", quiet = true)
        else if (strapHeart.isEmpty()) MiniSleepGraph(r.night.start, r.night.end, r.night.timeline.orEmpty(), r.heart, hrv.map { it.time to it.rmssd })
        else MiniSleepGraph(r.night.start, r.night.end, r.night.timeline.orEmpty(), strapHeart, strapHrv, watch = r.heart)
        strap?.words?.let { Words("Strap caught ${strap.got} of ${strap.all} minutes" + if (strap.good) "." else ", too patchy to draw.", quiet = true) }
    }
    FoldLine("Score and stages", r.night.stages["Deep"]?.takeIf { it > 0 }?.let { "Deep ${hm(it)}" } ?: "", fold == "score", { toggle("score") }) {
        SleepCard(summary.title) {
            Words(summary.text)
            Tiles(stageNames.mapNotNull { k -> r.night.stages[k]?.takeIf { it > 0 }?.let { k to hm(it) } })
            Tiles(listOf((if (summary.strapLed) "Heart range (watch)" else "Heart range") to (r.lowest?.let { "$it–${r.highest}" } ?: "–"),
                "In bed" to hm(r.night.durationMin), "Wake-ups" to (if (NightShape.hasStages(r.night)) "${wakes.size}" else "–")))
            Tiles(r.score.parts.map { "${it.name} /25" to (it.points?.toString() ?: "–") })
            OutlinedButton(onClick = onMorning, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
                Text(if (latest) "This morning" else "The morning after", color = HealthColors.teal, fontSize = TypeScale.body)
            }
        }
    }
    if (r.heart.size >= 2 || hrv.isNotEmpty() || summary.heart != null || summary.restPct != null)
        FoldLine("Heart overnight", if (summary.strapLed || r.average == null) "" else "average ${r.average} bpm", fold == "heart", { toggle("heart") }) {
            if (r.night.timeline != null || r.heart.size >= 2) SleepCard(if (summary.strapLed) "Stages, heart and HRV (watch heart)" else "Stages, heart and HRV") { SleepGraph(r.night, r.heart, hrv) }
            if (r.heart.size >= 2) SleepCard("Heart rate wave", if (r.usualCurve.size >= 2) "Shaded: your usual night." else null) {
                HeartWave(r)
                Tiles(listOf((if (summary.strapLed) "Lowest (watch)" else "Lowest") to "${r.lowest} bpm", "Usual lowest" to (r.usualLowest?.let { "$it bpm" } ?: "–"), "Average" to "${r.average} bpm"))
            }
            summary.heart?.let { SleepCard("Heart in your night readings", "From your HRV readings, so it can differ from the graph above.") { Words(heartSentence(it)) } }
            summary.restPct?.let { rest ->
                SleepCard("Rest vs alert balance") { Words("Rest $rest%, alert ${100 - rest}%. ${ReadingScores.balanceSentence(rest)}") }
            }
        }
    val missing = r.week.sumOf { n -> n.sleep?.let { (r.needMin - SleepTrend.asleepMinutes(it)).coerceAtLeast(0) } ?: 0L }
    FoldLine("Last 7 nights", if (missing == 0L) "none missed" else "${hm(missing)} short", fold == "week", { toggle("week") }) {
        if (summary.last7.any { it.rmssd != null }) SleepCard("Night HRV, last 7 nights", "Green at or above your normal." + if (summary.last7.any { it.watch != null }) " Bars are the strap where worn; circles are the watch." else "") { HrvWeek(summary.last7) }
        SleepCard("Week of scores", "Circle good, diamond fair, triangle poor.") { WeekDots(r) }
        SleepCard("Did you sleep enough?", "Shaded: normal for your age, ${r.needMin / 60} to ${r.needMaxMin / 60} hours.") {
            SleepBalance(r)
            Words(if (missing == 0L) "No sleep missed in the nights measured." else "Short by ${hm(missing)} over the nights measured (orange).")
        }
    }
    FoldLine("Bedtime and wake-ups", if (NightShape.hasStages(r.night)) (if (wakes.size == 1) "1 wake" else "${wakes.size} wakes") else "", fold == "bed", { toggle("bed") }) {
        SleepCard("Bed and wake times", "Dashed lines: your usual times.") {
            BedTimes(r)
            Tiles(listOf("Asleep" to clock(r.night.start), "Woke up" to clock(r.night.end), "Usual asleep" to (r.usualBedMin?.let(::eveningClock) ?: "–")))
        }
        if (NightShape.hasStages(r.night)) SleepCard("Broken sleep", "Green brief, yellow medium, red long (8 minutes or more).") {
            BrokenSleep(r)
            Tiles(listOf("Wake-ups" to "${wakes.size}", "Time awake" to hm(r.night.stages["Awake"] ?: 0L),
                "Longest" to (wakes.maxOfOrNull { (it.to - it.from) / 60_000L }?.let(::hm) ?: "–")))
        }
        stress?.let { SleepCard("Morning stress", "From your first reading after waking.") {
            StressDial(it)
            Words("$it%, ${if (it >= 70) "high" else if (it >= 45) "raised" else "low"}.")
        } }
    }
    if (latest) summary.tonight?.let { n ->
        FoldLine("Tonight", "bed ${eveningClock(n.bedFromMin)}", fold == "tonight", { toggle("tonight") }) {
            SleepCard("Tonight") {
                Text("In bed ${eveningClock(n.bedFromMin)} to ${eveningClock(n.bedToMin)}", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Words("To sleep ${hm(n.needMin)}, which includes some catch-up, and wake at your usual ${eveningClock(n.wakeMin)}.")
            }
        }
    }
    Words(if (summary.strapLed) "Sleep stages and score from your watch. Guidance, not a medical device." else "Sleep and heart rate from your watch. Guidance, not a medical device.", quiet = true)
}


/** One figure, the strap's beside the watch's; the watch's is lighter and never counted. */
@Composable
private fun Pair2(name: String, strap: String?, watch: String?, head: Boolean = false) =
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) {
        if (!head) contentDescription = "$name: strap ${strap ?: "not known"}, watch ${watch ?: "not known"}"
    }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
        Text(strap ?: "–", color = if (head) HealthColors.subtitleColor else HealthColors.titleColor, fontSize = if (head) TypeScale.caption else TypeScale.headline,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
        Text(watch ?: "–", color = HealthColors.subtitleColor, fontSize = if (head) TypeScale.caption else TypeScale.headline,
            textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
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
