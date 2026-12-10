package com.pulsehrv.app.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Daily medians for the Trends view (pure, unit-tested). */
object ReadingTrends {
    private const val DAY_MS = 24L * 60 * 60 * 1000

    data class DayPoint(val dayStart: Long, val rmssd: Float?, val hr: Float?, val stress: Float?, val count: Int)

    fun dayStart(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** One point per calendar day for the last [days] days (oldest first); days without clean readings have nulls. */
    fun daily(sessions: List<MeasurementSession>, days: Int, now: Long = System.currentTimeMillis()): List<DayPoint> {
        val today = dayStart(now)
        val clean = sessions.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
            .groupBy { dayStart(it.timestamp) }
        return (days - 1 downTo 0).map { back ->
            // Calendar arithmetic, so a daylight-saving day still lands on midnight.
            val d = Calendar.getInstance().apply { timeInMillis = today; add(Calendar.DAY_OF_YEAR, -back) }.timeInMillis
            val list = clean[d].orEmpty()
            fun med(sel: (MeasurementSession) -> Float): Float? {
                val v = list.map(sel).sorted()
                return if (v.isEmpty()) null else v[v.size / 2]
            }
            DayPoint(d, med { it.rmssdStandard }, med { it.heartRateAvg.toFloat() }, med { it.stressBaevsky.toFloat() }, list.size)
        }
    }

    /** Average of the non-null values in the later half minus the earlier half, as a percentage of the earlier. */
    fun changePct(values: List<Float?>): Int? {
        val half = values.size / 2
        val a = values.take(half).filterNotNull(); val b = values.drop(half).filterNotNull()
        if (a.isEmpty() || b.isEmpty()) return null
        val ea = a.average(); if (ea <= 0.0) return null
        return ((b.average() - ea) / ea * 100).roundToInt()
    }
}
