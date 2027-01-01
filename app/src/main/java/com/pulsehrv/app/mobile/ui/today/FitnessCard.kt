package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.ui.insight.Dot
import com.pulsehrv.app.mobile.ui.insight.DotChart
import com.pulsehrv.app.mobile.workout.FitnessBands
import com.pulsehrv.app.mobile.workout.Vo2Max
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DAY = 86_400_000L
private fun date(t: Long) = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(t))

private data class Fitness(val latest: Vo2Max?, val history: List<Vo2Max>, val age: Int?, val male: Boolean?, val today: Int, val week: Int, val showCalories: Boolean)

/** VO2 max with its class for age and sex, how it has moved, and workout calories. */
@Composable
internal fun FitnessCard(dayStart: Long) {
    val context = LocalContext.current.applicationContext
    val sessions by MeasurementHistoryRepository.sessions.collectAsState()
    val data by produceState<Fitness?>(null, dayStart, sessions) {
        val profile = UserProfile.load(context, HealthConnectRepository.profile.value)
        val now = System.currentTimeMillis()
        val measured = HealthConnectRepository.vo2History(context, now)
        val mornings = sessions.filter { it.isMorning && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.map { it.timestamp to it.heartRateAvg }
        // Without a measured figure: the estimate as it stood at the end of each of the last eight weeks.
        val history = measured.ifEmpty { (7 downTo 0).mapNotNull { w -> Vo2Max.estimate(profile.ageYears, mornings, now - w * 7 * DAY) }.distinctBy { it.date } }
        val workouts = FitifyStore(context).data.value.workouts
        val showCalories = workouts.isNotEmpty() || com.pulsehrv.app.mobile.fitify.fitifyImportAvailable(context)
        fun burned(from: Long, list: List<FitifyWorkout> = workouts) = list.filter { it.start >= from && it.start < dayStart + DAY }.sumOf { it.calories }
        value = Fitness(history.lastOrNull(), history, profile.ageYears, profile.male, burned(dayStart), burned(dayStart - 6 * DAY), showCalories)
    }
    val f = data ?: return
    BoxCard {
        Heading("Fitness (VO2 max)")
        val v = f.latest
        if (v == null) Text("Needs three morning readings in 30 days, or a fitness test that another app shares through Health Connect.",
            color = HealthColors.titleColor, fontSize = TypeScale.body)
        else {
            val rating = FitnessBands.rate(v.value, f.age, f.male)
            Text(v.shown + (rating?.let { ", ${it.name.lowercase()}" } ?: ""), color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
            Text(if (v.measured) "Measured on ${date(v.date)}. Higher is fitter." else "Rough estimate from your morning pulse of ${v.restingBpm}. Higher is fitter.",
                color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            if (rating == null) Text("Set your age (20 to 65) and sex in Settings to see how this compares.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            else {
                Row(Modifier.fillMaxWidth().padding(top = Space.s).clearAndSetSemantics { contentDescription = "Class ${rating.index + 1} of 7, ${rating.name}" },
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    FitnessBands.names.indices.forEach { i -> Box(Modifier.weight(1f).height(if (i == rating.index) 16.dp else 8.dp).background(if (i == rating.index) HealthColors.teal else HealthColors.track)) }
                }
                Text("For ${if (f.male == true) "men" else "women"} aged ${rating.ageFrom}–${rating.ageTo}: ${rating.name} is ${rating.range(rating.index)}" +
                    (if (rating.index < FitnessBands.names.lastIndex) "; ${FitnessBands.names[rating.index + 1].lowercase()} starts at ${rating.starts[rating.index]}." else "."),
                    color = HealthColors.titleColor, fontSize = TypeScale.body)
            }
            if (f.history.size >= 2) {
                val from = f.history.first().date; val span = (f.history.last().date - from).coerceAtLeast(1L)
                DotChart(f.history.map { Dot((it.date - from).toFloat() / span, it.value.toFloat(), date(it.date)) }, null, "VO2 max", Modifier.padding(top = Space.s))
            }
        }
        if (f.showCalories) Text("Fitify workout calories: ${f.today} today, ${f.week} in 7 days.", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = Space.s))
    }
}
