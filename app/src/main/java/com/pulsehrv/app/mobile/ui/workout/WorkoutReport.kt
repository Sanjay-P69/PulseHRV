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
import com.pulsehrv.app.mobile.data.EffortBook
import com.pulsehrv.app.mobile.data.WorkoutExtras
import com.pulsehrv.app.mobile.data.WorkoutExtrasLoader
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.Days
import com.pulsehrv.app.mobile.insights.PracticeReadings
import com.pulsehrv.app.mobile.insights.StrapWorkout
import com.pulsehrv.app.mobile.strap.StrapExercises
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.fitify.Muscles
import com.pulsehrv.app.mobile.workout.WorkoutDay
import com.pulsehrv.app.mobile.workout.Vo2Max
import com.pulsehrv.app.mobile.ui.common.FoldLine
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
    val sessions by MeasurementHistoryRepository.sessions.collectAsState()
    val age = remember { UserProfile.load(context, HealthConnectRepository.profile.value).ageYears }
    val day = remember(workouts, muscles, samples) { WorkoutDay.of(workouts, muscles, samples, age) }
    val both by produceState<kotlin.Pair<StrapWorkout, DeviceHeart>?>(null, workouts) {
        val watch = HealthConnectRepository.watchHeart(context, from - 60_000L, to + 120_000L)
        value = withContext(Dispatchers.IO) {
            val mine = com.pulsehrv.app.mobile.strap.StrapHeart.exercises(context)
            StrapWorkout.of(workouts, mine, watch)?.let { it to DeviceHeart(mine.flatMap { e -> e.times }.filter { s -> s.first in (from - 60_000L)..(to + 120_000L) }.sortedBy { s -> s.first }, watch) }
        }
    }
    val strap = both?.first
    val vo2 by produceState<Vo2Max?>(null) {
        val mornings = MeasurementHistoryRepository.sessions.value.filter { it.isMorning && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.map { it.timestamp to it.heartRateAvg }
        value = Vo2Max.pick(HealthConnectRepository.latestVo2Max(context), Vo2Max.estimate(age, mornings, System.currentTimeMillis()))
    }
    val shared by HealthConnectRepository.workouts.collectAsState()
    val extras by produceState<WorkoutExtras?>(null, workouts, shared, sessions) {
        value = withContext(Dispatchers.Default) {
            val practices = PracticeStore(context).data.value.history
            val counted = sessions.filterNot { PracticeReadings.isDuring(it, practices) }
            WorkoutExtrasLoader.load(Days.startOf(from), System.currentTimeMillis(), counted, PersonalNormal.ranges(counted, System.currentTimeMillis()), shared,
                EffortBook.of(context, FitifyStore(context).data.value.workouts)) { a, b -> HealthConnectRepository.heartRate(context, a, b) }
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        com.pulsehrv.app.mobile.MatchBars()
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
            WorkoutReport(day, muscles, backTo, onClose, onPdf = { WorkoutPdf.share(context, day, muscles, age, vo2, strap, shared.map { it.start..it.end }, extras?.week.orEmpty(), com.pulsehrv.app.mobile.report.ExerciseContext.of(context, workouts, sessions)) }, ageKnown = age != null, vo2 = vo2, extras = extras, strap = strap, devices = both?.second)
        }
    }
}

@Composable
fun WorkoutReport(day: WorkoutDay, muscles: Map<String, Muscles>, backTo: String, onBack: () -> Unit, onPdf: () -> Unit, ageKnown: Boolean = true, vo2: Vo2Max? = null,
                  /** Effort, the week and what the workout did; null while it is read. */ extras: WorkoutExtras? = null,
                  /** What the chest strap heard; null when it was not worn. */ strap: StrapWorkout? = null,
                  /** Heart rate of each device on its own, to set side by side. */ devices: DeviceHeart? = null) {
    // The way back stays put while the report scrolls.
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
    TextButton(onClick = onBack, modifier = Modifier.padding(start = Space.s, top = Space.s).heightIn(min = 48.dp)) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = HealthColors.titleColor)
        Text("  $backTo", color = HealthColors.titleColor, fontSize = TypeScale.body)
    }
    var fold by rememberSaveable { mutableStateOf("") }
    fun toggle(name: String) { fold = if (fold == name) "" else name }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Text("Workout report", color = HealthColors.titleColor, fontSize = 30.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() })
            Text("${fmt("EEEE, d MMM", day.workouts.first().start)}, from ${fmt("h:mm a", day.workouts.first().start)}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
            Row(Modifier.padding(start = Space.l, end = Space.l, top = Space.l).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                val figures = listOfNotNull("Minutes" to "${day.minutes}", "Calories" to "${day.calories}", if (strap != null) null else day.heart?.let { "Average bpm" to "${it.average}" } ?: ("Workouts" to "${day.workouts.size}"))
                figures.forEachIndexed { i, (k, v) ->
                    Column(Modifier.weight(1f).clip(com.pulsehrv.app.mobile.ui.today.listShapeH(i, figures.size)).background(HealthColors.cardBackground).padding(Space.l)) {
                        Text(k, color = HealthColors.subtitleColor, fontSize = 14.sp)
                        Text(v, color = HealthColors.titleColor, fontSize = 24.sp, fontWeight = FontWeight.Medium, style = tabular)
                    }
                }
            }
            Note("From Fitify")
            if (strap != null) Box(Modifier.padding(top = Space.m)) { Card {
                DeviceRow("", "Strap", "Watch", head = true)
                DeviceRow("Average heart (bpm)", "${strap.average}", strap.watchAverage?.toString())
                DeviceRow("Highest heart (bpm)", "${strap.highest}", strap.watchHighest?.toString())
            } }
        }
        item {
            Head("Heart rate", when { strap == null -> "From watch"; strap.mostlyStrap -> "From the strap"; else -> "Strap and watch" })
            Card {
                val h = day.heart
                if (h == null) Text("No heart rate for this time. Wear the watch during workouts, and allow heart rate in Settings, Health and profile, Sleep and workouts.", color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 22.sp)
                else HeartPart(h, ageKnown, day.workouts, devices?.watch.orEmpty())
            }
        }
        val zones = day.heart?.zones
        if (strap != null && devices != null && zones != null) item {
            Box(Modifier.padding(top = Space.l)) { Card { DeviceZones(strap, devices, day.workouts, zones.map { it.fromBpm }) } }
        }
        if (day.muscles.isNotEmpty()) item {
            FoldLine("Muscles worked", "${day.muscles.maxBy { it.second }.first} most", fold == "muscles", { toggle("muscles") }, Modifier.padding(start = Space.l, end = Space.l, top = Space.l)) {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) { Column(Modifier.padding(20.dp)) {
                    BodyMap(day.muscles.toMap(), Modifier.fillMaxWidth())
                    day.muscles.forEach { (m, lv) ->
                        Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                            Text(m, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { k -> Box(Modifier.size(width = 24.dp, height = 10.dp).clip(RoundedCornerShape(3.dp)).background(if (k < lv) HealthColors.muscle(lv) else HealthColors.track)) } }
                            Text("$lv of 5", color = HealthColors.titleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.padding(start = Space.m))
                        }
                    }
                    Text("1 light, 5 most. All strength exercises of the day added together. Stretches are not counted.", color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Space.m))
                } }
            }
        }
        item {
            FoldLine("Effort and fitness", vo2?.let { "VO2 ${it.shown}" } ?: "", fold == "effort", { toggle("effort") }, Modifier.padding(horizontal = Space.l)) {
                if (extras == null) Text("Reading your last 30 days…", color = HealthColors.bodyColor, fontSize = TypeScale.body)
                else EffortCard(extras, Days.date(day.workouts.first().start).dayOfWeek.value - 1, Modifier)
                if (extras != null && hasEffect(extras)) { Text("Effect on you", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = Space.l, bottom = Space.s).semantics { heading() }); EffectCards(extras, Modifier) }
                if (vo2 != null) { Text("Fitness, VO2 max", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = Space.l, bottom = Space.s).semantics { heading() }); com.pulsehrv.app.mobile.ui.common.PageCard { FitnessPart(vo2) } }
            }
        }
        item {
            FoldLine("Exercises", "${day.workouts.sumOf { it.exercises.size }}", fold == "exercises", { toggle("exercises") }, Modifier.padding(horizontal = Space.l)) {
                Text("From Fitify", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                day.workouts.forEach { w -> WorkoutBlock(w, muscles) }
            }
        }
    }
    Button(onClick = onPdf, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s).fillMaxWidth().heightIn(min = 56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
        Icon(Icons.Outlined.FileDownload, null); Text("  Download PDF", fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
    }
    }
}

@Composable
private fun FitnessPart(v: Vo2Max) {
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
private fun HeartPart(h: WorkoutDay.Heart, ageKnown: Boolean, workouts: List<FitifyWorkout>, watch: List<kotlin.Pair<Long, Int>>) {
    WorkoutHeartGraph(h, workouts, watch)
    if (!ageKnown) Text("Zones use age 40. Enter your age in Settings for your own zones.", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(top = Space.m))
}

@Composable
private fun WorkoutBlock(w: FitifyWorkout, muscles: Map<String, Muscles>) {
    var open by rememberSaveable(w.key) { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 1.dp)) {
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
