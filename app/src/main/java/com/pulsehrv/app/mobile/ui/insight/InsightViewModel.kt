package com.pulsehrv.app.mobile.ui.insight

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
import com.pulsehrv.app.mobile.SkippedReadings
import com.pulsehrv.app.mobile.TelemetryPacket
import com.pulsehrv.app.mobile.data.AppReadingsRepository
import com.pulsehrv.app.mobile.data.PdfReportExporter
import com.pulsehrv.app.mobile.data.ReadingsRepository
import com.pulsehrv.app.mobile.data.ReportExporter
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.PracticeReadings
import com.pulsehrv.app.mobile.pranayama.PracticeData
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.insights.nightSummary
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar
import kotlin.math.roundToInt

private const val HOUR_MS = 60 * 60 * 1000L

data class InsightUiState(
    val sessions: List<MeasurementSession>,
    val baseline: ReadingInsights.Baseline,
    val skips: List<SkippedReadings.Skip>,
    /** From Health Connect, for the Trends reports. */
    val sleep: List<HealthConnectRepository.Sleep> = emptyList(),
    val workouts: List<HealthConnectRepository.Workout> = emptyList(),
    /** Taken while breathing slowly: listed and can be opened, but never counted (HRV reads high then). */
    val during: List<MeasurementSession> = emptyList()
) {
    /** Every reading, for lists and for opening or deleting one. */
    val listed: List<MeasurementSession> get() = sessions + during

    companion object {
        /** Splits off the readings taken during a practice, as Today does, before anything is averaged. */
        fun of(all: List<MeasurementSession>, skips: List<SkippedReadings.Skip>, sleep: List<HealthConnectRepository.Sleep>,
               workouts: List<HealthConnectRepository.Workout>, practices: List<PracticeRecord>): InsightUiState {
            val (during, counted) = all.partition { PracticeReadings.isDuring(it, practices) }
            return InsightUiState(counted, ReadingInsights.baseline(counted), skips, sleep, workouts, during)
        }
    }
}

/** What the Days view shows for one date and half (day or night before). */
data class InsightDay(
    val windowStart: Long,
    val windowEnd: Long,
    /** Readings in the window, newest first (low-quality ones included). */
    val readings: List<MeasurementSession>,
    val goodCount: Int,
    val lowQualityCount: Int,
    /** Averages of the good-quality readings; null when there are none. */
    val rmssdAvg: Int?,
    val heartRateAvg: Int?,
    val stressAvg: Int?,
    /** Every reading of the calendar day, for the day PDF. */
    val dayAll: List<MeasurementSession>,
    val briefing: ReadingInsights.Briefing,
    val skips: List<SkippedReadings.Skip>
)

/**
 * Day = 06:00–22:00 of [day]. Night = 22:00 the evening before to 06:00 of [day].
 * [day] is a midnight from [insightDates].
 */
fun insightDay(state: InsightUiState, day: Long, night: Boolean): InsightDay {
    val start = if (night) day - 2 * HOUR_MS else day + 6 * HOUR_MS
    val end = if (night) day + 6 * HOUR_MS else day + 22 * HOUR_MS
    val inWindow = state.sessions.filter { it.timestamp in start until end }.sortedByDescending { it.timestamp }
    val good = inWindow.filter { !it.isLowQuality }
    val dayAll = state.sessions.filter { it.timestamp in day until day + 24 * HOUR_MS }
    fun avg(sel: (MeasurementSession) -> Double) = if (good.isEmpty()) null else good.map(sel).average().roundToInt()
    return InsightDay(
        windowStart = start, windowEnd = end,
        readings = inWindow,
        goodCount = good.size,
        lowQualityCount = inWindow.size - good.size,
        rmssdAvg = avg { it.rmssdStandard.toDouble() },
        heartRateAvg = avg { it.heartRateAvg.toDouble() },
        stressAvg = avg { it.stressBaevsky.toDouble() },
        dayAll = dayAll,
        briefing = ReadingInsights.dailyBriefing(dayAll, nightSummary(state, day), state.baseline, now = day + 12 * HOUR_MS),
        skips = SkippedReadings.inRange(state.skips, start, end)
    )
}

fun nightSummary(state: InsightUiState, day: Long): NightInsight.Summary = nightSummary(state.sessions, state.baseline, state.sleep, day)

/** Dates (midnights, newest first) that have any reading, plus [today]. A reading after 22:00 belongs to the next day's night. */
fun insightDates(sessions: List<MeasurementSession>, today: Long): List<Long> =
    (sessions.map { s ->
        val h = Calendar.getInstance().apply { timeInMillis = s.timestamp }.get(Calendar.HOUR_OF_DAY)
        if (h >= 22) ReadingTrends.dayStart(s.timestamp + 3 * HOUR_MS) else ReadingTrends.dayStart(s.timestamp)
    } + today).distinct().sortedDescending()

/**
 * The Insights tab's data and actions. The screen keeps only what the user picked (date, day/night,
 * selection) and draws [state] through [insightDay]; it never touches storage or the PDF maker.
 */
class InsightViewModel(
    private val readings: ReadingsRepository,
    private val reports: ReportExporter,
    private val practices: StateFlow<PracticeData> = MutableStateFlow(PracticeData())
) : ViewModel() {

    val state: StateFlow<InsightUiState> = combine(readings.sessions, readings.skippedReadings, readings.sleep, readings.workouts, practices) { s, k, sleep, workouts, p ->
        InsightUiState.of(s, k, sleep, workouts, p.history)
    }.stateIn(
        viewModelScope, SharingStarted.Eagerly,
        InsightUiState.of(readings.sessions.value, readings.skippedReadings.value, readings.sleep.value, readings.workouts.value, practices.value.history)
    )

    /** Re-reads the watch's log of skipped auto readings. */
    fun loadSkippedReadings() = readings.loadSkippedReadings()

    /** Deletes the selected readings (no undo; the screen asks first). */
    fun deleteReadings(ids: Set<String>) =
        ids.forEach { readings.delete(it) }

    fun shareDayPdf(screen: Context, day: InsightDay, packet: TelemetryPacket) = reports.shareDay(screen, day.dayAll, packet)
    fun shareNightPdf(screen: Context, night: NightInsight.Summary) = reports.shareNight(screen, night, state.value.sessions.filter { it.timestamp in night.windowStart until night.windowEnd })
    fun shareReadingPdf(screen: Context, session: MeasurementSession) = reports.shareReading(screen, session)
    fun viewReadingPdf(screen: Context, session: MeasurementSession) = reports.viewReading(screen, session)
    private var makingLong: kotlinx.coroutines.Job? = null
    /** The longer reports take a while, so they outlive the page and a second tap does not start another. */
    internal fun shareLongPdf(screen: Context, report: LongReport) {
        if (makingLong?.isActive == true) return
        android.widget.Toast.makeText(screen, "Making the report\u2026", android.widget.Toast.LENGTH_SHORT).show()
        val sessions = state.value.sessions
        makingLong = viewModelScope.launch {
            when (report) {
                LongReport.SLEEP_30 -> com.pulsehrv.app.mobile.report.SleepPeriodPdf.share(screen, sessions, 30)
                LongReport.SLEEP_60 -> com.pulsehrv.app.mobile.report.SleepPeriodPdf.share(screen, sessions, 60)
                LongReport.EXERCISE -> com.pulsehrv.app.mobile.report.ExercisePeriodPdf.share(screen, sessions)
            }
        }
    }
    fun sharePeriodPdf(screen: Context, days: Int) = reports.sharePeriod(screen, state.value.sessions, days)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                InsightViewModel(AppReadingsRepository(app), PdfReportExporter(), PracticeStore(app).data)
            }
        }
    }
}
