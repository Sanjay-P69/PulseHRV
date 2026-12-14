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
import com.pulsehrv.app.mobile.ScoreHeroCard
import com.pulsehrv.app.mobile.ui.settings.SettingsScreen
import com.pulsehrv.app.mobile.SkippedReadingsCard
import com.pulsehrv.app.mobile.ui.reading.StackedReadings
import com.pulsehrv.app.mobile.ui.reading.StoryReadingCardContent
import com.pulsehrv.app.mobile.ui.trends.TrendsSection
import com.pulsehrv.app.mobile.ui.feed.WeekStrip
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.ui.reading.Tachogram
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import com.pulsehrv.app.mobile.PeriodReport
import com.pulsehrv.app.mobile.ui.reading.TACHOGRAM_TAG
import com.pulsehrv.app.mobile.ui.trends.MetricTrendChart
import com.pulsehrv.app.mobile.ui.trends.TREND_CHART_TAG
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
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

    @Test fun homeScore() = shot("home_score") { ScoreHeroCard(SampleSessions.latest, noHistory) }
    @Test fun homeScore_largeText() = shot("home_score_font130", 1.3f) { ScoreHeroCard(SampleSessions.latest, noHistory) }
    @Test fun homeScore_noReadings() = shot("home_score_empty") { ScoreHeroCard(null, noHistory) }

    @Test fun readingCard() = shot("reading_card") { StoryReadingCardContent(SampleSessions.latest, noHistory, {}, {}) }
    @Test fun readingCard_withNormal() = shot("reading_card_normal") { StoryReadingCardContent(SampleSessions.latest, SampleSessions.baseline, {}, {}) }
    @Test fun readingCard_lowQuality() = shot("reading_card_low_quality") { StoryReadingCardContent(SampleSessions.lowQuality, noHistory, {}, {}) }

    @Test fun todayReadings() = shot("today_readings") { StackedReadings(SampleSessions.todayReadings, noHistory, {}, {}) }
    @Test fun todayReadings_largeText() = shot("today_readings_font130", 1.3f) { StackedReadings(SampleSessions.todayReadings, noHistory, {}, {}) }

    @Test @Config(qualifiers = "+h2400dp") fun reports() = shot("reports") { ReportSection(SampleSessions.history, SampleSessions.baseline, emptyList(), emptyList(), {}) }
    @Test @Config(qualifiers = "+h2400dp") fun reports_largeText() = shot("reports_font130", 1.3f) { ReportSection(SampleSessions.history, SampleSessions.baseline, emptyList(), emptyList(), {}) }
    @Test @Config(qualifiers = "+h2400dp") fun reports_noReadings() = shot("reports_empty") { ReportSection(emptyList(), SampleSessions.baseline, emptyList(), emptyList(), {}) }

    @Test fun weekStrip() = shot("week_strip") { WeekStrip(ReadingTrends.daily(SampleSessions.history, 7, SampleSessions.today + 12 * 3_600_000L), SampleSessions.baseline.normal?.rmssd) }
    /** About 3½ minutes of beats breathing slowly (RR swings 780–1000 ms), with two beats the filter removed. */
    private val sampleBeats = run {
        var t = 0.0
        (0 until 240).map { i ->
            val ms = (890 + 90 * kotlin.math.sin(t / 5.0 * 2 * Math.PI) + (i * 37 % 23) - 11).toInt().let { if (i == 70) 1450 else if (i == 160) 520 else it }
            t += ms / 1000.0
            i to ms
        }
    }
    private val sampleKept = sampleBeats.map { it.first }.toSet() - setOf(70, 160)

    @Test fun tachogram() = shot("tachogram") { Tachogram(sampleBeats, sampleKept, listOf("coffee")) }

    /** Touch the chart, then picture the whole screen so the floating card (its own window) shows. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun scrubShot(name: String, tag: String, fraction: Float, content: @Composable () -> Unit) {
        compose.setContent { PulseHrvTheme { Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) { content() } } }
        compose.onNodeWithTag(tag)
            .performTouchInput { click(androidx.compose.ui.geometry.Offset(width * fraction, height / 2f)) }
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/phone_$name.png")
    }

    @Test fun tachogram_largeText() = shot("tachogram_font130", 1.3f) { Tachogram(sampleBeats, sampleKept, listOf("coffee")) }
    @Test fun tachogram_scrub() = scrubShot("tachogram_scrub", TACHOGRAM_TAG, 0.98f) {
        androidx.compose.foundation.layout.Column { androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 200.dp)); Tachogram(sampleBeats, sampleKept, listOf("coffee")) }
    }

    private val rmssdStats get() = PeriodReport.stats(SampleSessions.history, PeriodReport.Metric.RMSSD, 7, SampleSessions.baseline, SampleSessions.today + 12 * 3_600_000L)
    @Test fun trendChart() = shot("trend_chart") { MetricTrendChart(rmssdStats, rmssdStats.points) }
    @Test fun trendChart_largeText() = shot("trend_chart_font130", 1.3f) { MetricTrendChart(rmssdStats, rmssdStats.points) }
    @Test fun trendChart_scrub() = scrubShot("trend_chart_scrub", TREND_CHART_TAG, 0.03f) {
        androidx.compose.foundation.layout.Column { androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 200.dp)); MetricTrendChart(rmssdStats, rmssdStats.points) }
    }

    @Test @Config(qualifiers = "+h2400dp") fun trends() = shot("trends") { TrendsSection(SampleSessions.history, SampleSessions.baseline, sleep = emptyList(), workouts = emptyList()) }

    @Test fun advancedMeasures() = shot("advanced_measures") { AdvancedMeasures(SampleSessions.latest) }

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

    @Test @Config(qualifiers = "+h2400dp") fun settings() = screen("settings") { SettingsScreen(sessionsCount = 42, onShowMessage = {}) }
    @Test @Config(qualifiers = "+h2400dp") fun settings_largeText() = screen("settings_font130", 1.3f) { SettingsScreen(sessionsCount = 42, onShowMessage = {}) }
}
