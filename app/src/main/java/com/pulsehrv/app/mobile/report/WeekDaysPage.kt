package com.pulsehrv.app.mobile.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PdfReportGenerator
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.strap.StrapExercises
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** The 7- and 30-day reports' page of days: one line each for HRV, sleep, exercise and breathing. */
object WeekDaysPage {
    class Day(val start: Long, val hrv: Float?, val sleepMin: Long?, val exerciseMin: Int, val breathingMin: Int)

    fun days(context: Context, rows: List<MeasurementSession>, last: Long, count: Int): List<Day> {
        val sleeps = HealthConnectRepository.sleep.value
        val byStart = sleeps.associateBy { ReportFacts.Span(it.start, it.end) }
        val nights = ReportFacts.nights(byStart.keys.toList(), last, count)
        val exercise = ExercisePeriodPdf.merge(FitifyStore(context).data.value.workouts,
            StrapExercises.read(context).map { Triple(it.start, it.end, "Exercise (strap)") } +
                HealthConnectRepository.workouts.value.map { Triple(it.start, it.end, it.title ?: it.type) },
            ReportFacts.plusDays(last, 1 - count))
        val breathing = PracticeStore(context).data.value.history.map { it.timestamp to it.durationSec }
        return nights.map { (start, night) ->
            val end = ReportFacts.plusDays(start, 1)
            val clean = rows.filter { it.timestamp in start until end && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
            val done = exercise.filter { it.start in start until end }.sumOf { it.minutes }
            Day(start, clean.map { it.rmssdStandard }.average().takeIf { !it.isNaN() }?.toFloat(),
                night?.let { byStart[it] }?.let(com.pulsehrv.app.mobile.insights.SleepTrend::asleepMinutes), done, (breathing.filter { it.first in start until end }.sumOf { it.second } / 60f).roundToInt())
        }
    }

    /** One sentence on how HRV moved against the stretch before, and on sleep. */
    fun verdict(days: List<Day>, rows: List<MeasurementSession>, before: List<MeasurementSession>): String {
        fun mean(l: List<MeasurementSession>) = l.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.map { it.rmssdStandard }.average().takeIf { !it.isNaN() }
        val now = mean(rows) ?: return "No clean readings in this period."
        val was = mean(before)
        val hrv = if (was == null) "Average HRV ${now.roundToInt()} ms; no earlier period to compare."
        else (now - was).roundToInt().let { d -> if (d == 0) "HRV the same as the ${days.size} days before, ${now.roundToInt()} ms." else "HRV ${if (d > 0) "up" else "down"} ${kotlin.math.abs(d)} ms on the ${days.size} days before, at ${now.roundToInt()} ms." }
        val slept = days.mapNotNull { it.sleepMin }
        val sleep = if (slept.isEmpty()) "No sleep was recorded." else slept.average().roundToInt().let { "Sleep averaged ${it / 60} h ${it % 60} min over ${slept.size} nights." }
        return "$hrv $sleep"
    }

    fun draw(c: Canvas, p: Paint, days: List<Day>, y0: Float): Float {
        val g = PdfReportGenerator
        val m = g.M
        val cols = floatArrayOf(m + 6f, m + 130f, m + 235f, m + 340f, m + 445f)
        var y = y0
        p.style = Paint.Style.FILL; p.color = g.PANEL
        c.drawRect(m, y, m + g.CW, y + 18f, p)
        p.typeface = g.BOLD; p.textSize = 8f; p.color = g.MUTED
        listOf("DAY", "HRV, ms", "SLEEP", "EXERCISE", "BREATHING").forEachIndexed { i, h -> c.drawText(h, cols[i], y + 12f, p) }
        y += 18f
        val best = days.mapNotNull { it.hrv }.maxOrNull(); val worst = days.mapNotNull { it.hrv }.minOrNull()
        val date = SimpleDateFormat("EEE d MMM", Locale.getDefault())
        val row = ((g.FOOTER_Y - 40f - y) / days.size.coerceAtLeast(1)).coerceAtMost(24f)
        p.textSize = 9f
        days.forEach { d ->
            p.typeface = g.REG; p.color = g.INK
            val base = y + row / 2 + 3f
            c.drawText(date.format(Date(d.start)), cols[0], base, p)
            val mark = when { d.hrv == null || best == worst -> ""; d.hrv == best -> "  best"; d.hrv == worst -> "  lowest"; else -> "" }
            c.drawText((d.hrv?.let { "${it.roundToInt()}" } ?: "–") + mark, cols[1], base, p)
            c.drawText(d.sleepMin?.let { "${it / 60} h ${it % 60} min" } ?: "–", cols[2], base, p)
            c.drawText(if (d.exerciseMin > 0) "${d.exerciseMin} min" else "–", cols[3], base, p)
            c.drawText(if (d.breathingMin > 0) "${d.breathingMin} min" else "–", cols[4], base, p)
            y += row
            p.color = g.LINE
            c.drawRect(m, y, m + g.CW, y + 0.6f, p)
        }
        p.textSize = 7.5f; p.color = g.MUTED
        c.drawText("A dash means nothing was recorded that day.", m, y + 12f, p)
        return y + 16f
    }
}
