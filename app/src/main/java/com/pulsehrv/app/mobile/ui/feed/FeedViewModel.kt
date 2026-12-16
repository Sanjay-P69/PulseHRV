package com.pulsehrv.app.mobile.ui.feed

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pulsehrv.app.mobile.ExerciseSession
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.TelemetryPacket
import com.pulsehrv.app.mobile.data.AppReadingsRepository
import com.pulsehrv.app.mobile.data.PdfReportExporter
import com.pulsehrv.app.mobile.data.ReadingsRepository
import com.pulsehrv.app.mobile.data.ReportExporter
import com.pulsehrv.app.mobile.data.TelemetryWatchLink
import com.pulsehrv.app.mobile.data.WatchLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Feed (home) tab shows about saved readings. */
data class FeedUiState(
    val baseline: ReadingInsights.Baseline,
    /** Newest rest reading (exercise segments left out), for the score card. */
    val lastReading: MeasurementSession?,
    /** Today's rest readings, newest first. */
    val todayReadings: List<MeasurementSession>,
    val todayExercise: List<ExerciseSession>,
    val allSessions: List<MeasurementSession>,
    val briefing: ReadingInsights.Briefing,
    /** Health Connect workouts and the user's body data, for the exercise card. */
    val workouts: List<HealthConnectRepository.Workout> = emptyList(),
    val userProfile: UserProfile = UserProfile(null, null, null, null),
    /** Last night, for the morning readiness card; null until there is a night reading or Samsung sleep. */
    val lastNight: com.pulsehrv.app.mobile.insights.NightInsight.Summary? = null
)

/** Builds the Feed state from all saved readings ("today" = the calendar day of [now]). */
fun feedUiState(sessions: List<MeasurementSession>, now: Long = System.currentTimeMillis()): FeedUiState {
    val dayStart = ReadingTrends.dayStart(now)
    val dayEnd = java.util.Calendar.getInstance().apply { timeInMillis = dayStart; add(java.util.Calendar.DAY_OF_YEAR, 1) }.timeInMillis
    val todayAll = sessions.filter { it.timestamp in dayStart until dayEnd }
    // Exercise-mode segments get their own summary card and stay out of the rest-reading views.
    val today = todayAll.filter { !it.isExercise }.sortedByDescending { it.timestamp }
    val baseline = ReadingInsights.baseline(sessions, now)
    return FeedUiState(
        baseline = baseline,
        lastReading = sessions.filter { !it.isExercise }.maxByOrNull { it.timestamp },
        todayReadings = today,
        todayExercise = ExerciseSession.fromSessions(todayAll),
        allSessions = sessions,
        briefing = ReadingInsights.dailyBriefing(today, sessions, baseline, now)
    )
}

/**
 * The Feed tab's data and actions. The screen draws [state] and calls these functions; it never
 * touches the readings store, Health Connect, the watch or the PDF maker itself.
 */
class FeedViewModel(
    private val readings: ReadingsRepository,
    private val watch: WatchLink,
    private val reports: ReportExporter,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {

    /** The calendar day, checked every minute so "today" moves on at midnight. */
    private val day = flow {
        while (true) { emit(ReadingTrends.dayStart(now())); delay(60_000L) }
    }.distinctUntilChanged()

    // Sleep or workouts arriving from Health Connect change the summary text, so they rebuild the state too.
    // Runs only while the Feed is on screen (the minute check stops 5 s after it leaves).
    val state: StateFlow<FeedUiState> = combine(readings.sessions, readings.sleep, readings.workouts, readings.healthProfile, day) { sessions, sleep, workouts, profile, _ ->
        val base = feedUiState(sessions, now())
        val night = com.pulsehrv.app.mobile.ui.insight.nightSummary(
            com.pulsehrv.app.mobile.ui.insight.InsightUiState(sessions, base.baseline, emptyList(), sleep = sleep),
            com.pulsehrv.app.mobile.ReadingTrends.dayStart(now())
        ).takeIf { it.goodCount > 0 || it.sleep != null }
        base.copy(workouts = workouts, userProfile = readings.userProfile(profile), lastNight = night)
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000L),
        feedUiState(readings.sessions.value, now()).copy(
            workouts = readings.workouts.value, userProfile = readings.userProfile(readings.healthProfile.value)
        )
    )


    /** Call each time the tab opens: fetches the latest sleep and workouts from Health Connect. */
    fun onShown() { viewModelScope.launch { readings.refreshHealthConnect() } }

    // Actions use the readings on screen ([state] is live whenever the Feed is shown), so a delete
    // confirmed or a PDF made just after midnight still acts on the day the user was looking at.

    /** Deletes the selected readings shown under "Today's readings" (no undo; the screen asks first). */
    fun deleteReadings(ids: Set<String>) =
        state.value.todayReadings.filter { it.id in ids }.forEach { readings.delete(it.id) }

    fun shareDayPdf(screen: Context, packet: TelemetryPacket) = reports.shareDay(screen, state.value.todayReadings, packet)
    fun shareReadingPdf(screen: Context, session: MeasurementSession) = reports.shareReading(screen, session)
    fun startExercise() = watch.setExercise(true)
    fun stopExercise() = watch.setExercise(false)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                FeedViewModel(AppReadingsRepository(app), TelemetryWatchLink(app), PdfReportExporter())
            }
        }
    }
}
