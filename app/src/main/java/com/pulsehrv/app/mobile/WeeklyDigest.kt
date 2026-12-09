package com.pulsehrv.app.mobile

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

/** Once a week (the first reading or app start of a new week) posts a one-line summary of the last 7 days. */
object WeeklyDigest {
    private const val CHANNEL = "pulse_hrv_weekly"
    private const val PREFS = "weekly_digest"

    fun weekKey(now: Long): Int = Calendar.getInstance().apply { timeInMillis = now; firstDayOfWeek = Calendar.MONDAY }
        .let { it.get(Calendar.YEAR) * 100 + it.get(Calendar.WEEK_OF_YEAR) }

    fun maybeNotify(context: Context, now: Long = System.currentTimeMillis()) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = weekKey(now)
        val last = prefs.getInt("week", 0)
        if (last == key) return
        if (last == 0) { prefs.edit().putInt("week", key).apply(); return } // first install: start next week
        val all = MeasurementHistoryRepository.sessions.value
        val text = PeriodReport.weeklyDigest(all, ReadingInsights.baseline(all, now), now) ?: run {
            prefs.edit().putInt("week", key).apply(); return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Weekly summary", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 7, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(7001, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("Your week in PulseHRV")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build())
        prefs.edit().putInt("week", key).apply()
    }
}
