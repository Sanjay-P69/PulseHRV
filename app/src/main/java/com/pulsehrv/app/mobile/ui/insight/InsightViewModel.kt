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
    val workouts: List<HealthConnectRepository.Workout> = emptyList()
)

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
        briefing = ReadingInsights.dailyBriefing(dayAll, state.sessions, state.baseline, now = day + 12 * HOUR_MS),
        skips = SkippedReadings.inRange(state.skips, start, end)
    )
}

/** Samsung sleep for the night ending on [day]: the longest session ending 18:00 the day before to 14:00 on [day]. */
fun sleepFor(sleep: List<HealthConnectRepository.Sleep>, day: Long): NightInsight.SleepInfo? =
    sleep.filter { it.end in (day - 6 * HOUR_MS)..(day + 14 * HOUR_MS) }.maxByOrNull { it.durationMin }
        ?.let { NightInsight.SleepInfo(it.start, it.end, it.stages, it.awakenings) }

/** Night Insight for the night that ends on the morning of [day] (a midnight). */
fun nightSummary(state: InsightUiState, day: Long): NightInsight.Summary = NightInsight.summarize(
    day,
    state.sessions.filter { !it.isExercise }.map {
        NightInsight.Point(it.timestamp, it.rmssdStandard, it.heartRateAvg, it.baevskySi, it.stressBaevsky, it.isLowQuality)
    },
    { d -> sleepFor(state.sleep, d) },
    state.baseline.hr, state.baseline.si
)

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
    private val reports: ReportExporter
) : ViewModel() {

    val state: StateFlow<InsightUiState> = combine(readings.sessions, readings.skippedReadings, readings.sleep, readings.workouts) { s, k, sleep, workouts ->
        InsightUiState(s, ReadingInsights.baseline(s), k, sleep, workouts)
    }.stateIn(
        viewModelScope, SharingStarted.Eagerly,
        readings.sessions.value.let {
            InsightUiState(it, ReadingInsights.baseline(it), readings.skippedReadings.value, readings.sleep.value, readings.workouts.value)
        }
    )

    /** Re-reads the watch's log of skipped auto readings. */
    fun loadSkippedReadings() = readings.loadSkippedReadings()

    /** Deletes the selected readings (no undo; the screen asks first). */
    fun deleteReadings(ids: Set<String>) =
        state.value.sessions.filter { it.id in ids }.forEach { readings.delete(it.id) }

    fun shareDayPdf(screen: Context, day: InsightDay, packet: TelemetryPacket) = reports.shareDay(screen, day.dayAll, packet)
    fun shareNightPdf(screen: Context, night: NightInsight.Summary) = reports.shareNight(screen, night, state.value.sessions.filter { it.timestamp in night.windowStart until night.windowEnd })
    fun shareReadingPdf(screen: Context, session: MeasurementSession) = reports.shareReading(screen, session)
    fun sharePeriodPdf(screen: Context, days: Int) = reports.sharePeriod(screen, state.value.sessions, days)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                InsightViewModel(AppReadingsRepository(app), PdfReportExporter())
            }
        }
    }
}
