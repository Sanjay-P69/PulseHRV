package com.pulsehrv.app.mobile.ui.workout

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.insights.StrapWorkout
import com.pulsehrv.app.mobile.workout.Effort

/** Each device's heart rate over the same workouts. */
class DeviceHeart(val strap: List<Pair<Long, Int>>, val watch: List<Pair<Long, Int>>)

/** The strap's figure beside the watch's, which is lighter. */
@Composable
internal fun DeviceRow(name: String, strap: String, watch: String?, head: Boolean = false, color: androidx.compose.ui.graphics.Color = HealthColors.titleColor) =
    Row(Modifier.fillMaxWidth().padding(top = Space.s).then(
        if (head) Modifier.clearAndSetSemantics { } else Modifier.clearAndSetSemantics { contentDescription = "$name: strap $strap, " + (watch?.let { "watch $it" } ?: "no watch figure") }
    ), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = if (head) HealthColors.subtitleColor else color, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
        Text(strap, color = if (head) HealthColors.subtitleColor else HealthColors.titleColor, fontSize = if (head) TypeScale.caption else TypeScale.headline,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
        Text(watch ?: "-", color = HealthColors.subtitleColor, fontSize = if (head) TypeScale.caption else TypeScale.headline,
            textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
    }

/** Minutes in each zone and the effort points they add up to, for both devices. */
@Composable
internal fun DeviceZones(strap: StrapWorkout, devices: DeviceHeart, workouts: List<FitifyWorkout>, edges: List<Int>) {
    val spans = Effort.merge(workouts.map { it.start to it.start + it.minutes * 60_000L })
    val s = Effort.Result(Effort.zoneMinutes(devices.strap, spans, edges))
    val w = devices.watch.takeIf { it.size > 1 }?.let { Effort.Result(Effort.zoneMinutes(it, spans, edges)) }
    val names = listOf("Light", "Moderate", "Vigorous", "Hard", "Very hard")
    Text("Time in zones and effort", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
    DeviceRow("Minutes", "Strap", "Watch", head = true)
    names.indices.reversed().forEach { i -> DeviceRow(names[i], "${s.minutes[i]}", w?.minutes?.get(i)?.toString(), color = HealthColors.titleColor) }
    DeviceRow("Effort points", "${s.points}", w?.points?.toString())
    if (strap.parts.size > 1) strap.parts.forEach { p ->
        Column(Modifier.fillMaxWidth().padding(top = Space.m).semantics(mergeDescendants = true) { }) {
            Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            Text(if (p.average == null) "The strap heard none of it." else "Strap: average ${p.average}, highest ${p.highest} bpm" + if (p.heardMin < p.minutes) ", ${p.heardMin} of ${p.minutes} min" else "",
                color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 22.sp)
        }
    }
    strap.recovery?.let { Text(StrapWorkout.recoveryWords(it), color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = Space.s)) }
    Text("Harder minutes count for more." + if (strap.mostlyStrap) " The strap's heart rate is the one kept for your week." else " The strap heard ${strap.heardMin} of ${strap.totalMin} minutes, so its figures are low.",
        color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Space.s))
}
