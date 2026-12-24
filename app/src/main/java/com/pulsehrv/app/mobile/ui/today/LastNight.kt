package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.ui.insight.NightChart
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))
private val tabular = TextStyle(fontFeatureSettings = "tnum")
private fun hm(min: Long) = if (min < 60) "$min min" else "${min / 60} h ${"%02d".format(min % 60)} m"

/** What Last night draws: the same sleep, heart rate, readings and usual range as History's night report. */
internal data class NightGraphData(
    val sleep: HealthConnectRepository.Sleep,
    val heart: List<Pair<Long, Int>>?,
    val summary: NightInsight.Summary,
    val hrv: List<NightInsight.Point>,
    val band: PersonalNormal.Range?
)

/** Last night: times and hours slept, then History's night chart with its sliding line. A tap on the words opens History. */
@Composable
internal fun LastNight(n: NightInsight.SleepInfo, graph: NightGraphData?, onOpen: () -> Unit) {
    HorizontalDivider(Modifier.padding(top = Space.m), color = HealthColors.divider)
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open the night", onClick = onOpen).padding(vertical = 14.dp)) {
        Text("Last night", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        Text("${fmt("h:mm a", n.start)} to ${fmt("h:mm a", n.end)}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular)
        val facts = listOfNotNull(
            "Slept ${hm(n.asleepMinutes)}",
            graph?.summary?.avgRmssd?.let { "HRV ${it.roundToInt()} ms" },
            graph?.heart?.filter { it.first in n.start..n.end }?.minOfOrNull { it.second }?.let { "lowest heart $it bpm" })
        Text(facts.joinToString(" · "), color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 2.dp))
        if (graph != null) NightChart(graph.sleep, graph.heart, graph.hrv, graph.band)
        val parts = listOf("Deep", "REM", "Light", "Awake").mapNotNull { k -> n.stages[k]?.takeIf { it > 0 }?.let { "$k ${hm(it)}" } }
        if (parts.isNotEmpty()) Text(parts.joinToString(" · "), color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
        Text("Sleep from Samsung Health. Tap here for the full report.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 4.dp))
    }
}
