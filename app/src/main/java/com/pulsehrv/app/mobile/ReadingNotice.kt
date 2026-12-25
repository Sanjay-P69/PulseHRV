package com.pulsehrv.app.mobile

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A quiet card in the phone's notification area for each automatic reading; the newest replaces the last. */
object ReadingNotice {
    private const val CHANNEL = "auto_readings"
    private const val ID = 7401
    /** A reading older than this arrived late (phone was out of reach) and is only listed in History. */
    private const val FRESH_MS = 6 * 3600_000L

    data class Card(val title: String, val text: String, val more: String)

    fun isAutomatic(s: MeasurementSession) = s.triggerType == "HOURLY_SCHEDULED" || s.triggerType == "MORNING"

    /** Null when this reading gets no card. [newestShown] is the time of the card already up. */
    fun card(s: MeasurementSession, state: String, time: String, now: Long, newestShown: Long): Card? {
        if (!isAutomatic(s) || now - s.timestamp > FRESH_MS || s.timestamp <= newestShown) return null
        val title = (if (s.triggerType == "MORNING") "Morning reading" else "Auto reading") + " · $time"
        if (s.isLowQuality) return Card(title, "Signal was weak, so it is not counted.", "Wear the watch a little tighter.")
        val text = "HRV ${s.rmssdStandard.toInt()} ms · Heart ${s.heartRateAvg} bpm · $state"
        return Card(title, text, "$text\nStress ${s.stressBaevsky}% · Energy ${s.energyWelltory}")
    }

    fun show(context: Context, s: MeasurementSession) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val prefs = context.getSharedPreferences("reading_notice", Context.MODE_PRIVATE)
        val state = ReadingInsights.state(s, ReadingInsights.baseline(MeasurementHistoryRepository.sessions.value)).title
        val card = card(s, state, SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(s.timestamp)),
            System.currentTimeMillis(), prefs.getLong("newest", 0L)) ?: return
        if (Build.VERSION.SDK_INT >= 26) context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Automatic readings", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, ID, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            manager.notify(ID, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(card.title).setContentText(card.text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(card.more))
                .setWhen(s.timestamp).setShowWhen(true)
                // The watch shows its own card; without this it would show the phone's as well.
                .setLocalOnly(true)
                .setContentIntent(open).setAutoCancel(true).build())
            prefs.edit().putLong("newest", s.timestamp).apply()
        }
    }
}
