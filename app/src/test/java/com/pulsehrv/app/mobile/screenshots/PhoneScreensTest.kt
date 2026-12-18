package com.pulsehrv.app.mobile.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.pulsehrv.app.mobile.ui.reading.AdvancedMeasures
import com.pulsehrv.app.mobile.PulseHrvTheme
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReportSection
import com.pulsehrv.app.mobile.ui.settings.SettingsScreen
import com.pulsehrv.app.mobile.SkippedReadingsCard
import com.pulsehrv.app.mobile.ui.reading.StackedReadings
import com.pulsehrv.app.mobile.ui.reading.StoryReadingCardContent
import com.pulsehrv.app.mobile.ui.trends.TrendsSection
import com.pulsehrv.app.mobile.ui.main.FloatingNav
import com.pulsehrv.app.mobile.ui.main.MainTab
import com.pulsehrv.app.mobile.ui.main.watchBlocker
import com.pulsehrv.app.mobile.ui.today.TodayContent
import com.pulsehrv.app.mobile.ui.today.TodayUiState
import com.pulsehrv.app.mobile.ui.today.WatchStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of the phone screens, posted on every PR (jobs phone/base-screens/screenshots in .github/workflows/build-apk.yml).
 * Each test draws one screen from [SampleSessions]. File names: phone_<screen>_<state>.png.
 * Long screens use a taller canvas (`+h2400dp`) so the whole screen fits in one picture.
 * Add a test here whenever a screen gets split out into its own file.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi", sdk = [35])
class PhoneScreensTest {

    @get:Rule
    val compose = createComposeRule()

    /**
     * The cards used to read the baseline from the (empty) app-wide history themselves; they now get it
     * from their ViewModel. Passing the same empty-history baseline keeps the pictures unchanged.
     */
    private val noHistory = ReadingInsights.baseline(emptyList())

    private fun shot(name: String, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                PulseHrvTheme {
                    Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) { content() }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/phone_$name.png")
    }


    @Test fun readingCard() = shot("reading_card") { StoryReadingCardContent(SampleSessions.latest, noHistory, {}, {}) }
    @Test fun readingCard_withNormal() = shot("reading_card_normal") { StoryReadingCardContent(SampleSessions.latest, SampleSessions.baseline, {}, {}, SampleSessions.history) }
    @Test fun readingCard_lowQuality() = shot("reading_card_low_quality") { StoryReadingCardContent(SampleSessions.lowQuality, noHistory, {}, {}) }

    @Test fun todayReadings() = shot("today_readings") { StackedReadings(SampleSessions.todayReadings, noHistory, {}, {}) }
    @Test fun todayReadings_largeText() = shot("today_readings_font130", 1.3f) { StackedReadings(SampleSessions.todayReadings, noHistory, {}, {}) }

    @Test @Config(qualifiers = "+h2400dp") fun reports() = shot("reports") { ReportSection(SampleSessions.history, SampleSessions.baseline, emptyList(), emptyList(), {}) }
    @Test @Config(qualifiers = "+h2400dp") fun reports_largeText() = shot("reports_font130", 1.3f) { ReportSection(SampleSessions.history, SampleSessions.baseline, emptyList(), emptyList(), {}) }
    @Test @Config(qualifiers = "+h2400dp") fun reports_noReadings() = shot("reports_empty") { ReportSection(emptyList(), SampleSessions.baseline, emptyList(), emptyList(), {}) }

    @Test @Config(qualifiers = "+h2400dp") fun trends() = shot("trends") { TrendsSection(SampleSessions.history, SampleSessions.baseline, sleep = emptyList(), workouts = emptyList()) }

    @Test fun advancedMeasures() = shot("advanced_measures") { AdvancedMeasures(SampleSessions.latest, SampleSessions.baseline) }

    @Test @Config(qualifiers = "+h2400dp") fun nightInsight() = shot("night_insight") {
        val sleep = com.pulsehrv.app.mobile.HealthConnectRepository.Sleep(
            SampleSessions.today - 75 * 60_000L, SampleSessions.today + 6 * 3_600_000L + 20 * 60_000L,
            mapOf("Deep" to 70L, "REM" to 95L, "Light" to 240L, "Awake" to 30L)
        )
        val state = com.pulsehrv.app.mobile.ui.insight.InsightUiState(SampleSessions.history + SampleSessions.nights, SampleSessions.baseline, emptyList(), sleep = listOf(sleep))
        com.pulsehrv.app.mobile.ui.insight.NightInsightSection(com.pulsehrv.app.mobile.ui.insight.nightSummary(state, SampleSessions.today), onExportPdf = {})
    }
    @Test fun nightInsight_empty() = shot("night_insight_empty") {
        val state = com.pulsehrv.app.mobile.ui.insight.InsightUiState(emptyList(), SampleSessions.baseline, emptyList())
        com.pulsehrv.app.mobile.ui.insight.NightInsightSection(com.pulsehrv.app.mobile.ui.insight.nightSummary(state, SampleSessions.today), onExportPdf = null)
    }

    @Test fun skippedReadings() = shot("skipped_readings") { SkippedReadingsCard(SampleSessions.skips) }

    /** Full-screen pictures for screens that scroll by themselves (a LazyColumn can't sit in [shot]'s scrolling box). */
    private fun screen(name: String, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                PulseHrvTheme { content() }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/phone_$name.png")
    }

    /** The breath line mid-exhale on "Before Sleep" (clock stopped: the wave animates forever). */
    @Test fun pranayamaPacerLine() {
        compose.mainClock.autoAdvance = false
        shot("pranayama_pacer_line") {
            val cfg = com.pulsehrv.app.mobile.pranayama.SessionConfig(com.pulsehrv.app.mobile.pranayama.PranayamaCatalog.byId("before_sleep")!!)
            com.pulsehrv.app.mobile.ui.pranayama.VLineGroovePacerCanvas(
                com.pulsehrv.app.mobile.pranayama.BreathTimeline.build(cfg), elapsedSec = 3 * 28.5 + 20.5, paused = false, calming = true)
        }
    }

    @Test @Config(qualifiers = "+h2400dp") fun settings() = screen("settings") { SettingsScreen(sessionsCount = 42, onShowMessage = {}) }
    @Test @Config(qualifiers = "+h2400dp") fun settings_largeText() = screen("settings_font130", 1.3f) { SettingsScreen(sessionsCount = 42, onShowMessage = {}) }

    // ---- Today (approved design, screens 1 and 2): the list with the floating bar over it
    private val watchOk = WatchStatus(connected = true, charging = false, onWrist = true, measuringSecondsLeft = null)

    private fun today(name: String, state: TodayUiState, now: Long, watch: WatchStatus = watchOk, fontScale: Float = 1f, measuring: String? = null, menu: Boolean = false) =
        screen(name, fontScale) {
            androidx.compose.material3.Surface(color = com.pulsehrv.app.mobile.HealthColors.background) {
                Box {
                    TodayContent(state, watch, now = now)
                    FloatingNav(MainTab.TODAY, {}, measuring, watchBlocker(watch.connected, watch.charging, watch.onWrist), {}, {}, {}, startOpen = menu)
                }
            }
        }

    private val normalDay get() = SampleSessions.todayState(upToHour = 10)
    private val lowDay get() = SampleSessions.todayState(upToHour = 14)
    private val offline = watchOk.copy(connected = false)

    @Test @Config(qualifiers = "w390dp-h1620dp-notnight") fun today_normal() = today("today", normalDay, SampleSessions.at(10))
    @Test @Config(qualifiers = "w390dp-h1620dp-night") fun today_normal_dark() = today("today_dark", normalDay, SampleSessions.at(10))
    @Test @Config(qualifiers = "w390dp-h1760dp-notnight") fun today_low() = today("today_low", lowDay, SampleSessions.at(14), offline)
    @Test @Config(qualifiers = "w390dp-h1760dp-night") fun today_low_dark() = today("today_low_dark", lowDay, SampleSessions.at(14), offline)
    @Test @Config(qualifiers = "w390dp-h2100dp-notnight") fun today_low_largeText() = today("today_low_font130", lowDay, SampleSessions.at(14), offline, fontScale = 1.3f)
    @Test @Config(qualifiers = "w390dp-h844dp-notnight") fun today_empty() = today("today_empty", TodayUiState(noHistory, com.pulsehrv.app.mobile.insights.TodaySummary.of(emptyList(), noHistory, emptyList(), emptyList(), SampleSessions.at(10)), emptyList()), SampleSessions.at(10))
    @Test @Config(qualifiers = "w390dp-h844dp-notnight") fun today_measureMenu() = today("today_measure_menu", normalDay, SampleSessions.at(10), offline, menu = true)
    @Test @Config(qualifiers = "w390dp-h844dp-notnight") fun today_measuring() = today("today_measuring", normalDay, SampleSessions.at(10), watchOk.copy(measuringSecondsLeft = 80), measuring = "1:20")
}
