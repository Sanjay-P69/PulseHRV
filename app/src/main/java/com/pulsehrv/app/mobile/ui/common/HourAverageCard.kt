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
import com.pulsehrv.app.mobile.insights.TodayLayout

/** The averages over the readings that count, without the ones taken during breathing. */
@Composable
internal fun rememberHourAverages(during: Set<String>): HourAverages {
    val all by MeasurementHistoryRepository.sessions.collectAsState()
    return rememberHourAverages(all, during)
}

@Composable
internal fun rememberHourAverages(all: List<MeasurementSession>, during: Set<String>): HourAverages {
    return remember(all, during) {
        HourAverages(all.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f && it.id !in during }.map { it.timestamp to it.rmssdStandard })
    }
}

/** Three small figures: your usual HRV around this time over 3, 7 and 30 days, and how far [now] is from each. */
@Composable
internal fun HourAverageColumns(a: HourAverages.At, modifier: Modifier = Modifier, caption: String = "Usual at this time", now: Int? = null) {
    Column(modifier.fillMaxWidth()) {
        Text(caption, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            listOf("3 days" to a.d3, "7 days" to a.d7, "30 days" to a.d30).forEach { (name, value) ->
                val off = if (now != null && value != null) now - value else null
                val said = off?.let { if (it > 0) ", now $it higher" else if (it < 0) ", now ${-it} lower" else ", now the same" }.orEmpty()
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(Space.s)
                    .semantics(mergeDescendants = true) { contentDescription = "$name: ${value?.let { "$it milliseconds" } ?: "not enough days yet"}$said" }) {
                    Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(value?.toString() ?: "-", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                        if (off != null && off != 0) Text((if (off > 0) " ▲" else " ▼") + kotlin.math.abs(off), fontSize = TypeScale.caption,
                            color = if (off > TodayLayout.SAME_MS) HealthColors.teal else if (off < -TodayLayout.SAME_MS) HealthColors.moderate else HealthColors.subtitleColor)
                    }
                }
            }
        }
        if (a.d30 == null) Text("Not enough days yet for every figure.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
    }
}
