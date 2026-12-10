package com.pulsehrv.app.mobile.ui.feed

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.TelemetryPacket
import com.pulsehrv.app.mobile.ui.FakeReadings
import com.pulsehrv.app.mobile.ui.FakeReports
import com.pulsehrv.app.mobile.ui.FakeWatch
import com.pulsehrv.app.mobile.ui.idle
import com.pulsehrv.app.mobile.ui.testContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FeedViewModelTest {

    private val hour = 3_600_000L
    private val today = ReadingTrends.dayStart(System.currentTimeMillis())
    private val now = today + 15 * hour
    private val yesterday = MeasurementSession(id = "y", timestamp = today - 2 * hour, rmssdStandard = 40f)
    private val morning = MeasurementSession(id = "m", timestamp = today + 8 * hour, rmssdStandard = 45f)
    private val noon = MeasurementSession(id = "n", timestamp = today + 12 * hour, rmssdStandard = 50f)
    private val workout = MeasurementSession(id = "e", timestamp = today + 13 * hour, triggerType = "EXERCISE", rmssdStandard = 10f)

    @Test fun todayIsRestReadingsOfTheCalendarDay_newestFirst() {
        val s = feedUiState(listOf(yesterday, morning, workout, noon), now)
        assertEquals(listOf("n", "m"), s.todayReadings.map { it.id })
        assertEquals("n", s.lastReading?.id)
    }

    @Test fun deleteSelected_removesOnlyTodaysSelectedReadings() {
        val repo = FakeReadings(listOf(yesterday, morning, noon))
        val vm = FeedViewModel(repo, FakeWatch(), FakeReports()) { now }
        idle()
        vm.deleteReadings(setOf("m", "y")) // "y" isn't on today's list, so it stays
        assertEquals(setOf("y", "n"), repo.sessions.value.map { it.id }.toSet())
        // While the screen watches, the state follows the store.
        val watcher = CoroutineScope(Dispatchers.Main.immediate).apply { launch { vm.state.collect {} } }
        idle()
        assertEquals(listOf("n"), vm.state.value.todayReadings.map { it.id })
        watcher.cancel()
    }

    @Test fun exerciseCard_getsWorkoutsAndBodyData() {
        val repo = FakeReadings(listOf(morning)).apply { age = 58 }
        repo.healthProfile.value = HealthConnectRepository.Profile(weightKg = 80f)
        val vm = FeedViewModel(repo, FakeWatch(), FakeReports()) { now }
        assertEquals(UserProfile(58, null, 80f, null), vm.state.value.userProfile)
        val watcher = CoroutineScope(Dispatchers.Main.immediate).apply { launch { vm.state.collect {} } }
        val walk = HealthConnectRepository.Workout(today + 9 * hour, today + 10 * hour, "WALKING", "Walk")
        repo.workouts.value = listOf(walk)
        repo.healthProfile.value = HealthConnectRepository.Profile(weightKg = 78f)
        idle()
        assertEquals(listOf(walk), vm.state.value.workouts)
        assertEquals(78f, vm.state.value.userProfile.weightKg)
        watcher.cancel()
    }

    @Test fun actionsGoToTheWatchHealthConnectAndPdf() {
        val repo = FakeReadings(listOf(morning, noon))
        val watch = FakeWatch()
        val reports = FakeReports()
        val vm = FeedViewModel(repo, watch, reports) { now }
        idle()
        vm.onShown(); idle()
        vm.startExercise(); vm.stopExercise()
        vm.shareDayPdf(testContext(), TelemetryPacket())
        vm.shareReadingPdf(testContext(), noon)
        assertEquals(1, repo.healthConnectRefreshes)
        assertEquals(listOf("exercise:true", "exercise:false"), watch.commands)
        assertEquals(listOf("day:[n, m]", "reading:n"), reports.shared)
    }
}
