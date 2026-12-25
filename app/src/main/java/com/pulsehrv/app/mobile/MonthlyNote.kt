package com.pulsehrv.app.mobile

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pulsehrv.app.mobile.pranayama.PracticeData
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Once a month, a card on last month's breathing, pace, HRV and sleep, beside the month before. */
object MonthlyNote {
    private const val CHANNEL = "monthly_note"
    private const val PREFS = "monthly_note"

    /** The first moment of the month [back] months before the one holding [now]. */
    fun monthStart(now: Long, back: Int): Long = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.MONTH, -back)
    }.timeInMillis

    private fun hm(m: Int) = "${m / 60} h ${"%02d".format(m % 60)} min"

    /** Null when last month holds neither a practice nor a reading. [sleepMin] is time asleep by night end. */
    fun text(data: PracticeData, readings: List<MeasurementSession>, sleepMin: List<Pair<Long, Long>>, now: Long): String? {
        val before = monthStart(now, 2); val last = monthStart(now, 1); val thisMonth = monthStart(now, 0)
        fun practices(from: Long, to: Long): List<PracticeRecord> = data.history.filter { it.timestamp in from until to }
        fun hrv(from: Long, to: Long) = readings.filter { it.timestamp in from until to && !it.isExercise && !it.isLowQuality && it.rmssdStandard > 0f }
            .map { it.rmssdStandard.toDouble() }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        fun sleep(from: Long, to: Long) = sleepMin.filter { it.first in from until to }.map { it.second }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        fun was(v: Any?) = v?.let { " (month before: $it)" } ?: ""
        val mine = practices(last, thisMonth)
        val lines = mutableListOf<String>()
        if (mine.isNotEmpty()) {
            val earlier = practices(before, last).size.takeIf { it > 0 }
            lines += "Breathing: ${mine.size} ${if (mine.size == 1) "session" else "sessions"}, ${mine.sumOf { it.durationSec } / 60} min${was(earlier)}."
            mine.mapNotNull { it.followPct }.takeIf { it.isNotEmpty() }?.let { lines += "Heart in time with the guide: ${it.average().roundToInt()}%." }
        }
        hrv(last, thisMonth)?.let { lines += "Average HRV: $it ms${was(hrv(before, last)?.let { v -> "$v ms" })}." }
        sleep(last, thisMonth)?.let { lines += "Sleep a night: ${hm(it)}${was(sleep(before, last)?.let(::hm))}." }
        if (lines.isEmpty()) return null
        data.bestPaceBpm?.let { lines += "Your best pace: $it breaths a minute." }
        return lines.joinToString("\n")
    }

    fun maybeNotify(context: Context, now: Long = System.currentTimeMillis()) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = monthStart(now, 0)
        val last = prefs.getLong("month", 0L)
        if (last == key) return
        if (last == 0L) { prefs.edit().putLong("month", key).apply(); return } // first install: start next month
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val text = text(PracticeStore(context).data.value, PdfReportGenerator.countedSessions(context),
            SleepStore(context).read().nights.map { it.end to com.pulsehrv.app.mobile.insights.SleepTrend.asleepMinutes(it) }, now)
        prefs.edit().putLong("month", key).apply()
        if (text == null) return
        if (Build.VERSION.SDK_INT >= 26) context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Monthly progress", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 9, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val month = SimpleDateFormat("MMMM", Locale.getDefault()).format(Date(monthStart(now, 1)))
        runCatching {
            manager.notify(7501, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("$month in PulseHRV").setContentText(text.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true).build())
        }
    }
}
