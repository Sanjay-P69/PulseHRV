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
import com.pulsehrv.app.mobile.ui.ready.WhyContent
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
    private val input = ReadyCheck.Input(20, 38f, Range(36f, 44f, 20), 391, 425, points(62), Range(45f, 80f, 12))
    private val verdict get() = ReadyCheck.of(input) as Ready.Verdict
    private val today = SampleSessions.today
    private val log = DailyData(listOf(DayEntry(Days.key(Days.plus(today, -3)), notes = listOf("Late dinner", "Tea")), DayEntry(Days.key(Days.plus(today, -2)), notes = emptyList()),
        DayEntry(Days.key(Days.plus(today, -1)), notes = listOf("Travel", "Wedding")), DayEntry(Days.key(today), notes = listOf("Late dinner"))))

    private fun today(name: String, scale: Float = 1f) = draw(name, scale) {
        TodayContent(SampleSessions.todayState(10), WatchStatus(true, false, true, null), now = SampleSessions.at(10), ready = verdict,
            notes = { NotesCard(DayEntry("2026-12-25"), DayEntry("2026-12-26"), true, {}, {}, {}, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) })
    }
    @Test @Config(qualifiers = "+h1700dp") fun today() = today("1_today")
    @Test @Config(qualifiers = "+h1700dp-notnight") fun today_light() = today("1_today_light")
    @Test @Config(qualifiers = "w360dp-h2000dp") fun today_large() = today("1_today_font130", 1.3f)

    @Test @Config(qualifiers = "+h2300dp") fun otherDays() = draw("2_other_days") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ReadyCard(ReadyCheck.of(input.copy(hrv = 41f, asleepMin = 440, yesterday = points(30))))
            ReadyCard(ReadyCheck.of(input.copy(hrv = 41f, unwell = true)))
            ReadyCard(ReadyCheck.of(input.copy(hrv = 27f, asleepMin = null, yesterday = DayEffort.Unknown)))
            ReadyCard(Ready.NoReading); ReadyCard(Ready.Learning(9))
        }
    }
    @Test @Config(qualifiers = "+h1150dp") fun why() = draw("3_why") { PageBody("How this is decided", {}) { WhyContent(verdict) } }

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
    @Test @Config(qualifiers = "+h800dp") fun helps_waiting() = draw("8_helps_waiting") { PageBody("What helps you", {}) { HelpsContent(HelpsYou.Report(12, emptyList(), emptyList(), listOf(HelpsYou.Waiting("Breathing, 10 min or more", 5, 7), HelpsYou.Waiting("Late dinner", 3, 6)))) } }
}
