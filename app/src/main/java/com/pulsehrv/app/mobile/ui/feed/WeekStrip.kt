package com.pulsehrv.app.mobile.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Last 7 days at a glance: one bar per day (daily median RMSSD), amber when the day sat below your
 * normal, empty when there was no reading. Words under it say how many days were in your normal.
 */
@Composable
fun WeekStrip(week: List<ReadingTrends.DayPoint>, normal: PersonalNormal.Range?) {
    if (week.none { it.rmssd != null }) return
    val dayFmt = remember { SimpleDateFormat("EEE", Locale.getDefault()) }
    val values = week.mapNotNull { it.rmssd }
    // Bars start from a floor under the lowest value, so day-to-day differences are visible.
    val top = maxOf(values.max(), normal?.high ?: 0f) * 1.05f
    val floor = (minOf(values.min(), normal?.low ?: values.min()) * 0.75f).coerceAtLeast(0f)
    val below = normal?.let { n -> week.count { d -> d.rmssd?.let { n.place(it) == PersonalNormal.Place.BELOW } == true } } ?: 0
    val measured = values.size
    val summary = if (normal == null) "$measured of the last 7 days had a reading."
        else "${measured - below} of $measured measured days were in or above your normal."
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Last 7 days", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().height(64.dp).semantics { contentDescription = summary },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            week.forEach { d ->
                val v = d.rmssd
                val low = v != null && normal?.place(v) == PersonalNormal.Place.BELOW
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(HealthColors.innerSurface), contentAlignment = Alignment.BottomCenter) {
                    if (v != null) Box(
                        Modifier.fillMaxWidth().fillMaxHeight(((v - floor) / (top - floor).coerceAtLeast(0.001f)).coerceIn(0.08f, 1f))
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (low) HealthColors.moderate else HealthColors.teal)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            week.forEach { d ->
                Text(dayFmt.format(Date(d.dayStart)).take(2), color = HealthColors.captionColor, fontSize = TypeScale.caption,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Text(summary + (normal?.let { " Normal: ${it.low.roundToInt()}–${it.high.roundToInt()} ms." } ?: ""),
            color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
    }
}
