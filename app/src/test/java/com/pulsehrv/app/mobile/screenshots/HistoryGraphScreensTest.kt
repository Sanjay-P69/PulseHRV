package com.pulsehrv.app.mobile.screenshots

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.PulseHrvTheme
import com.pulsehrv.app.mobile.fitify.FitifyExercise
import com.pulsehrv.app.mobile.fitify.FitifySet
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.ui.insight.*
import com.pulsehrv.app.mobile.ui.workout.WorkoutHeartGraph
import com.pulsehrv.app.mobile.workout.WorkoutDay
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sin

/** Pictures of History's heart-rate graphs and its drop-down. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-night-xxhdpi", sdk = [35])
class HistoryGraphScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val min = 60_000L

    private fun shot(name: String, content: @Composable () -> Unit) {
        java.io.File("build/screenshots").mkdirs()
        compose.setContent {
            PulseHrvTheme {
                Surface(color = HealthColors.background) { Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) { Column { content() } } }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/phone_$name.png")
    }

    @Test @Config(qualifiers = "w390dp-h1000dp-night-xxhdpi") fun dayHeartRateWithHrv() = shot("history_day_heart") {
        val now = SampleSessions.at(14)
        val day = com.pulsehrv.app.mobile.ReadingTrends.dayStart(now)
        val samples = (0..14 * 12).map { i -> day + i * 5 * min to (64 + 14 * sin(i / 9.0) + if (i in 115..122) 45.0 else 0.0).toInt() }
            .filterNot { it.first - day in (11 * 60) * min..(12 * 60) * min }
        val state = SampleSessions.todayState(upToHour = 14)
        DayHeartCard(samples, day, now, listOf(Doing(day, day + 370 * min, "Asleep")), listOf(Doing(day + 575 * min, day + 612 * min, "Strength Sets")), emptyList(),
            state.allSessions.filter { it.timestamp >= day && !it.isLowQuality }, state.baseline,
            moved = com.pulsehrv.app.mobile.insights.Movement.Day(6420, 8, listOf(com.pulsehrv.app.mobile.insights.Movement.Slice(day + 780 * min, day + 810 * min, 2650))), skips = listOf(day + 663 * min to "CHARGING"))
    }

    /** Opens at the last reading, so the charging gap and the walk before it are in view. */
    @Test fun dayHeartRateWithoutTheWatch() = shot("history_day_heart_gap") {
        val now = SampleSessions.at(14); val day = com.pulsehrv.app.mobile.ReadingTrends.dayStart(now)
        val samples = (0..14 * 12).map { i -> day + i * 5 * min to (66 + 9 * sin(i / 9.0) + if (i in 150..159) 22.0 else 0.0).toInt() }.filterNot { it.first - day in 610 * min..700 * min }
        val state = SampleSessions.todayState(upToHour = 14)
        DayHeartCard(samples, day, now, emptyList(), emptyList(), emptyList(), state.allSessions.filter { it.timestamp >= day && !it.isLowQuality }, state.baseline, bare = true,
            moved = com.pulsehrv.app.mobile.insights.Movement.Day(6420, 8, listOf(com.pulsehrv.app.mobile.insights.Movement.Slice(day + 750 * min, day + 800 * min, 4650))), skips = listOf(day + 663 * min to "CHARGING"))
    }

    @Test @Config(qualifiers = "w390dp-h1000dp-night-xxhdpi") fun workoutHeartRate() = shot("workout_heart") {
        val start = SampleSessions.at(9)
        val names = listOf("Warm-up march", "Bridges", "Superman", "Bird Dog", "Chair Squats", "Forward Fold")
        val w = FitifyWorkout(start, "Strength", 20, 120, names.mapIndexed { i, n -> FitifyExercise(n, List(if (i == 0 || i == names.lastIndex) 1 else 3) { FitifySet(12, false) }) }, names.size)
        val samples = (0..80).map { start + it * 15_000L to (110 + 25 * sin(it / 6.0) + it / 8).toInt() }
        val heart = WorkoutDay.of(listOf(w), emptyMap(), samples, 58).heart!!
        WorkoutHeartGraph(heart, listOf(w))
    }

    @Test @Config(qualifiers = "w390dp-h1000dp-night-xxhdpi") fun breathingHeartCard() = shot("breathing_heart") {
        val at = SampleSessions.at(9)
        val line = (0..119).map { listOf(it * 3, 70 + listOf(1, 6, 2, -3)[it % 4], if (it % 4 < 2) 1 else 0) }
        val r = com.pulsehrv.app.mobile.pranayama.PracticeRecord("before_sleep", 30, 360, 4.0, null, at, true, "Long Out-breath", 74, 66, line, 120, 240)
        BreathingHeartCard(r, line.map { at + it[0] * 1000L to it[1] })
    }

    @Test @Config(qualifiers = "w390dp-h1000dp-night-xxhdpi") fun breathingSideBySide() = shot("history_breathing_strip") {
        val at = SampleSessions.at(7)
        val line = (0..119).map { listOf(it * 3, 70 + listOf(1, 6, 2, -3)[it % 4], if (it % 4 < 2) 1 else 0) }
        fun record(t: Long, name: String, own: Boolean) = com.pulsehrv.app.mobile.pranayama.PracticeRecord("before_sleep", 30, 360, 4.0, null, t, true, name, 74, 66, if (own) line else null, 120, 240)
        val own = record(at, "Long Out-breath", true); val samsung = record(at + 12 * 60 * min, "Box Breathing", false)
        BreathingStrip(listOf(own, samsung), listOf(own to line.map { at + it[0] * 1000L to it[1] }, samsung to (0..4).map { samsung.timestamp + it * 80_000L to 72 - it }))
    }

    @Test fun compactWorkoutCard() = shot("history_exercise_card") {
        val names = listOf("Warm-up march", "Bridges", "Superman", "Chair Squats")
        val w = FitifyWorkout(SampleSessions.at(9), "Strength", 20, 120, names.map { FitifyExercise(it, List(3) { FitifySet(12, false) }) }, names.size)
        com.pulsehrv.app.mobile.ui.fitify.WorkoutsCard("Exercise", listOf(w), emptyMap(), Modifier, compact = true) {}
    }

    @Test fun aSwipeOnTheGraphMovesTheChosenMoment() {
        val start = SampleSessions.at(9)
        val names = listOf("March", "Bridges", "Superman", "Stretch")
        val w = FitifyWorkout(start, "Strength", 20, 120, names.mapIndexed { i, n -> FitifyExercise(n, List(if (i == 0 || i == 3) 1 else 3) { FitifySet(12, false) }) }, 4)
        val heart = WorkoutDay.of(listOf(w), emptyMap(), (0..80).map { start + it * 15_000L to 100 + it / 2 }, 58).heart!!
        compose.setContent { PulseHrvTheme { Column(Modifier.verticalScroll(rememberScrollState())) { WorkoutHeartGraph(heart, listOf(w)) } } }
        val graph = compose.onNodeWithContentDescription("Heart rate from", substring = true)
        fun said() = graph.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        val first = said()
        graph.performTouchInput { swipeLeft(startX = right - 10f, endX = right - 600f) }; compose.waitForIdle()
        org.junit.Assert.assertTrue("the reading follows the finger: ${said()}", said() != first)
        // The whole workout fits the screen, so there is nothing to scroll.
        org.junit.Assert.assertTrue(SemanticsProperties.HorizontalScrollAxisRange !in graph.fetchSemanticsNode().config)
        compose.onNodeWithContentDescription("Slide along the graph").assertDoesNotExist()
    }
    private fun sleepReport(): Pair<com.pulsehrv.app.mobile.insights.SleepReport, com.pulsehrv.app.mobile.insights.NightInsight.Summary> {
        val today = com.pulsehrv.app.mobile.ReadingTrends.dayStart(SampleSessions.at(9))
        val names = listOf("Light", "Deep", "Light", "REM", "Awake", "Light", "Deep", "Light", "REM", "Awake", "Light", "REM")
        val sleep = (0..13).map { k ->
            val start = today - k * 24 * 60 * min + (80 - k % 5 * 20) * min
            val stages = names.mapIndexed { i, n -> com.pulsehrv.app.mobile.HealthConnectRepository.Stage(start + i * 29 * min, start + i * 29 * min + (if (n == "Awake") 6 else 29) * min, n) }
            com.pulsehrv.app.mobile.HealthConnectRepository.Sleep(start, start + (348 - k % 3 * 25) * min, mapOf("Deep" to 58L, "REM" to 87L, "Light" to 160L, "Awake" to 12L), 2, stages)
        }
        val heart = sleep.associate { n -> n.start to (0..(n.durationMin / 2).toInt()).map { n.start + it * 2 * min to (66 - it / 25 + 7 * sin(it / 7.0)).toInt() } }
        val report = com.pulsehrv.app.mobile.insights.SleepReport.of(today, sleep, heart, 58)!!
        val state = SampleSessions.todayState(upToHour = 14)
        val points = listOf(43f, 46f, 50f, 62f, 66f, 49f).mapIndexed { i, v -> com.pulsehrv.app.mobile.insights.NightInsight.Point(report.night.start + (37 + i * 60) * min, v, 58, 100f, 30, false) }
        return report to com.pulsehrv.app.mobile.insights.nightSummary(state.allSessions, state.baseline, sleep, today).copy(points = points, avgRmssd = 53f)
    }

    @Test @Config(qualifiers = "w390dp-h3600dp-night-xxhdpi") fun sleepReportCards() = shot("sleep_report") {
        val (r, n) = sleepReport()
        com.pulsehrv.app.mobile.ui.sleep.SleepReportCards(r, n, 25) {}
    }

    @Test @Config(qualifiers = "w390dp-h1400dp-notnight-xxhdpi") fun sleepGraphLight() = shot("sleep_report_light") {
        val (r, n) = sleepReport()
        com.pulsehrv.app.mobile.ui.sleep.SleepReportCards(r, n, 25) {}
    }

    @Test @Config(qualifiers = "w390dp-h1100dp-night-xxhdpi") fun sleepGraphWithoutTheFirstHeartRate() = shot("sleep_no_heart_data") {
        val (r, n) = sleepReport()
        com.pulsehrv.app.mobile.ui.sleep.SleepCard("Stages, heart and HRV") { com.pulsehrv.app.mobile.ui.sleep.SleepGraph(r.night, r.heart.filter { it.first > r.night.start + 46 * min }, n.points.takeLast(2)) }
    }

    @Test @Config(qualifiers = "w390dp-h1100dp-night-xxhdpi") fun polarPage() = shot("polar_data") { Box(Modifier.height(760.dp)) {
        val t = SampleSessions.at(9)
        val s = com.pulsehrv.app.mobile.strap.StrapSession(t, t + 37 * min, "Memory", emptyList())
        val night = com.pulsehrv.app.mobile.strap.StrapSession(t - 11 * 60 * min, t - 2 * 60 * min, "Night", emptyList(), memory = true)
        com.pulsehrv.app.mobile.ui.strap.PolarContent(listOf(
            com.pulsehrv.app.mobile.ui.strap.PolarItem(night, null, "Night, strap memory", "Night", listOf("HRV ms" to "36", "Average bpm" to "65", "Lowest bpm" to "53")),
            com.pulsehrv.app.mobile.ui.strap.PolarItem(s, null, "Exercise", "Exercise", listOf("Average bpm" to "129", "Highest bpm" to "161", "Effort" to "112"))), {}, {}, extras = {})
        }
    }

    /** With a strap night saved, its figures and line stand beside the watch's. */
    @Test @Config(qualifiers = "w390dp-h1500dp-night-xxhdpi") fun sleepReportWithStrap() {
        java.io.File("build/screenshots").mkdirs()
        val (r, n) = sleepReport()
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        var ms = 0L
        val beats = mutableListOf<com.pulsehrv.app.RawIbi>(); val seconds = mutableListOf<Int>()
        while (ms < r.night.end - r.night.start) {
            val i = beats.size
            val ibi = (1010 + 60 * sin(ms / 3_000_000.0) + 25 * sin(i / 2.0)).toInt()
            ms += ibi; beats += com.pulsehrv.app.RawIbi(i, ibi); seconds += (ms / 1000).toInt()
        }
        com.pulsehrv.app.mobile.strap.StrapBeats.save(context, r.night.start, "Night", beats, seconds, endAt = r.night.end)
        val led = n.copy(strapLed = true, avgRmssd = 34f, lowestHr = 51, watchRmssd = 53f, watchLowestHr = 53)
        compose.setContent { PulseHrvTheme { Surface(color = HealthColors.background) { Column { com.pulsehrv.app.mobile.ui.sleep.SleepReportCards(r, led, 25) {} } } } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Strap caught", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/phone_sleep_report_strap.png")
    }
    /** The morning page gives the same advice as Today, and no other. */
    @Test fun theMorningPageRepeatsTodaysAdvice() {
        val r = sleepReport().first
        val a = com.pulsehrv.app.mobile.insights.MorningAdvice.of(r, 0)
        org.junit.Assert.assertEquals("Take it easy today", a.headline)
        org.junit.Assert.assertEquals(listOf("Exercise", "This week"), a.lines.map { it.title }); org.junit.Assert.assertEquals("Easy", a.lines[0].tag)
        org.junit.Assert.assertEquals("Good to go today", com.pulsehrv.app.mobile.insights.MorningAdvice.of(r, 2).headline)
    }

    @Test @Config(qualifiers = "w390dp-h1600dp-night-xxhdpi") fun morningPage() = shot("sleep_morning") {
        val r = sleepReport().first
        com.pulsehrv.app.mobile.ui.sleep.MorningCards(r, (0..150).map { r.night.end - 120 * min + it * 2 * min to (62 + it / 12 + 4 * sin(it / 5.0)).toInt() },
            listOf(r.night.end + 40 * min to r.night.end + 70 * min))
    }

    @Test fun breathLineStopsWithTheLastSet() = shot("breath_end") {
        val practice = com.pulsehrv.app.mobile.pranayama.PranayamaCatalog.byId("before_sleep")!!
        val phases = com.pulsehrv.app.mobile.pranayama.BreathTimeline.build(com.pulsehrv.app.mobile.pranayama.SessionConfig(practice))
        com.pulsehrv.app.mobile.ui.pranayama.BreathWave(phases, phases.last().endSec - 6, paused = false, Modifier.height(320.dp))
    }

    @Test @Config(qualifiers = "w390dp-h1900dp-night-xxhdpi") fun weekAll() {
        java.io.File("build/screenshots").mkdirs()
        val now = SampleSessions.at(14)
        val s = SampleSessions.todayState(upToHour = 14)
        compose.setContent {
            PulseHrvTheme {
                Surface(color = HealthColors.background) {
                    HistoryContent(InsightUiState(s.allSessions, s.baseline, emptyList()), HistoryView.WEEK, com.pulsehrv.app.mobile.ReadingTrends.dayStart(now), false, now, Modifier.fillMaxSize())
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/phone_history_week_all.png")
    }
}
