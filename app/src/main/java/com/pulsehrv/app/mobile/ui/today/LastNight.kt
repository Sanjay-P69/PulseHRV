package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.NightInsight
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))
private fun hm(min: Long) = if (min < 60) "${min}m" else "${min / 60}h ${"%02d".format(min % 60)}"

/** Last night's figures for Today's two lines; worked out with the sleep report so they agree. */
data class NightGist(val score: Int?, val heart: Int?, val hrv: Int?, val wakeUps: Int?, /** The day it was worked out for. */ val day: Long = 0L)

/** Last night in two lines. A tap opens the full report. */
@Composable
internal fun LastNight(n: NightInsight.SleepInfo, gist: NightGist?, onOpen: () -> Unit, divider: Boolean = true) {
    if (divider) HorizontalDivider(Modifier.padding(top = Space.m), color = HealthColors.divider)
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open the sleep report", onClick = onOpen).padding(vertical = 14.dp)) {
        Row {
            Text("Last night", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text("${fmt("h:mm a", n.start)} to ${fmt("h:mm a", n.end)}", color = HealthColors.subtitleColor, fontSize = 14.sp)
        }
        GistLine(listOfNotNull(gist?.score?.let { "Score $it" }, hm(n.asleepMinutes), gist?.heart?.let { "Low heart $it bpm" }, gist?.hrv?.let { "HRV $it ms" }))
        val stages = listOfNotNull("Deep", "REM", "Light").mapNotNull { k -> n.stages[k]?.takeIf { it > 0 }?.let { "$k ${hm(it)}" } }
        val second = stages + listOfNotNull(gist?.wakeUps?.let { "Woke $it×" })
        if (second.isNotEmpty()) GistLine(second)
        Text("Tap for the full sleep report.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun GistLine(parts: List<String>) =
    Surface(shape = RoundedCornerShape(14.dp), color = HealthColors.row, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(parts.joinToString(" · "), color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, fontWeight = FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
    }
