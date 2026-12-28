package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HourAverages
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The averages over the readings that count, without the ones taken during breathing. */
@Composable
internal fun rememberHourAverages(during: Set<String>): HourAverages {
    val all by MeasurementHistoryRepository.allSessions.collectAsState()
    return rememberHourAverages(all, during)
}

@Composable
internal fun rememberHourAverages(all: List<MeasurementSession>, during: Set<String>): HourAverages {
    return remember(all, during) {
        HourAverages(all.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f && it.id !in during }.map { it.timestamp to it.rmssdStandard })
    }
}

/** Four columns of equal width: HRV around this time of day, on the day and over the days before it. */
@Composable
internal fun HourAverageColumns(a: HourAverages.At, time: Long, today: Boolean = true, modifier: Modifier = Modifier) {
    val hour = SimpleDateFormat("h a", Locale.getDefault()).format(Date(time))
    val columns = listOf((if (today) "Today" else "That day") to a.today, "3 days" to a.d3, "7 days" to a.d7, "30 days" to a.d30)
    val top = columns.maxOf { it.second ?: 0 }.coerceAtLeast(1)
    Column(modifier.fillMaxWidth()) {
        Text("HRV around $hour", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth().padding(top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.Bottom) {
            columns.forEach { (name, value) ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "$name: ${value?.let { "$it milliseconds" } ?: "not enough readings"}" },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value?.toString() ?: "–", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth(0.6f).height(if (value == null) 2.dp else (72 * value / top).coerceAtLeast(4).dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(if (value == null) HealthColors.track else if (name == columns[0].first) HealthColors.teal else HealthColors.teal.copy(alpha = 0.55f)))
                    Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Text("Readings within 2 hours of this time, in ms." + if (a.d30 == null) " 30 days shows after 15 days of readings." else "",
            color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = Space.xs))
    }
}
