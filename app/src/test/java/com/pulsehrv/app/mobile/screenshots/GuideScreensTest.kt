package com.pulsehrv.app.mobile.screenshots

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.PersonalNormal.Range
import com.pulsehrv.app.mobile.PulseHrvTheme
import com.pulsehrv.app.mobile.data.DailyData
import com.pulsehrv.app.mobile.data.DayEntry
import com.pulsehrv.app.mobile.data.WorkoutExtras
import com.pulsehrv.app.mobile.insights.Days
import com.pulsehrv.app.mobile.insights.HelpsYou
import com.pulsehrv.app.mobile.insights.Ready
import com.pulsehrv.app.mobile.insights.ReadyCheck
import com.pulsehrv.app.mobile.ui.common.PageBody
import com.pulsehrv.app.mobile.ui.notes.HelpsContent
import com.pulsehrv.app.mobile.ui.notes.NotesCard
import com.pulsehrv.app.mobile.ui.notes.NotesContent
import com.pulsehrv.app.mobile.ui.ready.ReadyCard
import com.pulsehrv.app.mobile.data.DayGuide
import com.pulsehrv.app.mobile.insights.ExerciseQuestion
import com.pulsehrv.app.mobile.insights.HowItWorks
import com.pulsehrv.app.mobile.ui.guide.GuideNow
import com.pulsehrv.app.mobile.ui.guide.HowItWorksContent
import com.pulsehrv.app.mobile.ui.main.FloatingNav
import com.pulsehrv.app.mobile.ui.main.MainTab
import com.pulsehrv.app.mobile.ui.today.TodayContent
import com.pulsehrv.app.mobile.ui.today.WatchStatus
import com.pulsehrv.app.mobile.ui.workout.EffectCards
import com.pulsehrv.app.mobile.ui.workout.EffortCard
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.Effort
import com.pulsehrv.app.mobile.workout.WorkoutEffect
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The five additions approved on 25 Dec 2026, with the numbers of the approved drawings. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h1000dp-night-xhdpi", sdk = [35])
class GuideScreensTest {
    @get:Rule val compose = createComposeRule()

    private fun draw(name: String, scale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) { PulseHrvTheme { Surface(color = HealthColors.background) { content() } } }
        }
        compose.onRoot().captureRoboImage("build/screenshots/phone_guide_$name.png")
    }

    private fun points(n: Int) = DayEffort.Points(Effort.Result(listOf(n, 0, 0, 0, 0)))
    private val input = ReadyCheck.Input(20, 31f, Range(40f, 48f, 20), 41f, 412, 425, points(62), Range(45f, 80f, 12), dayUsual = Range(27f, 47f, 90), readings = 7)
    private fun said(i: ReadyCheck.Input) = ReadyCheck.of(i) as Ready.Verdict
    private val verdict get() = said(input)
    private val today = SampleSessions.today
    private val log = DailyData(listOf(DayEntry(Days.key(Days.plus(today, -3)), notes = listOf("Late dinner", "Tea")), DayEntry(Days.key(Days.plus(today, -2)), notes = emptyList()),
        DayEntry(Days.key(Days.plus(today, -1)), notes = listOf("Travel", "Wedding")), DayEntry(Days.key(today), notes = listOf("Late dinner"))))

    private fun today(name: String, scale: Float = 1f) = draw(name, scale) {
        TodayContent(SampleSessions.todayState(10), WatchStatus(true, false, true, null), now = SampleSessions.at(10), ready = verdict,
            day = DayEntry("2026-12-26", feel = 2, effort = 3), exercise = ExerciseQuestion.Show.ANSWER,
            notes = { NotesCard(DayEntry("2026-12-25", notes = listOf("Left nostril clogged")), DayEntry("2026-12-26"), false, {}, {}, {}, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) })
    }
    @Test @Config(qualifiers = "+h2300dp") fun today_morning() = draw("1_today_morning") {
        TodayContent(SampleSessions.todayState(10), WatchStatus(true, false, true, null), now = SampleSessions.at(10), day = DayEntry("2026-12-26"), notesOnTop = true, movement = com.pulsehrv.app.mobile.insights.Movement.Day(6420, 8),
            notes = { NotesCard(DayEntry("2026-12-25"), DayEntry("2026-12-26"), false, {}, {}, {}, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) })
    }
    @Test @Config(qualifiers = "+h2300dp") fun today() = today("1_today")
    @Test @Config(qualifiers = "+h2300dp-notnight") fun today_light() = today("1_today_light")
    @Test @Config(qualifiers = "w360dp-h2700dp") fun today_large() = today("1_today_font130", 1.3f)

    @Test @Config(qualifiers = "+h2300dp") fun otherDays() = draw("2_other_days") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ReadyCard(said(input.copy(hrv = 52f, week = 46f)))
            ReadyCard(said(input.copy(hrv = 52f, unwell = true)))
            ReadyCard(said(input.copy(day = 50f)))
            ReadyCard(said(input.copy(asleepMin = null, yesterday = DayEffort.Unknown)), startOpen = true)
        }
    }
    private val figures get() = GuideNow.Figures(verdict, null, DayGuide.Comparison(12, 5.2f, 0.8f))
    @Test @Config(qualifiers = "+h2300dp") fun how() = draw("3_how") { PageBody("How PulseHRV works", {}) { HowItWorksContent(HowItWorks.Topic.ADVICE, figures) } }
    @Test @Config(qualifiers = "w360dp-h2900dp-notnight") fun how_large() = draw("3_how_font130_light", 1.3f) { PageBody("How PulseHRV works", {}) { HowItWorksContent(HowItWorks.Topic.ADVICE, figures) } }
    @Test @Config(qualifiers = "+h900dp") fun how_list() = draw("3_how_settings") { PageBody("How PulseHRV works", {}) { HowItWorksContent(null, figures) } }
    @Test @Config(qualifiers = "+h1300dp") fun questions() = draw("9_questions") {
        Column(Modifier.padding(vertical = 16.dp)) {
            NotesCard(DayEntry("2026-12-25"), DayEntry("2026-12-26"), null, {}, {}, {}, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            NotesCard(DayEntry("2026-12-25", notes = listOf("Left nostril clogged")), DayEntry("2026-12-26"), true, {}, {}, {}, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), startOpen = true)
            com.pulsehrv.app.mobile.ui.today.DayCheckCard(DayEntry("2026-12-26"), ExerciseQuestion.Show.QUESTION, {}, {})
            com.pulsehrv.app.mobile.ui.today.DayCheckCard(DayEntry("2026-12-26", feel = 2), ExerciseQuestion.Show.NOTHING, {}, {})
            com.pulsehrv.app.mobile.ui.today.DayCheckCard(DayEntry("2026-12-26", feel = 2, effort = 3), ExerciseQuestion.Show.ANSWER, {}, {}, editing = true)
        }
    }
    @Test @Config(qualifiers = "+h300dp") fun bar_small() = draw("9_bar_small") { FloatingNav(MainTab.HISTORY, {}, null, null, {}, {}, {}, small = true) }

    private val at = SampleSessions.today
    private fun r(h: Int, v: Int) = WorkoutEffect.Reading(at + h * 3_600_000L, at + h * 3_600_000L + 180_000L, v)
    private val end = at + 11 * 3_600_000L + 2 * 60_000L
    private val extras get() = WorkoutExtras(DayEffort.Points(Effort.Result(listOf(6, 10, 8, 3, 0))), Range(45f, 80f, 12), listOf(points(48), DayEffort.Rest, DayEffort.Unknown, points(35), points(62), null, null),
        listOf(220, 251, 280), emptyList(), WorkoutEffect.recovery(end - 27 * 60_000L, end, at + 22 * 3_600_000L, listOf(r(10, 34), r(12, 22), r(13, 27), r(14, 31), r(15, 37)), 32, 42), 212,
        WorkoutEffect.Drop.Measured(148, 124), 20)
    @Test @Config(qualifiers = "+h700dp") fun effort() = draw("4_effort") { EffortCard(extras, 4, Modifier.padding(16.dp)) }
    @Test @Config(qualifiers = "w360dp-h900dp-notnight") fun effort_large() = draw("4_effort_font130_light", 1.3f) { EffortCard(extras, 4, Modifier.padding(16.dp)) }
    @Test @Config(qualifiers = "+h500dp") fun effort_none() = draw("4_effort_no_heart") { EffortCard(extras.copy(effort = DayEffort.Unknown), 2, Modifier.padding(16.dp)) }
    @Test @Config(qualifiers = "+h800dp") fun effect() = draw("5_effect") { EffectCards(extras) }
    @Test @Config(qualifiers = "+h500dp") fun effect_none() = draw("5_effect_none") { EffectCards(extras.copy(recovery = null, drop = WorkoutEffect.Drop.AlreadyLow)) }

    @Test @Config(qualifiers = "+h1250dp") fun notes() = draw("6_notes") { PageBody("Notes", {}) { NotesContent(log, today, { it == Days.plus(today, -1) }, { _, _ -> }, {}) } }
    @Test @Config(qualifiers = "w360dp-h1700dp-notnight") fun notes_large() = draw("6_notes_font130_light", 1.3f) { PageBody("Notes", {}) { NotesContent(log, today, { null }, { _, _ -> }, {}) } }

    @Test @Config(qualifiers = "+h1100dp") fun helps() = draw("7_helps") { PageBody("What helps you", {}) { HelpsContent(HelpsYou.Report(38, listOf(HelpsYou.Result("Slept 7 h or more", 42, 14, 36, 24), HelpsYou.Result("Late dinner", 34, 8, 40, 22)), listOf("Tea", "Travel"), listOf(HelpsYou.Waiting("Fasting", 3, 27)))) } }
}
