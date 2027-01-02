package com.pulsehrv.app.mobile.ui.today

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.data.AppReadingsRepository
import com.pulsehrv.app.mobile.data.PdfReportExporter
import com.pulsehrv.app.mobile.data.ReadingsRepository
import com.pulsehrv.app.mobile.data.NextStepStore
import com.pulsehrv.app.mobile.data.PrefsNextStep
import com.pulsehrv.app.mobile.data.ReportExporter
import com.pulsehrv.app.mobile.insights.PracticeReadings
import com.pulsehrv.app.mobile.insights.TodayLayout
import com.pulsehrv.app.mobile.insights.TodaySummary
import com.pulsehrv.app.mobile.pranayama.PracticeData
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Everything the Today screen shows about saved readings. */
data class TodayUiState(
    val baseline: ReadingInsights.Baseline,
    val summary: TodaySummary,
    val allSessions: List<MeasurementSession>,
    /** Today's finished breathing practices. */
    val practices: List<PracticeRecord> = emptyList(),
    /** Last night's sleep with its stages over time, for the night graph. */
    val nightSleep: HealthConnectRepository.Sleep? = null,
    /** Ids of readings taken during a practice: listed, but not counted in the HRV figures. */
    val during: Set<String> = emptySet(),
    /** The start of the day these figures were worked out for. */
    val day: Long = 0L,
    /** The low reading whose breathing suggestion was already seen. */
    val handledLow: String? = null,
    /** Hourly readings the watch could not take, for the day's heart graph. */
    val skips: List<com.pulsehrv.app.mobile.SkippedReadings.Skip> = emptyList()
)

/**
 * The Today screen's data and actions. The screen draws [state] and calls these functions; it never
 * touches the readings store, Health Connect, the watch or the PDF maker itself.
 */
class TodayViewModel(
    private val readings: ReadingsRepository,
    private val reports: ReportExporter,
    private val nextStep: NextStepStore,
    /** When each workout (Fitify or Health Connect) ended. */
    private val workoutEnds: kotlinx.coroutines.flow.Flow<List<Long>> = kotlinx.coroutines.flow.flowOf(emptyList()),
    private val practices: kotlinx.coroutines.flow.StateFlow<PracticeData> = kotlinx.coroutines.flow.MutableStateFlow(PracticeData()),
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {

    fun deleteReadings(ids: Set<String>) = ids.forEach(readings::delete)

    /** The time the page is worked out for: before 1 am it is still the evening before. */
    private fun pageNow() = TodayLayout.pageTime(now())

    /** The page's day, checked every minute so "today" moves on at 1 am. */
    private val day = flow {
        while (true) { emit(ReadingTrends.dayStart(pageNow())); delay(60_000L) }
    }.distinctUntilChanged()

    private fun build(sessions: List<MeasurementSession>, sleep: List<HealthConnectRepository.Sleep>, workouts: List<HealthConnectRepository.Workout>, handled: String?,
                      skips: List<com.pulsehrv.app.mobile.SkippedReadings.Skip> = readings.skippedReadings.value, ends: List<Long> = emptyList()): TodayUiState {
        val history = practices.value.history
        // HRV taken while breathing slowly reads high: it is shown with the practice, not counted as the day's HRV.
        val during = sessions.filter { PracticeReadings.isDuring(it, history) }.map { it.id }.toSet()
        val counted = sessions.filterNot { it.id in during }
        val baseline = ReadingInsights.baseline(counted, now())
        val allEnds = ends + workouts.map { it.end }
        // The day's list still shows every reading; only the figures leave the breathing ones out.
        val listed = TodaySummary.of(sessions, baseline, sleep, workouts, pageNow(), handled, skips, allEnds)
        val rest = TodaySummary.of(counted, baseline, sleep, workouts, pageNow(), handled, skips, allEnds)
        val summary = rest
            // The top card shows the newest clear reading outside breathing; a breathing one stands in only when there is no other at all.
            .copy(main = rest.main ?: listed.main, readings = listed.readings, notTaken = listed.notTaken, afterWorkout = listed.afterWorkout)
        val today = ReadingTrends.dayStart(pageNow())
        return TodayUiState(baseline, summary, sessions,
            history.filter { it.timestamp in today until today + (24 + TodayLayout.DAY_TURNS_H) * 3_600_000L }.sortedBy { it.timestamp },
            summary.night?.let { n -> sleep.firstOrNull { it.start == n.start && it.end == n.end } },
            during, today, handled, skips)
    }

    // Sleep or workouts arriving from Health Connect rebuild the state too.
    // Runs only while the screen is shown (the minute check stops 5 s after it leaves).
    val state: StateFlow<TodayUiState> = combine(
        combine(readings.sessions, readings.sleep, readings.workouts, nextStep.handledLowId, day) { a, b, c, d, _ -> listOf(a, b, c, d) },
        readings.skippedReadings, workoutEnds, practices
    ) { v, skips, ends, _ ->
        @Suppress("UNCHECKED_CAST")
        build(v[0] as List<MeasurementSession>, v[1] as List<HealthConnectRepository.Sleep>, v[2] as List<HealthConnectRepository.Workout>, v[3] as String?, skips, ends)
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000L),
        build(readings.sessions.value, readings.sleep.value, readings.workouts.value, nextStep.handledLowId.value)
    )

    /** The next step was used or scrolled past: hide it until a newer reading is below normal. */
    fun nextStepHandled(readingId: String) = nextStep.handled(readingId)

    /** Call each time the tab opens: fetches the latest sleep and workouts from Health Connect. */
    fun onShown() { viewModelScope.launch { readings.refreshHealthConnect() } }

    fun shareReadingPdf(screen: Context, session: MeasurementSession) = reports.shareReading(screen, session)
    fun viewReadingPdf(screen: Context, session: MeasurementSession) = reports.viewReading(screen, session)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                val fitify = com.pulsehrv.app.mobile.fitify.FitifyStore(app).data
                val ends = fitify.map { d -> d.workouts.map { it.start + it.minutes * 60_000L } }
                TodayViewModel(AppReadingsRepository(app), PdfReportExporter(), PrefsNextStep(app), ends, practices = PracticeStore(app).data)
            }
        }
    }
}
