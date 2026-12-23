package com.pulsehrv.app.mobile.ui.today

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.data.NextStepStore
import com.pulsehrv.app.mobile.ui.FakeReadings
import com.pulsehrv.app.mobile.ui.FakeReports
import com.pulsehrv.app.mobile.ui.idle
import com.pulsehrv.app.mobile.ui.testContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TodayViewModelTest {

    private val hour = 3_600_000L
    private val today = ReadingTrends.dayStart(System.currentTimeMillis())
    private val now = today + 15 * hour
    private val yesterday = MeasurementSession(id = "y", timestamp = today - 2 * hour, rmssdStandard = 40f)
    private val morning = MeasurementSession(id = "m", timestamp = today + 8 * hour, rmssdStandard = 45f)
    private val noon = MeasurementSession(id = "n", timestamp = today + 12 * hour, rmssdStandard = 50f)
    private val workout = MeasurementSession(id = "e", timestamp = today + 13 * hour, triggerType = "EXERCISE", rmssdStandard = 10f)

    private class FakeNextStep : NextStepStore {
        override val handledLowId = MutableStateFlow<String?>(null)
        override fun handled(readingId: String) { handledLowId.value = readingId }
    }

    @Test fun todayIsRestReadingsOfTheCalendarDay_newestFirst() {
        val vm = TodayViewModel(FakeReadings(listOf(yesterday, morning, workout, noon)), FakeReports(), FakeNextStep()) { now }
        assertEquals(listOf("n", "m"), vm.state.value.summary.readings.map { it.id })
        assertEquals("n", vm.state.value.summary.main?.id)
    }

    @Test fun stateFollowsReadingsAndHandledNextStep() {
        val past = (1..8).map { MeasurementSession(id = "p$it", timestamp = today - it * 24 * hour + 12 * hour, rmssdStandard = 60f, heartRateAvg = 60) }
        val repo = FakeReadings(past + noon)
        val vm = TodayViewModel(repo, FakeReports(), FakeNextStep()) { now }
        val watcher = CoroutineScope(Dispatchers.Main.immediate).apply { launch { vm.state.collect {} } }
        idle()
        assertEquals("n", vm.state.value.summary.lowReading?.id)
        vm.nextStepHandled("n"); idle()
        assertNull(vm.state.value.summary.lowReading)
        repo.delete("n"); idle()
        assertEquals(emptyList<String>(), vm.state.value.summary.readings.map { it.id })
        watcher.cancel()
    }

    @Test fun actionsGoToHealthConnectAndPdf() {
        val repo = FakeReadings(listOf(morning, noon))
        val reports = FakeReports()
        val vm = TodayViewModel(repo, reports, FakeNextStep()) { now }
        vm.onShown(); idle()
        vm.shareReadingPdf(testContext(), noon)
        assertEquals(1, repo.healthConnectRefreshes)
        assertEquals(listOf("reading:n"), reports.shared)
    }
}
