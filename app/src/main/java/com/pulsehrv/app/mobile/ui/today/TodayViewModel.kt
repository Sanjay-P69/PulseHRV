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
import com.pulsehrv.app.mobile.insights.TodaySummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Today screen shows about saved readings. */
data class TodayUiState(
    val baseline: ReadingInsights.Baseline,
    val summary: TodaySummary,
    val allSessions: List<MeasurementSession>
)

/**
 * The Today screen's data and actions. The screen draws [state] and calls these functions; it never
 * touches the readings store, Health Connect, the watch or the PDF maker itself.
 */
class TodayViewModel(
    private val readings: ReadingsRepository,
    private val reports: ReportExporter,
    private val nextStep: NextStepStore,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {

    /** The calendar day, checked every minute so "today" moves on at midnight. */
    private val day = flow {
        while (true) { emit(ReadingTrends.dayStart(now())); delay(60_000L) }
    }.distinctUntilChanged()

    private fun build(sessions: List<MeasurementSession>, sleep: List<HealthConnectRepository.Sleep>, workouts: List<HealthConnectRepository.Workout>, handled: String?): TodayUiState {
        val baseline = ReadingInsights.baseline(sessions, now())
        return TodayUiState(baseline, TodaySummary.of(sessions, baseline, sleep, workouts, now(), handled), sessions)
    }

    // Sleep or workouts arriving from Health Connect rebuild the state too.
    // Runs only while the screen is shown (the minute check stops 5 s after it leaves).
    val state: StateFlow<TodayUiState> = combine(readings.sessions, readings.sleep, readings.workouts, nextStep.handledLowId, day) { sessions, sleep, workouts, handled, _ ->
        build(sessions, sleep, workouts, handled)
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
                TodayViewModel(AppReadingsRepository(app), PdfReportExporter(), PrefsNextStep(app))
            }
        }
    }
}
