package com.pulsehrv.app.mobile.ui.common

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.ReadingContext

/** Every workout known, from the watch's apps, the strap and Fitify, as start to end. */
internal fun allWorkouts(context: Context): List<Pair<Long, Long>> =
    HealthConnectRepository.workouts.value.filter { !it.type.contains("walk", true) }.map { it.start to it.end } +
        FitifyStore(context).data.value.workouts.map { it.start to it.start + it.minutes * 60_000L }

/** For places outside the screens, such as the PDF. */
internal fun readingNote(context: Context, s: MeasurementSession) =
    ReadingContext.of(s, MeasurementHistoryRepository.sessions.value, allWorkouts(context), HealthConnectRepository.sleep.value)

@Composable
internal fun rememberReadingNote(): (MeasurementSession) -> ReadingContext.Note? {
    val context = LocalContext.current
    val workouts by HealthConnectRepository.workouts.collectAsState()
    val fitify by remember { FitifyStore(context).data }.collectAsState()
    val sleep by HealthConnectRepository.sleep.collectAsState()
    val all by MeasurementHistoryRepository.sessions.collectAsState()
    val spans = remember(workouts, fitify) { allWorkouts(context) }
    return { s -> ReadingContext.of(s, all, spans, sleep) }
}
