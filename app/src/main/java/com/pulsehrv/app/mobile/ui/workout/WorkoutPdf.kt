package com.pulsehrv.app.mobile.ui.workout

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import com.pulsehrv.app.mobile.PdfReportGenerator
import com.pulsehrv.app.mobile.fitify.Muscles
import com.pulsehrv.app.mobile.workout.WorkoutDay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The workout report as a plain A4 PDF (more pages when there are many exercises), shared like the reading PDFs. */
object WorkoutPdf {
    // Print colours on white paper, fixed: a PDF does not follow the phone's theme.
    private const val INK = 0xFF171D1B.toInt(); private const val SUB = 0xFF3F4946.toInt(); private const val TEAL = 0xFF006A60.toInt(); private const val TRACK = 0xFFDDE4E1.toInt()

    fun share(context: Context, day: WorkoutDay, muscles: Map<String, Muscles>, age: Int?) {
        try {
            val f = make(context, day, muscles, age)
            PdfReportGenerator.sharePdfFile(context, f)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not make the PDF.", Toast.LENGTH_LONG).show()
        }
    }

    fun make(context: Context, day: WorkoutDay, muscles: Map<String, Muscles>, age: Int?): File {
        val doc = PdfDocument()
        val w = 595; val h = 842; val m = 48f
        var pageNo = 0
        var page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, ++pageNo).create())
        var c = page.canvas
        var y = m
        val big = Paint().apply { color = INK; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val head = Paint().apply { color = INK; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val body = Paint().apply { color = INK; textSize = 11f; isAntiAlias = true }
        val sub = Paint().apply { color = SUB; textSize = 10f; isAntiAlias = true }
        val fill = Paint().apply { isAntiAlias = true }
        fun need(space: Float) {
            if (y + space < h - m) return
            doc.finishPage(page); page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, ++pageNo).create()); c = page.canvas; y = m
        }
        fun line(t: String, p: Paint, gap: Float = 16f) { need(gap); c.drawText(t, m, y, p); y += gap }
        val d = SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault()); val t = SimpleDateFormat("h:mm a", Locale.getDefault())
        line("PulseHRV workout report", big, 28f)
        line("${d.format(Date(day.workouts.first().start))}, from ${t.format(Date(day.workouts.first().start))}", sub, 22f)
        line("${day.minutes} minutes · ${day.calories} calories · ${day.workouts.size} workouts (from Fitify)", body, 26f)
        if (day.muscles.isNotEmpty()) {
            line("Muscles worked (1 light, 5 most)", head, 20f)
            day.muscles.forEach { (k, lv) ->
                need(16f); c.drawText(k, m, y, body)
                repeat(5) { i -> fill.color = if (i < lv) TEAL else TRACK; c.drawRect(m + 150f + i * 22f, y - 8f, m + 168f + i * 22f, y, fill) }
                c.drawText("$lv of 5", m + 270f, y, body); y += 16f
            }
            y += 10f
        }
        day.heart?.let { hr ->
            line("Heart rate (from Samsung)", head, 20f)
            line("Average ${hr.average} bpm, highest ${hr.highest} bpm" + if (age == null) " · zones for age 40" else " · zones for age $age", body, 18f)
            hr.zones.forEach { z -> line("${z.name}: ${z.fromBpm}–${z.toBpm} bpm, ${z.minutes} min", body) }
            y += 10f
        }
        line("Exercises", head, 20f)
        day.workouts.forEach { wk ->
            line("${wk.name} · ${t.format(Date(wk.start))} · ${wk.minutes} min · ${wk.calories} cal", head.apply { textSize = 12f }, 18f)
            wk.exercises.forEach { e ->
                line("${e.name}: ${e.summary}", body, 14f)
                muscles[e.name]?.let { mu -> line("   " + mu.levels.entries.sortedByDescending { it.value }.take(3).joinToString(" · ") { "${it.key} ${it.value}" }, sub, 14f) }
            }
            y += 6f
        }
        doc.finishPage(page)
        val f = File(context.cacheDir, "PulseHRV_Workout_${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(day.workouts.first().start))}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }
}
