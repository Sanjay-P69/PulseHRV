@file:OptIn(androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi::class)

package com.pulsehrv.app.mobile

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.MindfulnessSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import com.pulsehrv.app.mobile.pranayama.ForYouNow
import com.pulsehrv.app.mobile.pranayama.LowReadingRule
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.pranayama.RecommendInput
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Breathing nudges: the "your reading is low, try this" suggestion, the daily reminder, and
 * logging finished sessions to Health Connect as mindfulness minutes.
 */
object BreathingNotices {
    private const val TAG = "BreathingNotices"
    private const val CHANNEL = "breathing_nudges"
    private const val ID_SUGGEST = 4201
    private const val ID_REMIND = 4202
    const val EXTRA_PRACTICE = "breathing_practice"
    const val ACTION_NOT_NOW = "com.pulsehrv.breathing.NOT_NOW"
    const val ACTION_REMIND = "com.pulsehrv.breathing.REMIND"

    /** Set when a notification's Start is tapped; MainScreen opens that practice and clears it. */
    val openPractice = MutableStateFlow<String?>(null)

    val mindfulnessPermission = HealthPermission.getWritePermission(MindfulnessSessionRecord::class)

    /** Called for each new reading. Offers a practice when HRV is below normal or stress is high. */
    fun afterReading(context: Context, session: MeasurementSession) {
        val store = PracticeStore(context)
        val d = store.data.value
        val now = System.currentTimeMillis()
        // Silent night covers the phone too: no suggestion (and no buzz on the watch) from 10 PM to 6 AM.
        val hour = LocalDateTime.now().hour
        if ((hour >= 22 || hour < 6) && com.pulsehrv.app.mobile.data.SettingsRepository.get(context).watchSettings.value.silentNight) return
        val sessions = MeasurementHistoryRepository.sessions.value
        val input = RecommendInput.from(sessions, now, LocalDateTime.now().hour)
        if (!LowReadingRule.shouldSuggest(input, session.timestamp, d.lowReadingPrompts, d.lastPromptTs, now)) return
        val rec = ForYouNow.suggest(now, sessions, d.history, HealthConnectRepository.bloodPressure.value)
        store.update { it.copy(lastPromptTs = now) }
        val why = if (input.highStress) "Your stress reading is high." else "Your HRV is below your normal."
        post(context, ID_SUGGEST, "Try ${rec.practice.name}?", "$why A few minutes of ${rec.practice.name}" +
            (rec.mudras.firstOrNull()?.let { " with ${it.name}" } ?: "") + " may help.", rec.practice.id, withNotNow = true)
    }

    fun onReminder(context: Context) {
        // Blood pressure is held only while the app is open; an alarm that starts it cold has none.
        val pressure = HealthConnectRepository.bloodPressure.value
        val rec = ForYouNow.suggest(System.currentTimeMillis(), MeasurementHistoryRepository.sessions.value,
            PracticeStore(context).data.value.history, pressure, noHoldOnly = pressure == null)
        post(context, ID_REMIND, "Time to breathe", "Today's suggestion: ${rec.practice.name}. ${rec.reason}.", rec.practice.id, withNotNow = false)
    }

    private fun post(context: Context, id: Int, title: String, text: String, practiceId: String, withNotNow: Boolean) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 26) context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Breathing suggestions", NotificationManager.IMPORTANCE_DEFAULT))
        val start = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_PRACTICE, practiceId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(start)
            .setAutoCancel(true)
            .addAction(0, "Start", start)
        if (withNotNow) b.addAction(0, "Not now", PendingIntent.getBroadcast(context, id + 10,
            Intent(context, BreathingNoticeReceiver::class.java).setAction(ACTION_NOT_NOW), PendingIntent.FLAG_IMMUTABLE))
        runCatching { nm.notify(id, b.build()) }
    }

    fun cancelSuggestion(context: Context) = NotificationManagerCompat.from(context).cancel(ID_SUGGEST)

    /** Sets (or with null, removes) the daily reminder. Inexact, so it costs no battery. */
    fun scheduleReminder(context: Context, minuteOfDay: Int?) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(context, ID_REMIND,
            Intent(context, BreathingNoticeReceiver::class.java).setAction(ACTION_REMIND), PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        if (minuteOfDay == null) return
        val zone = ZoneId.systemDefault()
        var at = LocalDate.now().atTime(minuteOfDay / 60, minuteOfDay % 60)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, at.atZone(zone).toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY, pi)
    }

    /** Adds a finished session to Health Connect as mindfulness minutes, if the phone supports it and you allowed it. */
    suspend fun writeMindfulness(context: Context, r: PracticeRecord) {
        if (r.durationSec < 60 || HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) return
        try {
            val client = HealthConnectClient.getOrCreate(context)
            if (client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_MINDFULNESS_SESSION) !=
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE) return
            if (mindfulnessPermission !in client.permissionController.getGrantedPermissions()) return
            val start = Instant.ofEpochMilli(r.timestamp)
            val end = start.plusSeconds(r.durationSec.toLong())
            val offset = ZoneId.systemDefault().rules.getOffset(start)
            client.insertRecords(listOf(MindfulnessSessionRecord(
                startTime = start, startZoneOffset = offset, endTime = end, endZoneOffset = offset,
                metadata = Metadata.manualEntry(clientRecordId = "pulsehrv-breath-${r.timestamp}"),
                mindfulnessSessionType = MindfulnessSessionRecord.MINDFULNESS_SESSION_TYPE_BREATHING,
                title = r.name
            )))
        } catch (e: Exception) {
            Log.w(TAG, "Mindfulness write failed", e)
        }
    }
}

class BreathingNoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            BreathingNotices.ACTION_NOT_NOW -> BreathingNotices.cancelSuggestion(context)
            BreathingNotices.ACTION_REMIND -> { MeasurementHistoryRepository.init(context); BreathingNotices.onReminder(context) }
            Intent.ACTION_BOOT_COMPLETED ->
                BreathingNotices.scheduleReminder(context, PracticeStore(context).data.value.reminderMinuteOfDay)
        }
    }
}
