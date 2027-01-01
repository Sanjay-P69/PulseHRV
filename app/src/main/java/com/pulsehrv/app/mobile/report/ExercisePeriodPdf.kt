package com.pulsehrv.app.mobile.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PdfReportGenerator
import com.pulsehrv.app.mobile.PdfReportGenerator.Tile
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.fitify.Muscles
import com.pulsehrv.app.mobile.strap.StrapExercises
import com.pulsehrv.app.mobile.workout.WorkoutDay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Five weeks of exercise: a calendar, minutes by week, every workout, muscles, and morning heart and HRV. */
object ExercisePeriodPdf {
    const val DAYS = 35
    private val ZONE_COLORS = intArrayOf(0xFF3D8BC0.toInt(), 0xFF2E8540.toInt(), 0xFFB48600.toInt(), 0xFFD2691E.toInt(), 0xFFC0283E.toInt())

    class Done(val workout: FitifyWorkout, val average: Int?, val highest: Int?, val zones: List<Int>)

    /**
     * Fitify's workouts, then strap and Health Connect ones that do not overlap any already listed,
     * so one session shared by two apps is counted once. Only Fitify gives calories.
     */
    fun merge(fitify: List<FitifyWorkout>, others: List<Triple<Long, Long, String>>, from: Long): List<FitifyWorkout> {
        val kept = fitify.filter { it.start >= from }.toMutableList()
        others.filter { it.first >= from && it.second - it.first >= 60_000L }.forEach { (start, end, name) ->
            val taken = kept.any { it.start < end && start < it.start + it.minutes.coerceAtLeast(1) * 60_000L }
            if (!taken) kept += FitifyWorkout(start, name, ((end - start) / 60_000L).toInt(), 0, emptyList(), 0)
        }
        return kept.sortedBy { it.start }
    }

    suspend fun share(context: Context, sessions: List<MeasurementSession>) {
        try {
            val now = System.currentTimeMillis()
            val from = ReportFacts.plusDays(now, 1 - DAYS)
            val store = FitifyStore(context).data.value
            val others = StrapExercises.read(context).map { Triple(it.start, it.end, "Exercise (strap)") } +
                HealthConnectRepository.workouts.value.map { Triple(it.start, it.end, it.title ?: it.type) }
            val age = UserProfile.load(context, HealthConnectRepository.profile.value).ageYears
            val done = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { merge(store.workouts, others, from).map { w ->
                val heart = WorkoutDay.of(listOf(w), emptyMap(), HealthConnectRepository.heartRate(context, w.start, w.start + w.minutes * 60_000L), age).heart
                Done(w, heart?.average, heart?.highest, heart?.zones?.map { it.minutes }.orEmpty())
            } }
            PdfReportGenerator.loadLogo(context)
            val doc = PdfDocument()
            var page: PdfDocument.Page? = null; var no = 0
            draw(done, store.muscles, sessions, now) {
                page?.let { doc.finishPage(it) }
                doc.startPage(PdfDocument.PageInfo.Builder(PdfReportGenerator.PAGE_W, PdfReportGenerator.PAGE_H, ++no).create()).also { page = it }.canvas
            }
            page?.let { doc.finishPage(it) }
            val name = "PulseHRV_Exercise_5weeks_${PdfReportGenerator.fileDayFmt.format(Date(now))}.pdf"
            PdfReportGenerator.saveAndPresentPdf(context, doc, name, "Exercise report ready", "Saved to Downloads/PulseHRV/$name")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Toast.makeText(context, "Could not create the PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun draw(done: List<Done>, muscles: Map<String, Muscles>, sessions: List<MeasurementSession>, now: Long, newPage: () -> Canvas) {
        val g = PdfReportGenerator
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val from = ReportFacts.plusDays(now, 1 - DAYS)
        val short = SimpleDateFormat("d MMM", Locale.getDefault()); val stamp = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())
        val range = "${short.format(Date(from))} to ${short.format(Date(now))}"
        val title = "Exercise report · 5 weeks"
        var no = 1
        var c = newPage()
        var y = g.header(c, p, title, range, "${done.size} workouts")

        val minutes = (0 until DAYS).map { d ->
            val a = ReportFacts.plusDays(from, d); val b = ReportFacts.plusDays(from, d + 1)
            done.filter { it.workout.start in a until b }.sumOf { it.workout.minutes }
        }
        val calories = done.sumOf { it.workout.calories }
        y = g.tileRow(c, p, listOf(
            Tile("Active days", "${minutes.count { it > 0 }}", "of $DAYS"),
            Tile("Minutes", "${minutes.sum()}", "all workouts"),
            Tile("Calories", if (calories > 0) "$calories" else "–", if (calories > 0) "from Fitify only" else "none recorded")
        ), y) + 16f

        // Calendar, one row a week starting on Monday.
        y = g.sectionTitle(c, p, "Day by day, minutes", y)
        val day = Calendar.getInstance().apply { timeInMillis = from }
        val lead = (day.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val cell = g.CW / 7
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.typeface = g.REG; p.textSize = 8f; p.color = g.MUTED
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { i, w -> c.drawText(w, g.M + cell * i + cell / 2, y + 8f, p) }
        y += 12f
        val top = minutes.maxOrNull()?.coerceAtLeast(1) ?: 1
        minutes.forEachIndexed { i, m ->
            val at = lead + i
            val x = g.M + cell * (at % 7); val cy = y + (at / 7) * 30f
            val share = m.toFloat() / top
            p.color = if (m == 0) g.PANEL else Color.argb((60 + 195 * share).toInt(), 0, 105, 92)
            c.drawRoundRect(RectF(x + 2f, cy, x + cell - 2f, cy + 28f), 4f, 4f, p)
            p.color = if (share > 0.5f) Color.WHITE else g.INK
            c.drawText(SimpleDateFormat("d", Locale.getDefault()).format(Date(ReportFacts.plusDays(from, i))), x + cell / 2, cy + 11f, p)
            if (m > 0) c.drawText("$m min", x + cell / 2, cy + 23f, p)
        }
        p.textAlign = Paint.Align.LEFT
        y += ((lead + DAYS + 6) / 7) * 30f + 8f
        p.color = g.MUTED; c.drawText("Darker means more minutes.", g.M, y + 4f, p); y += 16f

        y = g.sectionTitle(c, p, "Minutes by week", y)
        val weeks = ReportFacts.weeklyMinutes(done.map { it.workout.start to it.workout.minutes }, now, 5)
        PdfChrome.bars(c, p, RectF(g.M, y, g.M + g.CW, y + 90f), listOf("4 weeks ago", "3 weeks ago", "2 weeks ago", "Week before", "Last 7 days"), weeks.map { it.toFloat() }, 4) { "${it.toInt()}" }
        g.footer(c, p, no, 0)

        fun next(sub: String) { c = newPage(); no++; y = g.header(c, p, title, range, sub, first = false) }
        fun need(space: Float, sub: String) { if (y + space > g.FOOTER_Y - 10f) { g.footer(c, p, no, 0); next(sub) } }

        next("Each workout")
        y = g.sectionTitle(c, p, "Each workout", y)
        if (done.isEmpty()) y = g.paragraph(c, p, "No workouts recorded in these five weeks.", g.M, y, g.CW, 10f, g.MUTED)
        done.reversed().forEach { d ->
            need(34f, "Each workout")
            p.typeface = g.BOLD; p.textSize = 9f; p.color = g.INK
            c.drawText("${d.workout.name} · ${d.workout.minutes} min", g.M, y + 10f, p)
            p.typeface = g.REG; p.color = g.MUTED
            c.drawText(stamp.format(Date(d.workout.start)), g.M, y + 22f, p)
            c.drawText(if (d.average == null) "No heart rate recorded" else "Heart average ${d.average}, highest ${d.highest}", g.M + 210f, y + 10f, p)
            val total = d.zones.sum()
            if (total > 0) {
                var x = g.M + 210f
                p.style = Paint.Style.FILL
                d.zones.forEachIndexed { i, m -> if (m > 0) { val w = 250f * m / total; p.color = ZONE_COLORS[i]; c.drawRect(x, y + 16f, x + w, y + 22f, p); x += w } }
            }
            y += 30f
            p.color = g.LINE; c.drawRect(g.M, y, g.M + g.CW, y + 0.5f, p)
            y += 4f
        }
        p.textSize = 7.5f; p.color = g.MUTED
        need(16f, "Each workout")
        c.drawText("Bar: time in zones, ${WorkoutDay.ZONE_NAMES.joinToString(", ")} (blue, green, gold, orange, red).", g.M, y + 8f, p)
        y += 20f

        val worked = WorkoutDay.muscleLevels(done.map { it.workout }, muscles)
        if (worked.isNotEmpty()) {
            need(30f + worked.size * 15f, "Muscles")
            y = g.sectionTitle(c, p, "Muscles worked over the five weeks, 1 to 5", y)
            worked.forEach { (name, level) ->
                need(15f, "Muscles")
                p.typeface = g.REG; p.textSize = 9f; p.color = g.INK
                c.drawText(name, g.M, y + 9f, p)
                repeat(5) { i -> p.color = if (i < level) g.ACCENT else g.LINE; c.drawRect(g.M + 130f + i * 30f, y + 2f, g.M + 154f + i * 30f, y + 9f, p) }
                y += 15f
            }
            y += 10f
        }

        val mornings = (0 until DAYS).map { d ->
            val a = ReportFacts.plusDays(from, d); val b = ReportFacts.plusDays(from, d + 1)
            sessions.filter { it.timestamp in a until b && it.isMorning && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.minByOrNull { it.timestamp }
        }
        need(150f, "Heart and HRV")
        y = TrendGraph.draw(c, p, "Morning resting heart, bpm", listOf(TrendGraph.Line("Heart", g.LOW, mornings.map { it?.heartRateAvg?.toFloat() })), short.format(Date(from)), short.format(Date(now)), y, 100f)
        need(150f, "Heart and HRV")
        y = TrendGraph.draw(c, p, "Morning HRV (RMSSD), ms", listOf(TrendGraph.Line("HRV", g.ACCENT, mornings.map { it?.rmssdStandard?.roundToInt()?.toFloat() })), short.format(Date(from)), short.format(Date(now)), y, 100f)
        g.footer(c, p, no, 0)
    }
}
