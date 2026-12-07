package com.pulsehrv.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.Calendar

class HourlyMeasurementReceiver : BroadcastReceiver() {

    private val tag = "HourlyReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        Log.i(tag, "HourlyMeasurementReceiver triggered with action: ${intent.action}")

        val prefs = context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
        val hourlyEnabled = prefs.getBoolean("hourly_sync_enabled", true)

        if (!hourlyEnabled) {
            Log.i(tag, "Hourly sync disabled in preferences. Skipping.")
            return
        }

        // Trigger 3-second hardware pre-check (charging & off-body) before waking PPG LEDs
        val serviceIntent = Intent(context, PulseSensorService::class.java).apply {
            action = PulseSensorService.ACTION_START_HOURLY_PRECHECK
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }

        // Schedule next top-of-the-hour alarm
        scheduleNextHourlyAlarm(context)
    }

    companion object {
        const val ACTION_HOURLY_ALARM = "com.pulsehrv.app.ACTION_HOURLY_ALARM"

        fun scheduleNextHourlyAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, HourlyMeasurementReceiver::class.java).apply {
                action = ACTION_HOURLY_ALARM
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                2001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val nextCal = Calendar.getInstance().apply {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            nextCal.timeInMillis,
                            pendingIntent
                        )
                        Log.i("HourlyScheduler", "Scheduled exact RTC_WAKEUP hourly alarm for: ${nextCal.time}")
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            nextCal.timeInMillis,
                            pendingIntent
                        )
                        Log.i("HourlyScheduler", "Scheduled while-idle RTC_WAKEUP hourly alarm for: ${nextCal.time}")
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextCal.timeInMillis,
                        pendingIntent
                    )
                    Log.i("HourlyScheduler", "Scheduled exact RTC_WAKEUP hourly alarm for: ${nextCal.time}")
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        nextCal.timeInMillis,
                        pendingIntent
                    )
                    Log.i("HourlyScheduler", "Scheduled exact alarm for: ${nextCal.time}")
                }
            } catch (e: Exception) {
                Log.e("HourlyScheduler", "Failed to schedule exact alarm: ${e.message}, attempting fallback")
                try {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextCal.timeInMillis,
                        pendingIntent
                    )
                } catch (e2: Exception) {
                    Log.e("HourlyScheduler", "Fallback alarm error: ${e2.message}")
                }
            }
        }

        fun cancelHourlyAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, HourlyMeasurementReceiver::class.java).apply {
                action = ACTION_HOURLY_ALARM
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                2001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
            Log.i("HourlyScheduler", "Cancelled hourly alarms.")
        }
    }
}
