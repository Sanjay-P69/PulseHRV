package com.pulsehrv.app.mobile.screenshots

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsehrv.app.mobile.BreathingRun
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.PulseHrvTheme
import com.pulsehrv.app.mobile.data.WatchSettings
import com.pulsehrv.app.mobile.insights.HistoryMetric
import com.pulsehrv.app.mobile.pranayama.*
import com.pulsehrv.app.mobile.ui.insight.HistoryContent
import com.pulsehrv.app.mobile.ui.insight.HistoryView
import com.pulsehrv.app.mobile.ui.insight.InsightUiState
import com.pulsehrv.app.mobile.ui.main.*
import com.pulsehrv.app.mobile.ui.pranayama.*
import com.pulsehrv.app.mobile.ui.reading.BeatsState
import com.pulsehrv.app.mobile.ui.reading.ReadingDetailUiState
import com.pulsehrv.app.mobile.ui.reading.ReadingPage
import com.pulsehrv.app.mobile.ui.settings.SettingsList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen of the approved redesign (boards 3 to 18), drawn with sample data. The two classes below draw them in light and dark. */
abstract class ApprovedScreens(private val suffix: String) {
    @get:Rule val compose = createComposeRule()

    private fun draw(name: String, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false // the live screens move for ever
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) { PulseHrvTheme { Surface(color = HealthColors.background) { Box { content() } } } }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onRoot().captureRoboImage("build/screenshots/new_$name$suffix.png")
    }
    private fun tab(name: String, tab: MainTab, fontScale: Float = 1f, content: @Composable () -> Unit) = draw(name, fontScale) { content(); FloatingNav(tab, {}, null, null, {}, {}, {}) }

    private val day = SampleSessions.todayState(upToHour = 14)
    private val now = SampleSessions.at(14)
    private val morning = day.allSessions.first { it.id == "t2" }
    private val ui = ReadingDetailUiState(setOf("morning", "after walk"), BeatsState.NotStored)

    // 3 Reading, 4 Measuring
    @Test @Config(qualifiers = "+h844dp") fun s03_reading() = draw("03_reading") { ReadingPage(morning, day.baseline, ui, "Today") }
    @Test @Config(qualifiers = "+h3200dp") fun s03_reading_open() = draw("03_reading_open") { ReadingPage(morning, day.baseline, ui, "Today", startAdvanced = true) }
    @Test @Config(qualifiers = "+h900dp") fun s03_reading_poor() = draw("03_reading_poor") { ReadingPage(SampleSessions.lowQuality, day.baseline, ui.copy(tags = emptySet()), "History") }
    @Test @Config(qualifiers = "+h844dp") fun s04_measuring() = draw("04_measuring") { MeasuringContent(Measuring.Running(40, 180, 64, false)) }
    @Test @Config(qualifiers = "+h844dp") fun s04_measuring_weak() = draw("04_measuring_weak") { MeasuringContent(Measuring.Running(150, 180, 0, true)) }
    @Test @Config(qualifiers = "+h844dp") fun s04_measured() = draw("04_measured") { MeasuringContent(Measuring.Done(morning, day.baseline)) }

    // 5 History
    private fun history(name: String, view: HistoryView, scale: Float = 1f, open: HistoryMetric? = null, kind: com.pulsehrv.app.mobile.ui.insight.HistoryKind = com.pulsehrv.app.mobile.ui.insight.HistoryKind.ALL) = tab(name, MainTab.HISTORY, scale) {
        val s = InsightUiState(day.allSessions, day.baseline, SampleSessions.skips, sleep = listOf(com.pulsehrv.app.mobile.HealthConnectRepository.Sleep(SampleSessions.today - 3_600_000L,
            SampleSessions.today + 6 * 3_600_000L + 40 * 60_000L, mapOf("Deep" to 70L, "REM" to 95L, "Light" to 260L, "Awake" to 35L))))
        HistoryContent(s, view, SampleSessions.today, true, now, startOpen = open, kind = kind)
    }
    @Test @Config(qualifiers = "+h1640dp") fun s05_week() = history("05_week", HistoryView.WEEK, open = HistoryMetric.SDNN)
    @Test @Config(qualifiers = "+h1300dp") fun s05_month() = history("05_month", HistoryView.MONTH)
    @Test @Config(qualifiers = "+h1700dp") fun s05_day() = history("05_day", HistoryView.DAY)
    @Test @Config(qualifiers = "+h1300dp") fun s05_night() = history("05_sleep", HistoryView.DAY, kind = com.pulsehrv.app.mobile.ui.insight.HistoryKind.SLEEP)
    @Test @Config(qualifiers = "+h1300dp") fun s05_month_large() = history("05_month_font130", HistoryView.MONTH, 1.3f)
    @Test @Config(qualifiers = "+h1800dp") fun s05_week_large() = history("05_week_font130", HistoryView.WEEK, 1.3f)
    @Test @Config(qualifiers = "+h1000dp") fun s05_empty() = tab("05_empty", MainTab.HISTORY) {
        val b = com.pulsehrv.app.mobile.ReadingInsights.baseline(emptyList()); HistoryContent(InsightUiState(emptyList(), b, emptyList()), HistoryView.WEEK, SampleSessions.today, true, now)
    }

    // 6 Settings
    @Test @Config(qualifiers = "+h1900dp") fun s06_settings() = draw("06_settings") { SettingsList(com.pulsehrv.app.mobile.data.Setup(firstStartDone = true), WatchSettings(morningEnabled = true), true, true, "Last backup: today, 7:02 AM"); BackToToday({}) }
    @Test @Config(qualifiers = "+h2300dp") fun s06_settings_large() = draw("06_settings_font130", 1.3f) { SettingsList(com.pulsehrv.app.mobile.data.Setup(firstStartDone = true), WatchSettings(), false, false, "Not signed in") }

    // 7 Breathe, 8 and 12 Setup
    private fun practice(id: String) = PranayamaCatalog.byId(id)!!
    private fun setup(id: String, change: (SessionConfig) -> SessionConfig = { it }): PranayamaSetupUiState {
        val c = change(SessionConfig(practice(id)))
        return PranayamaSetupUiState(c, BreathTimeline.totalSec(c), listOf("gyan", "vayu", "shunya").map { MudraCatalog.byId(it)!! })
    }
    private val breathe = BreathingUiState(suggestion = BreathingUiState.Suggestion(practice("long_out"), "your 1:00 PM reading was strained"))
    @Test @Config(qualifiers = "+h1180dp") fun s07_breathe() = tab("07_breathe", MainTab.BREATHE) { BreathingTabContent(breathe, {}, {}) }
    @Test @Config(qualifiers = "+h844dp") fun s07_search() = tab("07_search", MainTab.BREATHE) { BreathingTabContent(breathe.copy(query = "sleep", results = PranayamaCatalog.search("sleep")), {}, {}) }
    @Test @Config(qualifiers = "+h1500dp") fun s07_my_practice() = draw("07_my_practice") { MyPracticeContent(breathe, Modifier, {}, {}, {}) }
    @Test @Config(qualifiers = "+h844dp") fun s08_setup() = draw("08_setup") { SetupContent(setup("long_out"), SetupActions()) }
    @Test @Config(qualifiers = "+h900dp") fun s08_setup_advanced() = draw("08_setup_advanced") { SetupContent(setup("bhastrika"), SetupActions()) }
    @Test @Config(qualifiers = "+h1200dp") fun s12_setup_kriya() = draw("12_setup_kriya") { SetupContent(setup("sudarshan_kriya"), SetupActions()) }

    @Test @Config(qualifiers = "+h1200dp") fun s08_setup_morning() = draw("08_setup_morning") { SetupContent(setup("bright_morning"), SetupActions()) }
    @Test @Config(qualifiers = "+h1300dp") fun s08_setup_full() = draw("08_setup_full") { PranayamaSetupScreen("long_out", null, {}, {}, { _, _, _ -> }) }
    @Test @Config(qualifiers = "+h844dp") fun s14_practice_page() = draw("14_practice_page") { com.pulsehrv.app.mobile.ui.pranayama.ExerciseInfoScreen(androidx.compose.ui.Modifier, "long_out", {}, {}) }
    @Test @Config(qualifiers = "+h844dp") fun s14_mudra_step() = draw("14_mudra_step") { com.pulsehrv.app.mobile.ui.pranayama.MudraStep("Long Out-breath", listOf("gyan", "vayu", "shunya").map { MudraCatalog.byId(it)!! }, {}, {}) }
    @Test @Config(qualifiers = "+h740dp") fun s14_live_hrv() = draw("14_live_hrv") {
        val c = SessionConfig(practice("long_out"))
        LivePractice(BreathingRun(c, BreathTimeline.build(c), 125.4, music = true), 125.4, MudraCatalog.byId("gyan"), 72, LiveActions(), hrv = (0..12).map { 40 + it * 6 to 38 + it })
    }
    @Test @Config(qualifiers = "+h844dp") fun s07_pace() = draw("07_tool_pace") { BreathingExtraScreen(BreathingExtra.BEST_PACE, {}, {}) }
    @Test @Config(qualifiers = "+h700dp") fun s07_plans() = draw("07_tool_plans") { BreathingExtraScreen(BreathingExtra.PLANS, {}, {}) }
    @Test @Config(qualifiers = "+h700dp") fun s07_hold() = draw("07_tool_hold") { BreathingExtraScreen(BreathingExtra.HOLD_CHECK, {}, {}) }
    @Test @Config(qualifiers = "+h700dp") fun s07_reminders() = draw("07_tool_reminders") { BreathingExtraScreen(BreathingExtra.REMINDERS, {}, {}) }

    // 9, 10, 13 Live; 11 Summary
    private fun live(name: String, id: String, at: Double, scale: Float = 1f, change: (BreathingRun) -> BreathingRun = { it }) = draw(name, scale) {
        val c = SessionConfig(practice(id)); val r = change(BreathingRun(c, BreathTimeline.build(c), at, music = true))
        LivePractice(r, at, MudraCatalog.byId("gyan"), 62, LiveActions())
    }
    @Test @Config(qualifiers = "+h844dp") fun s09_live() = live("09_live", "long_out", 25.4)
    private fun bigMudra(name: String, id: String, mudra: String, scale: Float = 1f) = draw(name, scale) {
        val c = SessionConfig(practice(id)); LivePractice(BreathingRun(c, BreathTimeline.build(c), 25.4, music = true), 25.4, MudraCatalog.byId(mudra), 62, LiveActions(), startBig = true)
    }
    @Test @Config(qualifiers = "+h844dp") fun s09_live_mudra() = bigMudra("09_live_mudra", "anulom_vilom", "vishnu")
    @Test @Config(qualifiers = "w360dp-h740dp") fun s09_live_mudra_large() = bigMudra("09_live_mudra_font130", "long_out", "prana", 1.3f)
    @Test @Config(qualifiers = "+h844dp") fun s09_live_mudra_hold() = draw("09_live_mudra_hold") {
        val c = SessionConfig(practice("box"), parts = listOf(listOf(4.0, 14.0, 4.0, 4.0)))
        LivePractice(BreathingRun(c, BreathTimeline.build(c), 8.0, music = true), 8.0, MudraCatalog.byId("dhyana"), 62, LiveActions(), startBig = true)
    }
    @Test @Config(qualifiers = "+h1300dp") fun s08_setup_own_ratio() = draw("08_setup_own_ratio") {
        val s = setup("four_seven_eight"); SetupContent(s.copy(config = s.config.copy(parts = listOf(listOf(4.0, 4.0, 8.0, 0.0)))), SetupActions())
    }
    @Test @Config(qualifiers = "+h844dp") fun s10_live_holds() = live("10_live_holds", "sigh", 11.0) { it.copy(added = 2, muted = true) }
    @Test @Config(qualifiers = "+h844dp") fun s10_live_box() = live("10_live_box", "box", 6.0)
    @Test @Config(qualifiers = "+h640dp") fun s09_live_small() = live("09_live_small", "long_out", 30.0)
    @Test @Config(qualifiers = "+h844dp") fun s09_live_large() = live("09_live_font130", "long_out", 30.0, 1.3f)
    @Test @Config(qualifiers = "+h844dp") fun s13_kriya_slow() = live("13_kriya_slow", "sudarshan_kriya", 141.5)
    @Test @Config(qualifiers = "+h844dp") fun s13_kriya_fast() = live("13_kriya_fast", "sudarshan_kriya", 240.3)
    @Test @Config(qualifiers = "+h700dp") fun s09_paused() = draw("09_paused") {
        val c = SessionConfig(practice("long_out")); PauseChoices(BreathingRun(c, BreathTimeline.build(c), 86.0, paused = true, music = true), "Ocean waves", {}, {}, {}, {}, {}, {}, {})
    }
    @Test @Config(qualifiers = "+h844dp") fun s11_summary() = draw("11_summary") {
        val rec = PracticeRecord("long_out", 25, 300, 4.0, "Gyan Mudra", now + 20 * 60_000L, true, "Long Out-breath", 68, 61)
        PracticeSummary(rec, MudraCatalog.byId("gyan"), day.allSessions.map { if (it.id == "t4") it.copy(timestamp = now) else it }, false, {}, {})
    }

    @Test @Config(qualifiers = "+h1100dp") fun s11_pace_test() = draw("11_pace_test") {
        val rec = PracticeRecord("pace_test", 55, 600, 1.0, null, now, true, "Best pace test", 68, 62, followPct = 55,
            paces = listOf(listOf(65, 60, 40), listOf(60, 85, 62), listOf(55, 120, 71), listOf(50, 95, 58), listOf(45, 70, 20)))
        PracticeSummary(rec, null, emptyList(), false, {}, {})
    }

    @Test @Config(qualifiers = "+w360dp") fun day_check_open() = draw("day_check", 1.3f) {
        com.pulsehrv.app.mobile.ui.today.DayCheckCard(com.pulsehrv.app.mobile.data.DayEntry("2026-12-26"), com.pulsehrv.app.mobile.insights.ExerciseQuestion.Show.ANSWER, {}, {})
    }

    @Test fun build_up_on() = draw("build_up_on", 1.3f) {
        com.pulsehrv.app.mobile.ui.pranayama.BuildUpCard(com.pulsehrv.app.mobile.pranayama.SessionConfig(
            com.pulsehrv.app.mobile.pranayama.PranayamaCatalog.byId("long_out")!!,
            build = com.pulsehrv.app.mobile.pranayama.BuildUp(on = true, steps = 2, done = 1)), {}, {})
    }

    @Test fun strap_ready() = draw("strap_ready") {
        androidx.compose.foundation.layout.Column {
            com.pulsehrv.app.mobile.ui.strap.Reading(com.pulsehrv.app.mobile.ui.strap.StrapUiState(
                link = com.pulsehrv.app.mobile.strap.StrapLink.State.CONNECTED, bpm = 62, morning = true), true, {}, {}, {}, {})
        }
    }

    @Test fun strap_looking() = draw("strap_looking", 1.3f) {
        com.pulsehrv.app.mobile.ui.strap.FallbackView(com.pulsehrv.app.mobile.ui.strap.FallbackStep.LOOKING, 7, "Strap not found", null, true, {}, {})
    }

    @Test fun strap_not_found() = draw("strap_not_found", 1.3f) {
        com.pulsehrv.app.mobile.ui.strap.FallbackView(com.pulsehrv.app.mobile.ui.strap.FallbackStep.NOT_FOUND, 10, "Strap not found", null, true, {}, {})
    }

    @Test fun strap_watch_not_ready() = draw("strap_watch_not_ready", 1.3f) {
        com.pulsehrv.app.mobile.ui.strap.FallbackView(com.pulsehrv.app.mobile.ui.strap.FallbackStep.WATCH_NOT_READY, 0, "Strap not found", "Watch is not on your wrist", true, {}, {})
    }

    @Test fun strap_exercise() = draw("strap_exercise") {
        androidx.compose.foundation.layout.Column {
            com.pulsehrv.app.mobile.ui.strap.Recording(com.pulsehrv.app.mobile.strap.ExerciseRun(true, 754, 128), 58, {}) {}
        }
    }

    @Test fun strap_two_hrv() = draw("strap_two_hrv") {
        com.pulsehrv.app.mobile.ui.pranayama.TwoHrvCurves(listOf(30 to 40, 60 to 46, 90 to 52, 120 to 49), listOf(30 to 35, 60 to 44, 90 to 47, 120 to 55),
            androidx.compose.ui.Modifier, 48, false)
    }

    @Test fun strap_ecg() = draw("strap_ecg") {
        com.pulsehrv.app.mobile.ui.strap.EcgTrace(IntArray(650) { if (it % 120 in 0..3) 1200 else if (it % 120 in 4..7) -300 else (kotlin.math.sin(it / 18.0) * 80).toInt() },
            androidx.compose.ui.Modifier.fillMaxWidth().height(260.dp))
    }

    // Changes of 19 Dec: last night in the main card, five readings, one group only
    @Test @Config(qualifiers = "+h1700dp") fun today_night() = today("today_night", 1f)
    @Test @Config(qualifiers = "+h1900dp") fun today_night_large() = today("today_night_font130", 1.3f)
    private fun today(name: String, scale: Float) = draw(name, scale) {
        val start = SampleSessions.today - 68 * 60_000L
        val sleep = com.pulsehrv.app.mobile.HealthConnectRepository.Sleep(start, SampleSessions.today + 380 * 60_000L, mapOf("Deep" to 70L, "REM" to 95L, "Light" to 260L, "Awake" to 23L))
        val many = day.allSessions + (1..4).map { k -> morning.copy(id = "x$k", timestamp = SampleSessions.today + (8 + k) * 3_600_000L, triggerType = "HOURLY_SCHEDULED") }
        val b = com.pulsehrv.app.mobile.ReadingInsights.baseline(many, now)
        com.pulsehrv.app.mobile.ui.today.TodayContent(com.pulsehrv.app.mobile.ui.today.TodayUiState(b, com.pulsehrv.app.mobile.insights.TodaySummary.of(many, b, listOf(sleep), emptyList(), now), many),
            com.pulsehrv.app.mobile.ui.today.WatchStatus(true, false, true, null), now = now, gist = com.pulsehrv.app.mobile.ui.today.NightGist(73, 57, 53, 15), day = com.pulsehrv.app.mobile.data.DayEntry("2026-12-26", feel = 3, effort = 2))
    }
    // Last night in two lines, and today's breathing (owner, 24 and 25 Dec)
    @Test @Config(qualifiers = "+h2300dp") fun today_stage1() = draw("today_night_graph_breathing") {
        val h = 3_600_000L; val start = SampleSessions.today - 68 * 60_000L
        val stages = listOf("Light", "Deep", "Light", "REM", "Awake", "Light", "REM").mapIndexed { i, n -> com.pulsehrv.app.mobile.HealthConnectRepository.Stage(start + i * h, start + (i + 1) * h, n) }
        val sleep = com.pulsehrv.app.mobile.HealthConnectRepository.Sleep(start, start + 7 * h, mapOf("Deep" to 60L, "REM" to 120L, "Light" to 180L, "Awake" to 60L), timeline = stages)
        val night = (0..5).map { k -> morning.copy(id = "n$k", timestamp = SampleSessions.today + k * h, triggerType = "HOURLY_SCHEDULED", rmssdStandard = 42f + (k * 7) % 13) }
        val many = day.allSessions + night
        val b = com.pulsehrv.app.mobile.ReadingInsights.baseline(many, now)
        val calm = com.pulsehrv.app.mobile.pranayama.PracticeRecord("calm_six", 60, 600, 5.0, null, SampleSessions.today + 7 * h + 20 * 60_000L, true, "Calm Six", 72, 66, hrvLine = listOf(listOf(30, 55), listOf(34, 58), listOf(38, 61)))
        val box = calm.copy(practiceId = "box", name = "Four Corners", durationSec = 300, timestamp = SampleSessions.today + 13 * h, hrBefore = null, hrvLine = null)
        com.pulsehrv.app.mobile.ui.today.TodayContent(com.pulsehrv.app.mobile.ui.today.TodayUiState(b, com.pulsehrv.app.mobile.insights.TodaySummary.of(many, b, listOf(sleep), emptyList(), now), many, listOf(calm, box), sleep),
            com.pulsehrv.app.mobile.ui.today.WatchStatus(true, false, true, null), now = now, gist = com.pulsehrv.app.mobile.ui.today.NightGist(73, 57, 53, 15))
    }
    @Test @Config(qualifiers = "+h844dp") fun intro() = draw("intro") { com.pulsehrv.app.mobile.ui.main.HowToUse {} }
    @Test @Config(qualifiers = "+h844dp") fun s14_calm_only() = draw("14_calm_only") { ExercisesScreen(Modifier, PracticeSection.CALM, {}, {}) }

    // Fitify workouts, at the end of Today
    @Test @Config(qualifiers = "+h520dp") fun fitify() = draw("fitify") {
        val sets = List(4) { com.pulsehrv.app.mobile.fitify.FitifySet(20, seconds = true) }
        fun w(start: Long, name: String, read: Int, all: Int) = com.pulsehrv.app.mobile.fitify.FitifyWorkout(start, name, 20, 201, List(read) { com.pulsehrv.app.mobile.fitify.FitifyExercise("Exercise ${it + 1}", sets) }, all)
        com.pulsehrv.app.mobile.ui.fitify.FitifyCardContent(listOf(w(SampleSessions.today + 9 * 3_600_000L, "Tabata", 7, 7), w(SampleSessions.today - 15 * 3_600_000L, "Warm Up", 1, 4)), com.pulsehrv.app.mobile.fitify.FitifyImportState.Finished(1, null), onImport = {})
    }

    // 1.3.0, 21 Dec
    @Test @Config(qualifiers = "+h2100dp") fun n_today() = draw("n_today") {
        val skip = com.pulsehrv.app.mobile.SkippedReadings.Skip(SampleSessions.today + 7 * 3_600_000L + 180_000, "OFF_BODY")
        val all = day.allSessions.filter { !it.isMorning } + SampleSessions.lowQuality.copy(id = "z", timestamp = SampleSessions.at(9), rmssdStandard = 0f)
        val b = com.pulsehrv.app.mobile.ReadingInsights.baseline(all, now)
        com.pulsehrv.app.mobile.ui.today.TodayContent(com.pulsehrv.app.mobile.ui.today.TodayUiState(b, com.pulsehrv.app.mobile.insights.TodaySummary.of(all, b, emptyList(), emptyList(), now, skips = listOf(skip)), all),
            com.pulsehrv.app.mobile.ui.today.WatchStatus(true, false, true, null), now = now, battery = 31)
    }
    private val sampleWorkouts = listOf(
        com.pulsehrv.app.mobile.fitify.FitifyWorkout(SampleSessions.at(9), "Warm Up", 3, 16, listOf(com.pulsehrv.app.mobile.fitify.FitifyExercise("Bridges", List(2) { com.pulsehrv.app.mobile.fitify.FitifySet(12, false) })), 1),
        com.pulsehrv.app.mobile.fitify.FitifyWorkout(SampleSessions.at(9) + 4 * 60_000L, "Strength Sets", 21, 192, listOf("Bridges", "Kneeled Narrow Push-Ups", "Superman").map { com.pulsehrv.app.mobile.fitify.FitifyExercise(it, List(3) { com.pulsehrv.app.mobile.fitify.FitifySet(10, false) }) }, 3))
    private val sampleMuscles = mapOf("Bridges" to com.pulsehrv.app.mobile.fitify.Muscles(false, mapOf("Glutes" to 4, "Hamstrings" to 2, "Abs" to 2, "Lower back" to 2)),
        "Kneeled Narrow Push-Ups" to com.pulsehrv.app.mobile.fitify.Muscles(false, mapOf("Chest" to 2, "Back of arms" to 3, "Shoulders" to 1)),
        "Superman" to com.pulsehrv.app.mobile.fitify.Muscles(false, mapOf("Lower back" to 3, "Glutes" to 2, "Shoulders" to 2)))
    @Test @Config(qualifiers = "+h1200dp") fun n_workout_graph() = draw("n_workout_graph") {
        fun w(start: Int, name: String, minutes: Int, vararg e: String) = com.pulsehrv.app.mobile.fitify.FitifyWorkout(SampleSessions.at(9) + start * 60_000L, name, minutes, 80,
            e.map { com.pulsehrv.app.mobile.fitify.FitifyExercise(it, List(1) { com.pulsehrv.app.mobile.fitify.FitifySet(30, true) }) }, e.size)
        val hr = (0..34 * 4).map { SampleSessions.at(9) + it * 15_000L to (112 + 34 * kotlin.math.sin(it / 20.0) + 8 * kotlin.math.sin(it / 3.0)).toInt() }
        val day = com.pulsehrv.app.mobile.workout.WorkoutDay.of(sampleWorkouts, sampleMuscles, hr, 58)
        com.pulsehrv.app.mobile.ui.workout.WorkoutHeartGraph(day.heart!!, listOf(w(0, "Warm Up", 3, "Crab Walk", "Jogging"),
            w(4, "Tabata", 19, "Free Arm Squat", "Inchworms", "Bridges"), w(24, "Full Body Stretching", 10, "Child Pose", "Cat-Cow Pose")))
    }
    /** Draws the PDF's first page to a picture, so its look can be checked. */
    @Test fun n_pdf_heading() {
        if (suffix.isNotEmpty()) return
        com.pulsehrv.app.mobile.PdfReportGenerator.loadLogo(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val b = android.graphics.Bitmap.createBitmap(1190, 160, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b).apply { drawColor(android.graphics.Color.WHITE); scale(2f, 2f) }
        com.pulsehrv.app.mobile.PdfReportGenerator.header(c, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), "HRV reading report", "Thu 24 Dec · 1:00 PM", "Morning reading")
        java.io.File("build/screenshots").mkdirs()
        java.io.File("build/screenshots/new_n_pdf_heading.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun n_workout_pdf() {
        if (suffix.isNotEmpty()) return
        com.pulsehrv.app.mobile.PdfReportGenerator.loadLogo(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val hr = (0..33).map { SampleSessions.at(9) + it * 60_000L to (100 + 40 * kotlin.math.sin(it / 5.0)).toInt() }
        val pages = mutableListOf<android.graphics.Bitmap>()
        com.pulsehrv.app.mobile.ui.workout.WorkoutPdf.draw(com.pulsehrv.app.mobile.workout.WorkoutDay.of(sampleWorkouts, sampleMuscles, hr, 58), sampleMuscles, 58,
            com.pulsehrv.app.mobile.workout.Vo2Max(42.7, false, SampleSessions.at(7), 60)) {
            val b = android.graphics.Bitmap.createBitmap(1190, 1684, android.graphics.Bitmap.Config.ARGB_8888).also { pages += it }
            android.graphics.Canvas(b).apply { drawColor(android.graphics.Color.WHITE); scale(2f, 2f) }
        }
        java.io.File("build/screenshots").mkdirs() // not there yet on a fresh copy when this test runs first
        pages.forEachIndexed { i, b -> java.io.File("build/screenshots/new_n_workout_pdf_$i.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }
    @Test @Config(qualifiers = "+h520dp") fun n_workout_card() = draw("n_workout_card") { androidx.compose.foundation.layout.Column { com.pulsehrv.app.mobile.ui.fitify.WorkoutsCard("Today's workouts", sampleWorkouts, sampleMuscles) {} } }
    @Test @Config(qualifiers = "+h2600dp") fun n_workout_report() = draw("n_workout_report") {
        val hr = (0..33).map { SampleSessions.at(9) + it * 60_000L to (100 + 40 * kotlin.math.sin(it / 5.0)).toInt() }
        com.pulsehrv.app.mobile.ui.workout.WorkoutReport(com.pulsehrv.app.mobile.workout.WorkoutDay.of(sampleWorkouts, sampleMuscles, hr, 58), sampleMuscles, "Today", {}, {},
            vo2 = com.pulsehrv.app.mobile.workout.Vo2Max(42.7, false, SampleSessions.at(7), 60))
    }
    @Test @Config(qualifiers = "+h1250dp") fun n_breathe_recent() = tab("n_breathe_recent", MainTab.BREATHE) {
        val c = SessionConfig(practice("long_out")); val c2 = SessionConfig(practice("calm_six"))
        BreathingTabContent(breathe.copy(recent = listOf(PracticeStats.Recent(practice("long_out"), c, BreathTimeline.totalSec(c), now - 3_600_000L, 6),
            PracticeStats.Recent(practice("calm_six"), c2, BreathTimeline.totalSec(c2), now - 20 * 3_600_000L, 4))), {}, {})
    }
    @Test @Config(qualifiers = "+h1400dp") fun n_setup_morning_advanced() = draw("n_setup_morning_advanced") {
        val s = setup("bright_morning") { c -> c.copy(parts = (0 until c.practice.stages.size).map(c::secondsOf)) }
        SetupContent(s, SetupActions())
    }
    @Test @Config(qualifiers = "+h1300dp") fun n_setup_stress() = draw("n_setup_stress") { SetupContent(setup("stress_relief"), SetupActions()) }
    @Test @Config(qualifiers = "+h844dp") fun n_get_ready() = draw("n_get_ready") { GetReady(SessionConfig(practice("long_out")), MudraCatalog.byId("apana_vayu"), {}, {}) }
    @Test @Config(qualifiers = "+h844dp") fun n_live_morning() = live("n_live_morning", "bright_morning", 40.0)
    /** Dates that wrap to different line counts: equal values must still sit level. */
    @Test @Config(qualifiers = "+h844dp") fun n_month_minutes_largeText() = draw("n_month_minutes_font130", 1.3f) {
        com.pulsehrv.app.mobile.ui.insight.MinutesCard("Breathing", listOf(0, 0, 12, 12), listOf("25 Nov - 1 Dec", "2-8 Dec", "9-15 Dec", "16-22 Dec"), HealthColors.teal)
    }

    @Test @Config(qualifiers = "+h844dp") fun n_measuring_water() = draw("n_measuring_water") { MeasuringContent(Measuring.Running(80, 180, 72, false)) }
    @Test @Config(qualifiers = "+h1700dp") fun n_history_calendar() = history("n_history_calendar", HistoryView.DAY)
    @Test @Config(qualifiers = "+h900dp") fun n_my_watch() = draw("n_my_watch") { com.pulsehrv.app.mobile.ui.settings.MyWatchPage(com.pulsehrv.app.mobile.data.Setup(firstStartDone = true), true) }
    @Test @Config(qualifiers = "+h600dp") fun n_battery() = draw("n_battery") { com.pulsehrv.app.mobile.ui.settings.BatteryPage(com.pulsehrv.app.mobile.data.Setup(firstStartDone = true)) }
    @Test @Config(qualifiers = "+h844dp") fun n_first_start() = draw("n_first_start") { FirstStart {} }

    @Test @Config(qualifiers = "+h740dp") fun s14_live_long_hold() = draw("14_live_long_hold") {
        val c = SessionConfig(PranayamaCatalog.byId("box")!!, cycles = 10, parts = listOf(listOf(4.0, 4.0, 4.0, 15.0)))
        LivePractice(BreathingRun(c, BreathTimeline.build(c), 18.0), 18.0, MudraCatalog.byId("gyan"), 68, LiveActions(), hrv = (0..6).map { 30 + it * 5 to 40 + it })
    }

    // 14 to 18 Exercises and mudras
    @Test @Config(qualifiers = "+h2600dp") fun s14_exercises() = draw("14_exercises") { ExercisesScreen(Modifier, null, {}, {}) }
    @Test @Config(qualifiers = "+h1500dp") fun s15_exercise() = draw("15_exercise") { ExerciseInfoScreen(Modifier, "long_out", {}, {}) }
    @Test @Config(qualifiers = "+h2300dp") fun s16_kriya() = draw("16_kriya") { ExerciseInfoScreen(Modifier, "sudarshan_kriya", {}, {}) }
    @Test @Config(qualifiers = "+h2700dp") fun s17_mudras() = draw("17_mudras") { MudrasScreen(Modifier, {}, {}) }
    @Test @Config(qualifiers = "+h1300dp") fun s18_mudra() = draw("18_mudra") { MudraInfoScreen(Modifier, "gyan", {}, {}) }
}

@RunWith(AndroidJUnit4::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers = "w390dp-h844dp-notnight-xhdpi", sdk = [35])
class ApprovedScreensLightTest : ApprovedScreens("")

@RunWith(AndroidJUnit4::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers = "w390dp-h844dp-night-xhdpi", sdk = [35])
class ApprovedScreensDarkTest : ApprovedScreens("_dark")
