package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.Mudra
import com.pulsehrv.app.mobile.pranayama.PaceFit
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.PracticeEffects
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.ui.common.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Heart rate before and after: from the watch during the practice, else the reading taken in the hour before. */
internal fun heartRates(r: PracticeRecord, readings: List<MeasurementSession>): Pair<Int?, Int?> =
    (r.hrBefore ?: PracticeEffects.readingBefore(r, readings)?.heartRateAvg?.takeIf { it > 0 }) to r.hrAfter

/** End of a practice: what was done, and, for breathing alone, a reading to see whether it helped. */
@Composable
fun PracticeSummary(record: PracticeRecord, mudra: Mudra?, readings: List<MeasurementSession>, measuredHrv: Boolean, onCheckHrv: () -> Unit, onDone: () -> Unit, onSaveBest: (Double) -> Unit = {}, note: String? = null) {
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    val ask = !PracticeEffects.hrvTaken(record, measuredHrv, readings)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 48.dp)) {
            val saved = record.durationSec >= 10
            Text((if (!saved) "Too short to save" else if (record.completed) "Practice saved" else "Saved, ended early") + " · " + time.format(Date(record.endTs)), color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            BigTitle(record.name ?: "Practice")
            note?.let { Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 8.dp)) }
            val (before, after) = heartRates(record, readings)
            val facts = listOf("Time" to clock(record.durationSec.toDouble()), "Cycles" to "${record.completedCycles}", "Heart rate" to "${before ?: "–"}→${after ?: "–"}")
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                facts.forEachIndexed { i, (label, value) ->
                    val r = 24.dp; val k = 4.dp
                    Surface(shape = if (i == 0) RoundedCornerShape(r, k, k, r) else if (i == 2) RoundedCornerShape(k, r, r, k) else RoundedCornerShape(k), color = HealthColors.cardBackground, modifier = Modifier.weight(if (i == 2) 1.5f else 1f)) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
                            Text(label, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, maxLines = 1)
                            Text(value, color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            record.strap?.let { s ->
                fun words(v: List<Int>) = "heart ${v[0]} bpm" + (if (v[1] > 0) ", HRV ${v[1]} ms" else "")
                Text("Polar H10: ${words(s)}", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 16.dp))
                Text(record.watch?.let { "Watch: ${words(it)}" } ?: "Watch: nothing received", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            }
            record.hrvLine?.takeIf { it.size >= 2 }?.let { line ->
                HrvCurve(line.map { it[0] to it[1] }, Modifier.padding(top = 16.dp), height = 96)
                Text("Kept with this practice only. It does not change your daily HRV, baseline or trends.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 8.dp))
            }
            Following(record, onSaveBest)
            mudra?.let { m ->
                Row(Modifier.padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    MudraPicture(m, Modifier.size(88.dp))
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(m.name, color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text(m.shortHow, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp)
                    }
                }
            }
            if (ask) Surface(shape = RoundedCornerShape(24.dp), color = HealthColors.row, modifier = Modifier.padding(top = 28.dp, bottom = 16.dp).fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("Did it help?", color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    val last = PracticeEffects.readingBefore(record, readings)
                    Text("Take a 3-minute reading now. " + (last?.let { "Your ${time.format(Date(it.timestamp))} reading was ${it.rmssdStandard.roundToInt()}\u00A0ms, so you'll see the change. " } ?: "") +
                        "After 3 practices with a reading before and after, My practice shows what works best for you.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
            if (!ask) MainButton("Done", onClick = onDone)
            else MainButton("Check my HRV now", onClick = onCheckHrv)
            if (ask) TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Done", color = HealthColors.teal, fontSize = TypeScale.title, fontWeight = FontWeight.Medium) }
        }
    }
}

/** How well the heart followed the guide; after the best-pace test, each pace and the one that moved the heart most. */
@Composable
private fun Following(record: PracticeRecord, onSaveBest: (Double) -> Unit) {
    val test = record.practiceId == PranayamaCatalog.PACE_TEST
    val follow = record.followPct
    if (follow == null && !test) return
    Surface(shape = RoundedCornerShape(24.dp), color = HealthColors.cardBackground, modifier = Modifier.padding(top = 16.dp).fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            if (test && (follow == null || record.paces == null)) {
                Text("No result this time", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                Text(if (!record.completed) "The test was stopped early. All five paces are needed." else "No heart rate came from the watch. Wear it snug and try again.",
                    color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
                return@Column
            }
            if (!test && follow != null) {
                Text("Heart in rhythm with the guide: ${PaceFit.word(follow)}", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                Text("$follow% of your heart's rise and fall kept time with the guide.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
                return@Column
            }
            val paces = record.paces.orEmpty().map { PaceFit.Pace(it[0] / 10.0, PaceFit.Fit(it[1] / 10.0, it[2])) }
            val best = PaceFit.best(paces)
            Text(best?.let { "Your best pace: ${it.bpm} a minute" } ?: "No clear best pace this time", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            paces.forEach { p ->
                Text("${p.bpm} a minute: heart swing ${p.fit.swing.roundToInt()} bpm, rhythm ${PaceFit.word(p.fit.followPct).lowercase()}",
                    color = if (p == best) HealthColors.teal else HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
            }
            Text(if (best == null) "Sit still, wear the watch snug and try again another day."
                else (if (PaceFit.isClose(paces, best)) "Another pace came very close. " else "") + "A first estimate from the watch's heart rate; repeat on another day to be sure.",
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 12.dp))
            best?.let { b ->
                var saved by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { saved = true; onSaveBest(b.bpm) }, enabled = !saved, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
                    Text(if (saved) "Saved" else "Save ${b.bpm} as my best pace")
                }
            }
        }
    }
}
