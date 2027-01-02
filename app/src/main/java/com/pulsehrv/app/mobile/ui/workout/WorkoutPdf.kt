package com.pulsehrv.app.mobile.ui.workout

import com.pulsehrv.app.mobile.report.PdfChrome
import com.pulsehrv.app.mobile.report.ExerciseContext
import kotlin.math.roundToInt
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.graphics.PathParser
import com.pulsehrv.app.mobile.PdfReportGenerator
import com.pulsehrv.app.mobile.fitify.Muscles
import com.pulsehrv.app.mobile.insights.StrapWorkout
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.ExerciseKind
import com.pulsehrv.app.mobile.workout.WorkoutDay
import com.pulsehrv.app.mobile.workout.Vo2Max
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The workout report as an A4 PDF: a teal title band, three totals, the body front and back shaded by how hard each muscle
 * worked, heart rate with its zones, then every exercise with a symbol for its kind. Print colours are fixed: a PDF does not
 * follow the phone's theme.
 */
object WorkoutPdf {
    private const val INK = 0xFF171D1B.toInt(); private const val SUB = 0xFF3F4946.toInt(); private const val TEAL = 0xFF006A60.toInt()
    private const val CARD = 0xFFEFF5F2.toInt(); private const val TRACK = 0xFFDDE4E1.toInt(); private const val WHITE = 0xFFFFFFFF.toInt()
    private val LEVELS = intArrayOf(0xFFB5DCD5.toInt(), 0xFF7FC0B6.toInt(), 0xFF3F9C90.toInt(), 0xFF006A60.toInt(), 0xFF003B35.toInt())
    private val ZONES = intArrayOf(0xFF3D8BC0.toInt(), 0xFF2E8540.toInt(), 0xFFB48600.toInt(), 0xFFD2691E.toInt(), 0xFFC0283E.toInt())
    private val KIND_BG = mapOf(ExerciseKind.STRETCH to 0xFF7FC0B6.toInt(), ExerciseKind.CARDIO to 0xFFD2691E.toInt(), ExerciseKind.PUSH to 0xFF4F6BB5.toInt(),
        ExerciseKind.LEGS to 0xFF2E8540.toInt(), ExerciseKind.GLUTES to 0xFF8E5BB5.toInt(), ExerciseKind.CORE to 0xFFB48600.toInt(), ExerciseKind.BACK to 0xFF3D8BC0.toInt())

    fun share(context: Context, day: WorkoutDay, muscles: Map<String, Muscles>, age: Int?, vo2: Vo2Max? = null, strap: StrapWorkout? = null,
              recorded: List<LongRange> = emptyList(), week: List<DayEffort?> = emptyList(), around: ExerciseContext? = null) {
        try { PdfReportGenerator.sharePdfFile(context, make(context, day, muscles, age, vo2, strap, recorded, week, around)) }
        catch (e: Exception) { Toast.makeText(context, "Could not make the PDF.", Toast.LENGTH_LONG).show() }
    }

    private fun paint(color: Int, size: Float = 11f, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = size; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }

    /** A 24 × 24 line drawing at (x, y), [size] wide. */
    private fun Canvas.symbol(path: String, x: Float, y: Float, size: Float, color: Int) {
        val p = PathParser.createPathFromPathData(path) ?: return
        save(); translate(x, y); scale(size / 24f, size / 24f)
        drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = color })
        restore()
    }

    private fun Canvas.figure(parts: List<Part>, levels: Map<String, Int>, x: Float, y: Float, w: Float) {
        val k = w / 100f; val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        for (p in parts) {
            fill.color = p.muscle?.let { levels[it] }?.let { LEVELS[it.coerceIn(1, 5) - 1] } ?: TRACK
            val xs = if (p.pair) listOf(p.x, 100f - p.x - p.w) else listOf(p.x)
            xs.forEach { px -> drawRoundRect(RectF(x + px * k, y + p.y * k, x + (px + p.w) * k, y + (p.y + p.h) * k), p.round * k, p.round * k, fill) }
        }
    }

    fun make(context: Context, day: WorkoutDay, muscles: Map<String, Muscles>, age: Int?, vo2: Vo2Max? = null, strap: StrapWorkout? = null,
             recorded: List<LongRange> = emptyList(), week: List<DayEffort?> = emptyList(), around: ExerciseContext? = null): File {
        com.pulsehrv.app.mobile.PdfReportGenerator.loadLogo(context)
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null; var no = 0
        draw(day, muscles, age, vo2, strap, recorded, week, around, newPage = {
            page?.let { doc.finishPage(it) }
            doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++no).create()).also { page = it }.canvas
        })
        page?.let { doc.finishPage(it) }
        val first = day.workouts.first()
        val f = File(context.cacheDir, "PulseHRV_Workout_${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(first.start))}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    /** Draws the report on A4 pages (595 × 842 points); [newPage] gives the canvas of the next page. */
    fun draw(day: WorkoutDay, muscles: Map<String, Muscles>, age: Int?, vo2: Vo2Max? = null, strap: StrapWorkout? = null,
             recorded: List<LongRange> = emptyList(), week: List<DayEffort?> = emptyList(), around: ExerciseContext? = null, newPage: () -> Canvas) {
        val w = 595f; val h = 842f; val m = 40f
        var c = newPage()
        var no = 1
        val chrome = Paint(Paint.ANTI_ALIAS_FLAG)
        var y = 0f
        val date = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()); val t = SimpleDateFormat("h:mm a", Locale.getDefault())
        val first = day.workouts.first(); val last = day.workouts.last()
        fun card(top: Float, height: Float) = c.drawRoundRect(RectF(m, top, w - m, top + height), 14f, 14f, paint(CARD))
        fun need(space: Float) {
            if (y + space < h - m) return
            PdfChrome.footer(c, chrome, no++, 0)
            c = newPage(); y = m
        }

        y = PdfChrome.header(c, chrome, "Workout report", date.format(Date(first.start)), "${t.format(Date(first.start))} to ${t.format(Date(last.start + last.minutes * 60_000L))}") + 8f

        // Three totals with symbols
        val tw = (w - 2 * m - 20f) / 3
        listOf(Triple("${day.minutes}", "minutes", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 7v5l3 2"),
            Triple("${day.calories}", "calories", "M12 3c3 4 6 6 6 10a6 6 0 0 1-12 0c0-2 1-4 3-5 0 2 1 3 2 3 0-3 0-5 1-8z"),
            Triple("${day.workouts.sumOf { it.exercises.size }}", "exercises in ${day.workouts.size} workouts", ExerciseKind.STRENGTH.path)).forEachIndexed { i, (v, label, icon) ->
            val x = m + i * (tw + 10f)
            c.drawRoundRect(RectF(x, y, x + tw, y + 66f), 14f, 14f, paint(CARD))
            c.symbol(icon, x + 12f, y + 12f, 18f, TEAL)
            c.drawText(v, x + 12f, y + 50f, paint(INK, 20f, true))
            c.drawText(label, x + 12f + paint(INK, 20f, true).measureText(v) + 6f, y + 50f, paint(SUB, 10f))
        }
        y += 86f

        // Muscles: body front and back, and the list
        if (day.muscles.isNotEmpty()) {
            val lv = day.muscles.toMap()
            card(y, 226f)
            c.drawText("Muscles worked", m + 16f, y + 24f, paint(INK, 14f, true))
            c.drawText("darker = worked harder, 1 to 5", m + 16f, y + 40f, paint(SUB, 9.5f))
            c.figure(bodyFront, lv, m + 16f, y + 48f, 76f); c.figure(bodyBack, lv, m + 104f, y + 48f, 76f)
            c.drawText("Front", m + 40f, y + 220f, paint(SUB, 9f)); c.drawText("Back", m + 130f, y + 220f, paint(SUB, 9f))
            var ly = y + 62f
            day.muscles.take(9).forEach { (name, l) ->
                c.drawText(name, m + 210f, ly, paint(INK, 11f))
                repeat(5) { i -> c.drawRoundRect(RectF(m + 330f + i * 24f, ly - 9f, m + 350f + i * 24f, ly - 1f), 2f, 2f, paint(if (i < l) LEVELS[l - 1] else TRACK)) }
                c.drawText("$l of 5", m + 460f, ly, paint(SUB, 10f)); ly += 17f
            }
            y += 242f
        }

        // Heart rate and zones
        day.heart?.let { hr ->
            need(130f); card(y, 116f)
            c.symbol("M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z", m + 16f, y + 12f, 16f, 0xFFC0283E.toInt())
            c.drawText("Heart rate", m + 38f, y + 25f, paint(INK, 14f, true))
            val source = when { strap == null -> "From watch"; strap.mostlyStrap -> "From the strap"; else -> "Strap and watch" }
            c.drawText(source, w - m - 16f - paint(SUB, 10f).measureText(source), y + 25f, paint(SUB, 10f))
            c.drawText("average ${hr.average} bpm · highest ${hr.highest} bpm · zones for age ${age ?: 40}", m + 16f, y + 46f, paint(SUB, 10.5f))
            val total = hr.zones.sumOf { it.minutes }.coerceAtLeast(1); var x = m + 16f; val bw = w - 2 * m - 32f
            hr.zones.forEachIndexed { i, z -> if (z.minutes > 0) { val zw = bw * z.minutes / total; c.drawRoundRect(RectF(x, y + 56f, x + zw - 2f, y + 68f), 3f, 3f, paint(ZONES[i])); x += zw } }
            hr.zones.forEachIndexed { i, z ->
                val lx = m + 16f + (i % 3) * 170f; val lyy = y + 86f + (i / 3) * 16f
                c.drawCircle(lx + 4f, lyy - 4f, 4f, paint(ZONES[i]))
                c.drawText("${z.name} ${z.fromBpm}–${z.toBpm}: ${z.minutes} min", lx + 12f, lyy, paint(INK, 10f))
            }
            y += 132f

            // Heart rate over time, one graph for each block of workouts
            val spans = HeartTimeline.exercises(day.workouts, recorded)
            HeartTimeline.blocks(day.workouts).forEach { block ->
                val start = block.minOf { it.start }; val end = block.maxOf { it.start + it.minutes * 60_000L }
                val samples = hr.samples.filter { it.first in (start - 60_000L)..(end + 120_000L) }
                if (samples.size < 2) return@forEach
                val mine = spans.filter { it.from >= start - 30 * 60_000L && it.from < end + 30 * 60_000L }
                val height = heartGraphHeight(mine) + 16f
                need(height + 16f); card(y, height)
                c.heartGraph(block, samples, mine, hr.zones, ZONES, m + 16f, w - m - 16f, y + 8f)
                y += height + 16f
            }
        }

        // The week's effort
        if (week.any { it is DayEffort.Points }) {
            need(120f); card(y, 108f)
            c.drawText("Effort this week", m + 16f, y + 22f, paint(INK, 14f, true))
            c.weekGraph(week, m + 16f, w - m - 16f, y + 24f)
            y += 124f
        }

        around?.let { a ->
            need(118f); card(y, 108f)
            c.drawText("Against the 3 weeks before, minutes", m + 16f, y + 22f, paint(INK, 14f, true))
            PdfChrome.bars(c, chrome, RectF(m + 16f, y + 30f, w - m - 16f, y + 102f), listOf("3 weeks before", "2 weeks before", "Week before", "That week"), a.weeks.map { it.toFloat() }, 3) { "${it.toInt()}" }
            y += 124f
            if (a.before != null || a.after != null || a.nextMorning != null) {
                need(70f); card(y, 62f)
                c.drawText("HRV around this exercise, ms", m + 16f, y + 24f, paint(INK, 14f, true))
                fun say(v: Float?) = v?.let { "${it.roundToInt()}" } ?: "no reading"
                c.drawText("Before: ${say(a.before)}     After: ${say(a.after)}     Next morning: ${say(a.nextMorning)}", m + 16f, y + 46f, paint(SUB, 11f))
                y += 76f
            }
        }

        // Chest strap, part by part
        strap?.let { s ->
            val height = 56f + s.parts.size * 16f + (if (s.watchAverage != null) 16f else 0f) + (if (s.recovery != null) 18f else 0f)
            need(height + 16f); card(y, height)
            c.drawText("Chest strap", m + 16f, y + 25f, paint(INK, 14f, true))
            c.drawText("recorded ${s.heardMin} of ${s.totalMin} min · average ${s.average} · highest ${s.highest} · lowest ${s.lowest} bpm", m + 16f, y + 44f, paint(SUB, 10.5f))
            var line = y + 60f
            s.parts.forEach { part ->
                c.drawText("${part.name}, ${part.minutes} min: " + (if (part.average == null) "strap heard none" else "average ${part.average}, highest ${part.highest} bpm" + if (part.heardMin < part.minutes) " (strap heard ${part.heardMin} min)" else ""), m + 16f, line, paint(INK, 10.5f))
                line += 16f
            }
            s.watchAverage?.let { c.drawText("Watch, for comparison: average $it, highest ${s.watchHighest} bpm", m + 16f, line, paint(SUB, 10f)); line += 16f }
            s.recovery?.let { c.drawText("Heart rate fell $it bpm in the first minute after finishing: ${if (it >= 20) "quick" else if (it >= 12) "normal" else "slow"} recovery.", m + 16f, line + 2f, paint(INK, 10.5f)) }
            y += height + 16f
        }

        // Fitness
        vo2?.let { v ->
            need(76f); card(y, 62f)
            c.symbol("M4 18a8 8 0 1 1 16 0M12 18l4-6", m + 16f, y + 14f, 18f, TEAL)
            c.drawText("Fitness, VO2 max", m + 42f, y + 28f, paint(INK, 14f, true))
            val big = paint(INK, 20f, true); val vx = w - m - 16f - big.measureText(v.shown) - 70f
            c.drawText(v.shown, vx, y + 34f, big); c.drawText("ml/kg/min", vx + big.measureText(v.shown) + 6f, y + 34f, paint(SUB, 10f))
            c.drawText(if (v.measured) "Measured ${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(v.date))}, shared through Health Connect. Higher is fitter."
                else "Rough estimate from your morning pulse of ${v.restingBpm} bpm and your age. Higher is fitter.", m + 16f, y + 50f, paint(SUB, 10f))
            y += 76f
        }

        // Every exercise with its symbol
        need(40f)
        c.drawText("Exercises", m, y + 16f, paint(INK, 14f, true)); y += 28f
        day.workouts.forEach { wk ->
            need(62f) // the title stays with its first exercise
            c.drawText("${wk.name}  ·  ${t.format(Date(wk.start))}  ·  ${wk.minutes} min  ·  ${wk.calories} cal", m, y + 12f, paint(TEAL, 11.5f, true)); y += 20f
            wk.exercises.forEach { e ->
                need(40f)
                val kind = ExerciseKind.of(e.name)
                c.drawRoundRect(RectF(m, y, w - m, y + 34f), 8f, 8f, paint(CARD))
                c.drawRoundRect(RectF(m + 6f, y + 5f, m + 30f, y + 29f), 6f, 6f, paint(KIND_BG[kind] ?: TEAL))
                c.symbol(kind.path, m + 9f, y + 8f, 18f, WHITE)
                c.drawText(e.name, m + 40f, y + 15f, paint(INK, 11f, true))
                c.drawText("${kind.label} · ${e.summary}", m + 40f, y + 28f, paint(SUB, 9.5f))
                muscles[e.name]?.let { mu ->
                    val words = (if (mu.stretch) "Stretch: " else "") + mu.levels.entries.sortedByDescending { it.value }.take(3).joinToString(" · ") { "${it.key} ${it.value}" }
                    val p = paint(SUB, 9.5f); c.drawText(words, w - m - 8f - p.measureText(words), y + 21f, p)
                }
                y += 38f
            }
            y += 6f
        }
        need(24f)
        c.drawText("From Fitify, your watch${if (strap != null) " and your chest strap" else ""} · made by PulseHRV, for your own records, not for diagnosis.", m, y + 16f, paint(SUB, 8.5f))
        PdfChrome.footer(c, chrome, no, 0)
    }
}
