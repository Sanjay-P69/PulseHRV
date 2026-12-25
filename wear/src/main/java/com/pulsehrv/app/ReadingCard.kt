package com.pulsehrv.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A quiet card in the watch's notification list for each automatic reading; the newest replaces the last. */
object ReadingCard {
    private const val CHANNEL = "auto_readings"
    private const val ID = 7402

    fun show(context: Context, s: MeasurementSession) = runCatching {
        if (s.triggerType != "HOURLY_SCHEDULED" && s.triggerType != MorningReading.TRIGGER) return@runCatching
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(s.timestamp))
        val text = if (s.isLowQuality) "Weak signal, not counted."
        else "HRV ${s.rmssdStandard.toInt()} ms · Heart ${s.heartRateAvg} · ${WatchState.of(s.energyWelltory).title}"
        val manager = context.getSystemService(NotificationManager::class.java)
        // Low importance: it never sounds or buzzes, so a night reading does not wake anyone.
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Automatic readings", NotificationManager.IMPORTANCE_LOW))
        manager.notify(ID, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_ongoing_heart)
            .setContentTitle("Reading · $time").setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setWhen(s.timestamp).setLocalOnly(true).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, ID, Intent(context, WearMainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build())
    }
}
