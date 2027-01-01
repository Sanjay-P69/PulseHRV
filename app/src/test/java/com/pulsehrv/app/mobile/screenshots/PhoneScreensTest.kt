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
import com.pulsehrv.app.mobile.PulseHrvTheme
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ui.main.FloatingNav
import com.pulsehrv.app.mobile.ui.main.MainTab
import com.pulsehrv.app.mobile.ui.main.watchBlocker
import com.pulsehrv.app.mobile.ui.reading.AdvancedMeasures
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


    @Test @Config(qualifiers = "+h1600dp") fun advancedMeasures() = shot("advanced_measures") { AdvancedMeasures(SampleSessions.latest, SampleSessions.baseline) }

    @Test fun privacyPolicy() = screen("privacy_policy") {
        com.pulsehrv.app.mobile.PrivacyPolicyScreen(androidx.compose.ui.platform.LocalContext.current.resources.openRawResource(com.pulsehrv.app.mobile.R.raw.privacy_policy).bufferedReader().readText(), {}, {})
    }

    @Test fun fitifyPastImports() = shot("fitify_past_imports") {
        com.pulsehrv.app.mobile.ui.fitify.FitifyCardContent(
            emptyList(), com.pulsehrv.app.mobile.fitify.FitifyImportState.Idle,
            record = com.pulsehrv.app.mobile.ui.fitify.FitifyRecord(
                progress = "Read back to August 2026, about 8 % of 2023 to today.",
                runs = listOf(
                    "22 Dec, 11:40 am · 5-minute test" to "The test time was over. Ended 22 Dec, 11:45 am. 1 weeks, 6 workouts, 2 exercises read.",
                    "21 Dec, 11:05 pm" to "Cut off: Android or the phone stopped it. Last saved 22 Dec, 6:59 am. 17 weeks, 259 workouts, 195 exercises read."
                )
            ),
            showRuns = true, onImport = {}
        )
    }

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

    @Test @Config(qualifiers = "w390dp-h1300dp-notnight") fun customiseToday() = screen("customise_today") { com.pulsehrv.app.mobile.ui.settings.CustomiseTodayPage() }

    @Test @Config(qualifiers = "w390dp-h844dp-notnight") fun averageLines() = screen("average_lines") { com.pulsehrv.app.mobile.ui.settings.AverageLinesPage() }

    @Test @Config(qualifiers = "w390dp-h900dp-night") fun fitness() = screen("fitness_card") { com.pulsehrv.app.mobile.ui.today.FitnessCard(com.pulsehrv.app.mobile.ReadingTrends.dayStart(SampleSessions.at(10))) }

    @Test @Config(qualifiers = "w390dp-h1620dp-notnight") fun today_normal() = today("today", normalDay, SampleSessions.at(10))
    @Test @Config(qualifiers = "w390dp-h1620dp-night") fun today_normal_dark() = today("today_dark", normalDay, SampleSessions.at(10))
    @Test @Config(qualifiers = "w390dp-h1760dp-notnight") fun today_low() = today("today_low", lowDay, SampleSessions.at(14), offline)
    @Test @Config(qualifiers = "w390dp-h1760dp-night") fun today_low_dark() = today("today_low_dark", lowDay, SampleSessions.at(14), offline)
    @Test @Config(qualifiers = "w390dp-h2100dp-notnight") fun today_low_largeText() = today("today_low_font130", lowDay, SampleSessions.at(14), offline, fontScale = 1.3f)
    @Test @Config(qualifiers = "w390dp-h1900dp-night") fun today_evening() = today("today_evening", lowDay, SampleSessions.at(18))
    @Test @Config(qualifiers = "w390dp-h1900dp-night") fun today_earlyMorning() = today("today_before_ten", SampleSessions.todayState(upToHour = 8), SampleSessions.at(8))
    @Test @Config(qualifiers = "w390dp-h844dp-notnight") fun today_empty() = today("today_empty", TodayUiState(noHistory, com.pulsehrv.app.mobile.insights.TodaySummary.of(emptyList(), noHistory, emptyList(), emptyList(), SampleSessions.at(10)), emptyList()), SampleSessions.at(10))
    @Test @Config(qualifiers = "w390dp-h844dp-notnight") fun today_measureMenu() = today("today_measure_menu", normalDay, SampleSessions.at(10), offline, menu = true)
    @Test @Config(qualifiers = "w390dp-h844dp-notnight") fun today_measuring() = today("today_measuring", normalDay, SampleSessions.at(10), watchOk.copy(measuringSecondsLeft = 80), measuring = "1:20")
}
