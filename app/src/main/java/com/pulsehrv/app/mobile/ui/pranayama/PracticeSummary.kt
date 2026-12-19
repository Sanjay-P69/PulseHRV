package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.Mudra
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

/** End of a practice: what was done, and a reading to see whether it helped. */
@Composable
fun PracticeSummary(record: PracticeRecord, mudra: Mudra?, readings: List<MeasurementSession>, onCheckHrv: () -> Unit, onDone: () -> Unit) {
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 48.dp)) {
            val saved = record.durationSec >= 10
            Text((if (!saved) "Too short to save" else if (record.completed) "Practice saved" else "Saved, ended early") + " · " + time.format(Date(record.endTs)), color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            BigTitle(record.name ?: "Practice")
            val (before, after) = heartRates(record, readings)
            val facts = listOf("Time" to clock(record.durationSec.toDouble()), "Cycles" to "${record.completedCycles}", "Heart rate" to "${before ?: "–"}→${after ?: "–"}")
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                facts.forEachIndexed { i, (label, value) ->
                    val r = 24.dp; val k = 4.dp
                    Surface(shape = if (i == 0) RoundedCornerShape(r, k, k, r) else if (i == 2) RoundedCornerShape(k, r, r, k) else RoundedCornerShape(k), color = HealthColors.cardBackground, modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(16.dp)) {
                            Text(label, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, maxLines = 1)
                            Text(value, color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            mudra?.let { m ->
                Row(Modifier.padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    MudraPicture(m, Modifier.size(88.dp))
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(m.name, color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text(m.shortHow, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp)
                    }
                }
            }
            Surface(shape = RoundedCornerShape(24.dp), color = HealthColors.row, modifier = Modifier.padding(top = 28.dp, bottom = 16.dp).fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("Did it help?", color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    val last = PracticeEffects.readingBefore(record, readings)
                    Text("Take a 3-minute reading now. " + (last?.let { "Your ${time.format(Date(it.timestamp))} reading was ${it.rmssdStandard.roundToInt()}\u00A0ms, so you'll see the change. " } ?: "") +
                        "After 3 practices with a reading before and after, My practice shows what works best for you.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
            MainButton("Check my HRV now", onClick = onCheckHrv)
            TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Done", color = HealthColors.teal, fontSize = TypeScale.title, fontWeight = FontWeight.Medium) }
        }
    }
}
