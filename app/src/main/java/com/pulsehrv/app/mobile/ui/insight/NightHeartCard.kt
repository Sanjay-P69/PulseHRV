package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.ui.common.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun hm(min: Long) = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"

/** The night that ended on the chosen day: heart rate in the colour of the sleep stage. */
@Composable
internal fun NightHeart(state: InsightUiState, day: Long) {
    val context = LocalContext.current
    val night = remember(state, day) {
        state.sleep.filter { it.end in (day - 6 * 3600_000L)..(day + 14 * 3600_000L) }.maxByOrNull { it.durationMin }
    } ?: return
    val samples by produceState<List<Pair<Long, Int>>?>(null, night.start, night.end) { value = null; value = HealthConnectRepository.heartRate(context, night.start, night.end) }
    NightHeartCard(night, samples)
}

@Composable
internal fun NightHeartCard(night: HealthConnectRepository.Sleep, samples: List<Pair<Long, Int>>?) =
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(14.dp)) {
            val awakeMin = night.stages["Awake"] ?: 0L
            val asleepMin = (night.durationMin - awakeMin).coerceAtLeast(0L)
            val title = "Sleep ${hm(asleepMin)}"
            if (samples == null || samples.size < 2) {
                Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title)
                Text(if (samples == null) "Reading heart rate…" else "No heart rate from the watch for this night.",
                    color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
                return@Column
            }
            val light = HealthColors.zones[0]; val rem = HealthColors.accent; val deep = Color(0xFF5E7FF0); val awake = HealthColors.titleColor
            fun colorOf(name: String) = when (name) { "REM" -> rem; "Deep" -> deep; "Awake" -> awake; else -> light }
            fun stageAt(t: Long) = night.timeline?.firstOrNull { t >= it.from && t < it.to }?.name
            val time = SimpleDateFormat("h:mm a", Locale.getDefault()); val short = SimpleDateFormat("h:mm", Locale.getDefault())
            HeartCard(
                pill = "Sleep", pillColor = light, title = title,
                lines = remember(samples) { HeartTimeline.lines(samples, stepMs = 2 * 60_000L) }, from = night.start, to = night.end,
                colorAt = { t, _ -> colorOf(stageAt(t) ?: "Light") },
                xLabels = (0..4).map { night.start + (night.end - night.start) * it / 4 }.map { it to short.format(Date(it)) },
                reading = { at ->
                    val stage = stageAt(at)
                    CardReading(listOfNotNull(time.format(Date(at)), stage).joinToString(" · "), HeartTimeline.at(samples, at), colorOf(stage ?: "Light"))
                },
                description = "Heart rate through the night, from ${samples.minOf { it.second }} to ${samples.maxOf { it.second }} bpm",
                legend = listOf("REM", "Light", "Deep", "Asleep", "Awake").mapNotNull { k -> night.stages[k]?.takeIf { it > 0 }?.let { CardLegend(k, colorOf(k), hm(it)) } },
                totals = listOf("Asleep in bed" to "${if (night.durationMin > 0) (asleepMin * 100.0 / night.durationMin).roundToInt() else 0}%",
                    "Wake-ups" to "${night.awakenings}", "Lowest heart" to "${samples.minOf { it.second }} bpm"),
                note = if (night.timeline == null) "Stage times are not stored for this older night, so the line has one colour." else "The line takes the colour of the sleep stage."
            )
        }
    }
