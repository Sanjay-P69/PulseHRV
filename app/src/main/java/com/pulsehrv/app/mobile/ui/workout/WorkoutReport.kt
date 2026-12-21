package com.pulsehrv.app.mobile.ui.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.fitify.Muscles
import com.pulsehrv.app.mobile.workout.WorkoutDay
import com.pulsehrv.app.mobile.workout.Vo2Max
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmt(p: String, t: Long) = SimpleDateFormat(p, Locale.getDefault()).format(Date(t))
private val tabular = TextStyle(fontFeatureSettings = "tnum")

/** The workout report, over the whole screen. Heart rate is read from Health Connect when it opens. */
@Composable
fun WorkoutReportDialog(workouts: List<FitifyWorkout>, muscles: Map<String, Muscles>, backTo: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val from = workouts.minOf { it.start }; val to = workouts.maxOf { it.start + it.minutes * 60_000L }
    val samples by produceState(emptyList<kotlin.Pair<Long, Int>>(), from, to) { value = HealthConnectRepository.heartRate(context, from - 60_000L, to + 120_000L) }
    val age = remember { UserProfile.load(context, HealthConnectRepository.profile.value).ageYears }
    val day = remember(workouts, muscles, samples) { WorkoutDay.of(workouts, muscles, samples, age) }
    val vo2 by produceState<Vo2Max?>(null) {
        val mornings = MeasurementHistoryRepository.sessions.value.filter { it.isMorning && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.map { it.timestamp to it.heartRateAvg }
        value = Vo2Max.pick(HealthConnectRepository.latestVo2Max(context), Vo2Max.estimate(age, mornings, System.currentTimeMillis()))
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
            WorkoutReport(day, muscles, backTo, onClose, onPdf = { WorkoutPdf.share(context, day, muscles, age, vo2) }, ageKnown = age != null, vo2 = vo2)
        }
    }
}

@Composable
fun WorkoutReport(day: WorkoutDay, muscles: Map<String, Muscles>, backTo: String, onBack: () -> Unit, onPdf: () -> Unit, ageKnown: Boolean = true, vo2: Vo2Max? = null) {
    LazyColumn(Modifier.fillMaxSize().systemBarsPadding(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            TextButton(onClick = onBack, modifier = Modifier.padding(start = Space.s, top = Space.s).heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = HealthColors.titleColor)
                Text("  $backTo", color = HealthColors.titleColor, fontSize = TypeScale.body)
            }
            Text("Workout report", color = HealthColors.titleColor, fontSize = 30.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() })
            Text("${fmt("EEEE, d MMM", day.workouts.first().start)}, from ${fmt("h:mm a", day.workouts.first().start)}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
            Row(Modifier.padding(start = Space.l, end = Space.l, top = Space.l).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                listOf("Minutes" to "${day.minutes}", "Calories" to "${day.calories}", "Workouts" to "${day.workouts.size}").forEachIndexed { i, (k, v) ->
                    Column(Modifier.weight(1f).clip(com.pulsehrv.app.mobile.ui.today.listShapeH(i, 3)).background(HealthColors.cardBackground).padding(Space.l)) {
                        Text(k, color = HealthColors.subtitleColor, fontSize = 14.sp)
                        Text(v, color = HealthColors.titleColor, fontSize = 24.sp, fontWeight = FontWeight.Medium, style = tabular)
                    }
                }
            }
            Note("From Fitify")
        }
        if (day.muscles.isNotEmpty()) item {
            Head("Muscles worked", "1 light, 5 most")
            Card {
                BodyMap(day.muscles.toMap(), Modifier.fillMaxWidth())
                day.muscles.forEach { (m, lv) ->
                    Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                        Text(m, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { k -> Box(Modifier.size(width = 24.dp, height = 10.dp).clip(RoundedCornerShape(3.dp)).background(if (k < lv) HealthColors.muscle(lv) else HealthColors.track)) } }
                        Text("$lv of 5", color = HealthColors.titleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.padding(start = Space.m))
                    }
                }
                Text("All strength exercises of the day added together. Stretches are not counted.", color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Space.m))
            }
        }
        item {
            Head("Heart rate", "From Samsung")
            Card {
                val h = day.heart
                if (h == null) Text("No heart rate for this time. Wear the watch during workouts, and allow heart rate in Settings, Health Connect.", color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 22.sp)
                else HeartPart(h, ageKnown)
            }
        }
        item {
            Head("Fitness", "VO2 max")
            Card { FitnessPart(vo2) }
        }
        item { Head("Exercises", "From Fitify") }
        day.workouts.forEachIndexed { i, w -> item(key = w.key) { WorkoutBlock(w, muscles, startOpen = i == day.workouts.indices.maxByOrNull { day.workouts[it].exercises.size }) } }
        item {
            Button(onClick = onPdf, modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.xl).fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
                Icon(Icons.Outlined.FileDownload, null); Text("  Download PDF", fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun FitnessPart(v: Vo2Max?) {
    if (v == null) {
        Text("Not enough morning readings yet. After 3 morning readings in a month, an estimate shows here.", color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 22.sp)
        return
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(v.shown, color = HealthColors.titleColor, fontSize = 32.sp, fontWeight = FontWeight.Medium, style = tabular)
        Text("  ml/kg/min", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(bottom = 4.dp))
    }
    Text(if (v.measured) "Measured ${fmt("d MMM", v.date)}, shared through Health Connect." else "Estimate from your morning pulse of ${v.restingBpm} bpm (last 30 days) and your age.",
        color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = Space.xs))
    Text(if (v.measured) "How much oxygen your body can use. Higher is fitter."
        else "How much oxygen your body can use. Higher is fitter. This is a rough guide; a measured value replaces it when one is shared.",
        color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Space.s))
}

@Composable private fun Note(t: String) = Text(t, color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(start = 20.dp, top = Space.s))

@Composable private fun Head(t: String, right: String) = Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = Space.xl, bottom = Space.s), verticalAlignment = Alignment.Bottom) {
    Text(t, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).semantics { heading() })
    Text(right, color = HealthColors.subtitleColor, fontSize = 14.sp)
}

@Composable private fun Card(content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.padding(horizontal = Space.l).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) { Column(Modifier.padding(20.dp), content = content) }

@Composable
private fun HeartPart(h: WorkoutDay.Heart, ageKnown: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
        listOf("Average" to h.average, "Highest" to h.highest).forEach { (k, v) ->
            Column { Text(k, color = HealthColors.subtitleColor, fontSize = 14.sp); Row(verticalAlignment = Alignment.Bottom) { Text("$v", color = HealthColors.titleColor, fontSize = 26.sp, fontWeight = FontWeight.Medium, style = tabular); Text(" bpm", color = HealthColors.subtitleColor, fontSize = TypeScale.body) } }
        }
    }
    val zc = HealthColors.zones; val grid = HealthColors.divider
    Canvas(Modifier.fillMaxWidth().height(120.dp).padding(top = Space.m).semantics { contentDescription = "Heart rate from ${h.samples.minOf { it.second }} to ${h.highest} bpm" }) {
        val t0 = h.samples.first().first; val t1 = h.samples.last().first.coerceAtLeast(t0 + 1)
        val lo = h.samples.minOf { it.second } - 5f; val hi = h.highest + 5f
        fun x(t: Long) = (t - t0).toFloat() / (t1 - t0) * size.width
        fun y(v: Int) = size.height - (v - lo) / (hi - lo) * size.height
        listOf(lo + 5, (lo + hi) / 2, hi - 5).forEach { drawLine(grid, Offset(0f, y(it.toInt())), Offset(size.width, y(it.toInt())), 1f) }
        h.samples.zipWithNext().forEach { (a, b) ->
            val z = h.zones.indexOfLast { a.second >= it.fromBpm }.coerceAtLeast(0)
            drawLine(zc[z], Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 2.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text(fmt("h:mm", h.samples.first().first), color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(fmt("h:mm a", h.samples.last().first), color = HealthColors.subtitleColor, fontSize = 14.sp)
    }
    Text("Time in each zone", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = Space.l, bottom = Space.s))
    val total = h.zones.sumOf { it.minutes }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        h.zones.forEachIndexed { i, z -> if (z.minutes > 0) Box(Modifier.weight(z.minutes.toFloat() / total).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(zc[i])) }
    }
    h.zones.forEachIndexed { i, z ->
        Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(zc[i])); Text("  ${z.name}", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
            Text("${z.fromBpm}–${z.toBpm} bpm", color = HealthColors.subtitleColor, fontSize = 14.sp, style = tabular, modifier = Modifier.padding(end = Space.l))
            Text("${z.minutes} min", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, style = tabular)
        }
    }
    if (!ageKnown) Text("Zones use age 40. Enter your age in Settings for your own zones.", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(top = Space.m))
}

@Composable
private fun WorkoutBlock(w: FitifyWorkout, muscles: Map<String, Muscles>, startOpen: Boolean) {
    var open by rememberSaveable(w.key) { mutableStateOf(startOpen) }
    Column(Modifier.padding(horizontal = Space.l, vertical = 1.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (open) 20.dp else 24.dp)).background(HealthColors.cardBackground).clickable { open = !open }.heightIn(min = 64.dp).padding(horizontal = Space.l, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(w.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                Text("${fmt("h:mm a", w.start)} · ${w.minutes} min · ${w.calories} cal · ${w.exercises.size} exercises", color = HealthColors.subtitleColor, fontSize = 14.sp)
            }
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Hide exercises" else "Show exercises", tint = HealthColors.subtitleColor)
        }
        if (open) w.exercises.forEach { e ->
            Column(Modifier.fillMaxWidth().padding(top = 2.dp).clip(RoundedCornerShape(8.dp)).background(HealthColors.row).padding(horizontal = Space.l, vertical = Space.m)) {
                Text(e.name, color = HealthColors.titleColor, fontSize = TypeScale.body)
                Text(e.summary, color = HealthColors.subtitleColor, fontSize = 14.sp)
                muscles[e.name]?.let { m -> Text((if (m.stretch) "Stretch: " else "") + m.levels.entries.sortedByDescending { it.value }.take(3).joinToString(" · ") { "${it.key} ${it.value}" }, color = HealthColors.subtitleColor, fontSize = 14.sp) }
            }
        }
    }
}
