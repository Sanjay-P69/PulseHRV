package com.pulsehrv.app.screenshots

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.compose.material.MaterialTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsehrv.app.ReadingScreen
import com.pulsehrv.app.ExerciseScreen
import com.pulsehrv.app.IdleWatchHomeScreen
import com.pulsehrv.app.LastReadingsScreen
import com.pulsehrv.app.NewReadingScreen
import com.pulsehrv.app.LatestScore
import com.pulsehrv.app.LocalNow
import com.pulsehrv.app.MeasurementSession
import com.pulsehrv.app.ResultScreen
import com.pulsehrv.app.RefusedScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of the watch screens for PR comments (jobs watch/base-screens/screenshots in
 * .github/workflows/build-apk.yml). Large round Wear OS screen. File names: watch_<screen>_<state>.png.
 *
 * The measuring and exercise screens animate forever, so the clock is frozen
 * (autoAdvance = false) and the first frame is drawn. The time of day shown on the screens is
 * pinned to 10:42 (LocalNow), so the pictures only change when the screens do.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w227dp-h227dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
class WatchScreensTest {

    @get:Rule
    val compose = createComposeRule()

    /** A fixed time of day today, so the "h:mm a" shown on the home screen is the same in every run. */
    private fun todayAt(hour: Int, minute: Int): Long = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, hour); set(java.util.Calendar.MINUTE, minute)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val now = todayAt(10, 42)

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { CompositionLocalProvider(LocalNow provides { now }) { MaterialTheme { content() } } }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().captureRoboImage("build/screenshots/watch_$name.png")
    }

    @Composable
    private fun homeScreen(hardwareState: String = "OK", connected: Boolean = true) =
        IdleWatchHomeScreen(connected, hardwareState, onNewReading = {}, onLastReadings = {})
    private val practice = com.pulsehrv.app.PracticeMirror.Practice("Long Out-breath", 0L, true, 220)

    private fun line(at: Long, start: Int, step: Int) = (0..7).map { at - 28_000L + it * 4_000 to start + (it % 4) * step }
    private val watchLine = line(now, 38, 3)
    private val strapLine = line(now, 42, 2)
    private fun breathing(beside: Boolean = true, paused: Boolean = false) = com.pulsehrv.app.Breathing("Exhale", 370, 600, paused, {}, {}, beside)

    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun breathingLine() = shot("breathing_line") { com.pulsehrv.app.PracticeMirror.phaseReceived("Exhale|3.0|8.0|1|1|0|0"); com.pulsehrv.app.PracticeMirrorScreen(practice.copy(paused = false, endMs = System.currentTimeMillis() + 220_000, totalSec = 600), null, {}, {}) }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun breathingPaused() = shot("breathing_paused") { com.pulsehrv.app.PracticeMirrorScreen(practice, null, {}, {}) }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun breathingHrv() = shot("breathing_hrv") { ReadingScreen(0.38f, "6:10", "Exhale", 66, watchLine, strapLine, now, breathing = breathing(beside = false)) }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun measuringWithBreathing() = shot("measuring_with_breathing") { ReadingScreen(0.4f, "1:48", "Sit still", 72, watchLine, strapLine, now, breathing = breathing(), onStop = {}) }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun measuringSmall() = shot("measuring_small") { ReadingScreen(0.4f, "1:48", "Sit still", 72, watchLine, now = now, onStop = {}) }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun measuringWithBreathing_largeText() = shot("measuring_with_breathing_large_text") {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.3f)) { ReadingScreen(0.4f, "1:48", "Sit still", 72, watchLine, strapLine, now, breathing = breathing(), onStop = {}) }
    }

    @Test fun home() = shot("home") { homeScreen() }
    @Test fun home_allowAlarms() = shot("home_allow_alarms") { IdleWatchHomeScreen(true, "OK", onAllowAlarms = {}, onNewReading = {}, onLastReadings = {}) }
    @Test fun home_charging() = shot("home_charging") { homeScreen(hardwareState = "CHARGING") }
    @Test fun home_offWrist() = shot("home_off_wrist") { homeScreen(hardwareState = "OFF_BODY") }
    @Test fun home_phoneDisconnected() = shot("home_phone_disconnected") { homeScreen(connected = false) }
    @Test fun home_largeText() = shot("home_large_text") {
        // The watch's largest text setting: lines must wrap, not run off the round edge.
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.3f)) { homeScreen(connected = false) }
    }
    @Test fun readingDetails() = shot("reading_details") { com.pulsehrv.app.ReadingDetails(com.pulsehrv.app.LatestScore.Reading(now, 42, 71, 64, 55, "MANUAL_180S")) {} }
    @Test fun newReading() = shot("new_reading") { NewReadingScreen({}, {}, {}) }
    @Test fun measuring() = shot("measuring") { ReadingScreen(0.47f, "1:35", "Sit still", 64, watchLine, now = now, onStop = {}) }
    @Test fun measuring_start() = shot("measuring_start") { ReadingScreen(0f, "3:00", "Sit still", 0, emptyList(), now = now, onStop = {}) }
    @Test fun measuring_beats() = shot("measuring_beats") { ReadingScreen(0.47f, "142", "of 300 beats", 62, watchLine, now = now, onStop = {}) }
    @Test fun measuring_weakSignal() = shot("measuring_weak_signal") { ReadingScreen(0.17f, "2:30", "Sit still", 0, emptyList(), now = now, signalWeak = true, onStop = {}) }
    @Test fun refused_charging() = shot("refused_charging") { RefusedScreen(charging = true) }
    @Test fun refused_offWrist() = shot("refused_off_wrist") { RefusedScreen(charging = false) }

    @Test fun exercise() = shot("exercise") { ExerciseScreen(coolDown = false, bpm = 132, startMs = now - 754_000L, onStop = {}) }
    @Test fun exercise_coolDown() = shot("exercise_cool_down") { ExerciseScreen(coolDown = true, bpm = 112, startMs = now - 1_500_000L, onStop = {}) }

    @Test fun result() = shot("result") { ResultScreen(MeasurementSession(energyWelltory = 72, rmssdStandard = 47f), {}, {}) }
    @Test fun result_lowQuality() = shot("result_low_quality") { ResultScreen(MeasurementSession(isLowQuality = true), {}, {}) }

    @Test fun lastReadings() = shot("last_readings") {
        LastReadingsScreen(listOf(LatestScore.Reading(todayAt(9, 40), 47), LatestScore.Reading(todayAt(7, 0), 53), LatestScore.Reading(todayAt(6, 0), 41)), null, {})
    }
    @Test fun lastReadings_empty() = shot("last_readings_empty") { LastReadingsScreen(emptyList(), todayAt(2, 0) to "CHARGING", {}) }
}