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
import com.pulsehrv.app.ActiveMeasurementScreen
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

    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun bothChooser() = shot("both_chooser") { com.pulsehrv.app.RunningChooser("2:40 left · 72 bpm", practice) {} }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun bothBreathing() = shot("both_breathing") { com.pulsehrv.app.PracticeMirror.phaseReceived("Exhale|3.0|8.0|1|1|0|0"); com.pulsehrv.app.PracticeMirrorScreen(practice.copy(paused = false, endMs = System.currentTimeMillis() + 220_000, totalSec = 600), null, {}, {}) }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun bothLines() = shot("both_lines") {
        val t = System.currentTimeMillis()
        val lines = com.pulsehrv.app.HrvLines.State((0..5).map { t - 30_000L + it * 6_000 to 40 + it * 3 }, (0..5).map { t - 30_000L + it * 6_000 to 36 + it * 4 }, 64, t)
        com.pulsehrv.app.PracticeLinesScreen(practice.copy(paused = false), "Exhale", 220, t, 66, lines, {}, {})
    }

    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun bothPaused() = shot("both_paused") { com.pulsehrv.app.PracticeMirrorScreen(practice, null, {}, {}) }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun bothReadingHrv() = shot("both_reading_hrv") { com.pulsehrv.app.PracticeReadingScreen(com.pulsehrv.app.LiveHrv.Values(72, 49)) {} }
    @Test @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav", sdk = [34])
    fun bothReading() = shot("both_reading") {
        ActiveMeasurementScreen(bpm = 72, remainingSec = 160, onStop = {}, other = { com.pulsehrv.app.SwitchChip(com.pulsehrv.app.Both.PRACTICE, practice, 160) {} })
    }
    @Test fun home() = shot("home") { homeScreen() }
    @Test fun home_charging() = shot("home_charging") { homeScreen(hardwareState = "CHARGING") }
    @Test fun home_offWrist() = shot("home_off_wrist") { homeScreen(hardwareState = "OFF_BODY") }
    @Test fun home_phoneDisconnected() = shot("home_phone_disconnected") { homeScreen(connected = false) }
    @Test fun home_largeText() = shot("home_large_text") {
        // The watch's largest text setting: lines must wrap, not run off the round edge.
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.3f)) { homeScreen(connected = false) }
    }
    @Test fun newReading() = shot("new_reading") { NewReadingScreen({}, {}, {}, {}) }
    @Test fun measuring() = shot("measuring") { ActiveMeasurementScreen(bpm = 64, remainingSec = 95, onStop = {}) }
    @Test fun measuring_beats() = shot("measuring_beats") { ActiveMeasurementScreen(bpm = 62, remainingSec = 300, onStop = {}, beatTarget = 300, beats = 142) }
    @Test fun measuring_weakSignal() = shot("measuring_weak_signal") { ActiveMeasurementScreen(bpm = 0, remainingSec = 150, onStop = {}, signalWeak = true) }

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