package com.pulsehrv.app.mobile.ui.insight

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.SkippedReadings
import com.pulsehrv.app.mobile.ui.FakeReadings
import com.pulsehrv.app.mobile.ui.FakeReports
import com.pulsehrv.app.mobile.ui.idle
import com.pulsehrv.app.mobile.ui.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class InsightViewModelTest {

    private val hour = 3_600_000L
    // A fixed ordinary date (no daylight-saving change nearby), so the test can't depend on the clock or time zone.
    private val day = Calendar.getInstance().apply { clear(); set(2026, Calendar.JUNE, 10) }.timeInMillis
    private val lateEvening = MeasurementSession(id = "late", timestamp = day - 1 * hour, rmssdStandard = 30f, heartRateAvg = 60, stressBaevsky = 20)
    private val night = MeasurementSession(id = "night", timestamp = day + 3 * hour, rmssdStandard = 50f, heartRateAvg = 55, stressBaevsky = 10)
    private val morning = MeasurementSession(id = "am", timestamp = day + 9 * hour, rmssdStandard = 40f, heartRateAvg = 70, stressBaevsky = 30)
    private val noonLow = MeasurementSession(id = "low", timestamp = day + 12 * hour, rmssdStandard = 5f, heartRateAvg = 99, stressBaevsky = 90, isLowQuality = true)
    private val all = listOf(lateEvening, night, morning, noonLow)
    private fun state(skips: List<SkippedReadings.Skip> = emptyList()) = InsightUiState(all, ReadingInsights.baseline(all), skips)

    @Test fun dayWindow_isSixToTen_andAveragesLeaveOutLowQuality() {
        val d = insightDay(state(), day, night = false)
        assertEquals(listOf("low", "am"), d.readings.map { it.id })
        assertEquals(1, d.goodCount)
        assertEquals(1, d.lowQualityCount)
        assertEquals(40, d.rmssdAvg)
        assertEquals(70, d.heartRateAvg)
        assertEquals(30, d.stressAvg)
        assertEquals(setOf("night", "am", "low"), d.dayAll.map { it.id }.toSet())
    }

    @Test fun nightWindow_startsAtTenTheEveningBefore() {
        val d = insightDay(state(), day, night = true)
        assertEquals(listOf("night", "late"), d.readings.map { it.id })
        assertEquals(40, d.rmssdAvg)
    }

    @Test fun emptyWindow_hasNoAverages() {
        val d = insightDay(InsightUiState(emptyList(), ReadingInsights.baseline(emptyList()), emptyList()), day, night = false)
        assertNull(d.rmssdAvg)
        assertEquals(0, d.goodCount)
    }

    @Test fun skippedReadings_onlyThoseInTheWindow() {
        val skips = listOf(SkippedReadings.Skip(day + 3 * hour, "CHARGING"), SkippedReadings.Skip(day + 10 * hour, "OFF_BODY"))
        assertEquals(listOf("OFF_BODY"), insightDay(state(skips), day, night = false).skips.map { it.reason })
    }

    @Test fun dates_lateReadingCountsForTheNextDay_todayAlwaysListed() {
        val today = Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        assertEquals(listOf(today, day), insightDates(listOf(lateEvening, morning), today))
    }

    @Test fun deleteSelected_andSharePdf() {
        val repo = FakeReadings(all)
        val reports = FakeReports()
        val vm = InsightViewModel(repo, reports)
        idle()
        vm.deleteReadings(setOf("low", "late"))
        idle()
        assertEquals(setOf("night", "am"), vm.state.value.sessions.map { it.id }.toSet())
        vm.shareReadingPdf(testContext(), morning)
        vm.sharePeriodPdf(testContext(), 30)
        vm.loadSkippedReadings()
        assertEquals(listOf("reading:am", "period:30:2"), reports.shared)
        assertEquals(1, repo.skipLoads)
    }
}
