package com.pulsehrv.app.mobile.screenshots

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
            state.allSessions.filter { it.timestamp >= day && !it.isLowQuality }, state.baseline)
    }

    @Test @Config(qualifiers = "w390dp-h1000dp-night-xxhdpi") fun workoutHeartRate() = shot("workout_heart") {
        val start = SampleSessions.at(9)
        val names = listOf("Warm-up march", "Bridges", "Superman", "Bird Dog", "Chair Squats", "Forward Fold")
        val w = FitifyWorkout(start, "Strength", 20, 120, names.mapIndexed { i, n -> FitifyExercise(n, List(if (i == 0 || i == names.lastIndex) 1 else 3) { FitifySet(12, false) }) }, names.size)
        val samples = (0..80).map { start + it * 15_000L to (110 + 25 * sin(it / 6.0) + it / 8).toInt() }
        val heart = WorkoutDay.of(listOf(w), emptyMap(), samples, 58).heart!!
        WorkoutHeartGraph(heart, listOf(w))
    }

    @Test @Config(qualifiers = "w390dp-h1000dp-night-xxhdpi") fun nightHeartCard() = shot("night_heart") {
        val start = SampleSessions.at(9) - 11 * 60 * min
        val names = listOf("Awake", "Light", "Deep", "REM", "Light", "Deep", "REM", "Light", "Awake")
        val stages = names.mapIndexed { i, n -> com.pulsehrv.app.mobile.HealthConnectRepository.Stage(start + i * 50 * min, start + (i + 1) * 50 * min, n) }
        val night = com.pulsehrv.app.mobile.HealthConnectRepository.Sleep(start, start + 450 * min, mapOf("REM" to 100L, "Light" to 150L, "Deep" to 100L, "Awake" to 100L), 2, stages)
        NightHeartCard(night, (0..225).map { start + it * 2 * min to (64 + 8 * sin(it / 9.0)).toInt() }, SampleSessions.todayState(upToHour = 14).let { com.pulsehrv.app.mobile.insights.nightSummary(it.allSessions, it.baseline, emptyList(), com.pulsehrv.app.mobile.ReadingTrends.dayStart(SampleSessions.at(9))) }.copy(title = "Good recovery", text = "Sample night for the picture.", avgRmssd = 52f),
            listOf(38f, 55f, 60f, 57f, 46f).mapIndexed { i, v -> com.pulsehrv.app.mobile.insights.NightInsight.Point(start + (40 + i * 90) * min, v, 58, 100f, 30, false) }, com.pulsehrv.app.mobile.PersonalNormal.TYPICAL)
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

    @Test fun graphAndSliderShowTheSameMoment() {
        val start = SampleSessions.at(9)
        val names = listOf("March", "Bridges", "Superman", "Stretch")
        val w = FitifyWorkout(start, "Strength", 20, 120, names.mapIndexed { i, n -> FitifyExercise(n, List(if (i == 0 || i == 3) 1 else 3) { FitifySet(12, false) }) }, 4)
        val heart = WorkoutDay.of(listOf(w), emptyMap(), (0..80).map { start + it * 15_000L to 100 + it / 2 }, 58).heart!!
        compose.setContent { PulseHrvTheme { Column(Modifier.verticalScroll(rememberScrollState())) { WorkoutHeartGraph(heart, listOf(w)) } } }
        val slider = compose.onNodeWithContentDescription("Slide along the graph")
        val graph = compose.onNodeWithContentDescription("Heart rate from", substring = true)
        fun scrolled() = graph.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange].value()
        val atStart = scrolled()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.waitForIdle()
        org.junit.Assert.assertTrue("the graph follows the slider", scrolled() > atStart + 100)
        compose.onNodeWithText("Stretch", substring = true).assertExists()
        graph.performTouchInput { swipeRight(startX = right - 600f, endX = right - 10f) }
        compose.waitForIdle()
        val value = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        org.junit.Assert.assertTrue("the slider follows a swipe: $value", value < 0.99f)
    }

    @Test @Config(qualifiers = "w390dp-h1000dp-notnight-xxhdpi") fun nightHeartCardLight() = shot("night_heart_light") {
        val start = SampleSessions.at(9) - 11 * 60 * min
        val names = listOf("Awake", "Light", "Deep", "REM", "Light", "Deep", "REM", "Light", "Awake")
        val stages = names.mapIndexed { i, n -> com.pulsehrv.app.mobile.HealthConnectRepository.Stage(start + i * 50 * min, start + (i + 1) * 50 * min, n) }
        val night = com.pulsehrv.app.mobile.HealthConnectRepository.Sleep(start, start + 450 * min, mapOf("REM" to 100L, "Light" to 150L, "Deep" to 100L, "Awake" to 100L), 2, stages)
        NightHeartCard(night, (0..225).map { start + it * 2 * min to (64 + 8 * sin(it / 9.0)).toInt() }, SampleSessions.todayState(upToHour = 14).let { com.pulsehrv.app.mobile.insights.nightSummary(it.allSessions, it.baseline, emptyList(), com.pulsehrv.app.mobile.ReadingTrends.dayStart(SampleSessions.at(9))) }.copy(title = "Good recovery", text = "Sample night for the picture.", avgRmssd = 52f),
            listOf(38f, 55f, 60f, 57f, 46f).mapIndexed { i, v -> com.pulsehrv.app.mobile.insights.NightInsight.Point(start + (40 + i * 90) * min, v, 58, 100f, 30, false) }, com.pulsehrv.app.mobile.PersonalNormal.TYPICAL)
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
