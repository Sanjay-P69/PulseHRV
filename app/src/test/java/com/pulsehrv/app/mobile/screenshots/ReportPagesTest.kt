package com.pulsehrv.app.mobile.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulsehrv.app.mobile.NightPdfReport
import com.pulsehrv.app.mobile.PdfReportGenerator
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.insights.nightSummary
import com.pulsehrv.app.mobile.report.ExerciseContext
import com.pulsehrv.app.mobile.report.ExercisePeriodPdf
import com.pulsehrv.app.mobile.report.SleepPeriodPdf
import com.pulsehrv.app.mobile.report.WeekDaysPage
import com.pulsehrv.app.mobile.ui.workout.WorkoutPdf
import com.pulsehrv.app.mobile.workout.WorkoutDay
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every report's pages to pictures in build/screenshots, so their layout can be looked at. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReportPagesTest {
    private val today = SampleSessions.today
    private val sessions = SampleSessions.history + SampleSessions.nights + SampleSessions.todayReadings

    private fun picture(name: String, draw: (() -> Canvas) -> Unit) {
        PdfReportGenerator.loadLogo(ApplicationProvider.getApplicationContext())
        val pages = mutableListOf<Bitmap>()
        draw {
            val b = Bitmap.createBitmap(1190, 1684, Bitmap.Config.ARGB_8888).also { pages += it }
            Canvas(b).apply { drawColor(android.graphics.Color.WHITE); scale(2f, 2f) }
        }
        java.io.File("build/screenshots").mkdirs()
        pages.forEachIndexed { i, b -> java.io.File("build/screenshots/report_${name}_$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private val baseline get() = ReadingInsights.baseline(sessions, today + 24 * 3600_000L)

    @Test fun reading() = picture("reading") { page ->
        val s = sessions.filter { it.timestamp >= today }.maxBy { it.timestamp }
        PdfReportGenerator.drawReadingPage(page(), s, ReadingInsights.baseline(sessions, s.timestamp), null, 0.2, false, sessions, page)
    }

    @Test fun night() = picture("night") { page ->
        NightPdfReport.draw(page(), nightSummary(sessions, baseline, emptyList(), today), sessions.filter { it.timestamp < today + 7 * 3600_000L }.takeLast(6), baseline, page)
    }

    @Test fun day() = picture("day") { page ->
        val day = sessions.filter { it.timestamp >= today }.sortedBy { it.timestamp }
        PdfReportGenerator.drawDayPage1(page(), day, sessions, baseline, today, 2, listOf(today + 8 * 3600_000L to today + 8 * 3600_000L + 600_000L))
        PdfReportGenerator.drawDayPage2(page(), day, baseline, today, 2)
    }

    @Test fun weekDays() = picture("week") { page ->
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val days = WeekDaysPage.days(context, sessions, today + 12 * 3600_000L, 7)
        val c = page(); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        var y = PdfReportGenerator.header(c, p, "7-day HRV report", "sample week", "")
        y = PdfReportGenerator.paragraph(c, p, WeekDaysPage.verdict(days, sessions.filter { it.timestamp >= today - 6 * 24 * 3600_000L }, sessions.filter { it.timestamp < today - 6 * 24 * 3600_000L }),
            PdfReportGenerator.M, y, PdfReportGenerator.CW, 14f, PdfReportGenerator.INK, bold = true) + 12f
        WeekDaysPage.draw(c, p, days, y)
        PdfReportGenerator.footer(c, p, 1, 3)
    }

    @Test fun sleepSixty() = picture("sleep60") { page ->
        val h = 3600_000L
        val nights = (59 downTo 0).map { back ->
            val day = today - back * 24 * h
            if (back % 11 == 3) SleepPeriodPdf.Night(day, null, null, emptyMap(), null, null, null, null)
            else SleepPeriodPdf.Night(day, day + h, day + 7 * h, mapOf("Deep" to 50L + back % 20, "REM" to 70L, "Light" to 180L - back % 30, "Awake" to 15L),
                300L + back % 40, 50 + back % 8, 60 + back % 6, 40f + back % 13)
        }
        SleepPeriodPdf.draw(nights, SleepPeriodPdf.pages(60), page)
    }

    @Test fun exerciseWeeks() = picture("exercise5w") { page ->
        val done = (0 until 14).map { i ->
            val w = com.pulsehrv.app.mobile.fitify.FitifyWorkout(today - (33 - i * 2) * 24 * 3600_000L + 9 * 3600_000L, "Strength Sets", 20 + i, 150 + i * 5,
                listOf(com.pulsehrv.app.mobile.fitify.FitifyExercise("Bridges", List(3) { com.pulsehrv.app.mobile.fitify.FitifySet(10, false) })), 1)
            ExercisePeriodPdf.Done(w, 100 + i, 140 + i, listOf(4, 8, 6, 3, 0))
        }
        ExercisePeriodPdf.draw(done, mapOf("Bridges" to com.pulsehrv.app.mobile.fitify.Muscles(false, mapOf("Glutes" to 4, "Hamstrings" to 2))), sessions, today + 12 * 3600_000L, page)
    }

    @Test fun workout() = picture("workout") { page ->
        val start = today + 9 * 3600_000L
        val workouts = listOf(com.pulsehrv.app.mobile.fitify.FitifyWorkout(start, "Strength Sets", 24, 208,
            listOf("Bridges", "Superman").map { com.pulsehrv.app.mobile.fitify.FitifyExercise(it, List(3) { com.pulsehrv.app.mobile.fitify.FitifySet(10, false) }) }, 2))
        val muscles = mapOf("Bridges" to com.pulsehrv.app.mobile.fitify.Muscles(false, mapOf("Glutes" to 4)))
        val hr = (0..24).map { start + it * 60_000L to (100 + 40 * kotlin.math.sin(it / 5.0)).toInt() }
        WorkoutPdf.draw(WorkoutDay.of(workouts, muscles, hr, 58), muscles, 58, around = ExerciseContext(listOf(60, 90, 45, 110), 44f, 31f, 48f), newPage = page)
    }
}
