package com.pulsehrv.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import java.util.Calendar

class HourlyMeasurementReceiver : BroadcastReceiver() {

    private val tag = "HourlyReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        Log.i(tag, "HourlyMeasurementReceiver triggered with action: ${intent.action}")

        // Boot, app update or any other event only re-arms the schedule; only the alarm itself
        // takes a reading. (Before, a BOOT_COMPLETED sent when the app restarted started a reading.)
        if (intent.action != ACTION_HOURLY_ALARM) {
            applySchedule(context)
            BatteryReminder.schedule(context)
            return
        }

        // With automatic readings off, the alarm still ticks while the morning reading is on, for that one only.
        val prefs = context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("hourly_sync_enabled", true) && !MorningReading.isDue(context)) {
            applySchedule(context)
            return
        }

        // Battery guard: skip this reading when the watch battery is low and not charging.
        // (Charging is already rejected by the service pre-check.)
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 100
        if (intent.action == ACTION_HOURLY_ALARM && pct < LOW_BATTERY_PCT) {
            Log.i(tag, "Battery at $pct% (< $LOW_BATTERY_PCT%). Skipping this auto reading.")
            SkipLog.record(context, "LOW_BATTERY")
            scheduleNextHourlyAlarm(context)
            return
        }

        // Trigger 3-second hardware pre-check (charging & off-body) before waking PPG LEDs
        val serviceIntent = Intent(context, PulseSensorService::class.java).apply {
            action = PulseSensorService.ACTION_START_HOURLY_PRECHECK
        }
        // Schedule the next alarm first: if starting the service fails, the chain of auto readings
        // must not stop (before, a failed start crashed here and no further alarm was set).
        scheduleNextHourlyAlarm(context)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            Log.e(tag, "Could not start the reading service: ${e.message}")
            SkipLog.record(context, "START_BLOCKED")
        }
    }

    companion object {
        const val ACTION_HOURLY_ALARM = "com.pulsehrv.app.ACTION_HOURLY_ALARM"
        const val PREF_INTERVAL_MODE = "auto_interval_mode"
        val VALID_MODES = setOf("30M", "1H", "2H", "NIGHT")
        private const val LOW_BATTERY_PCT = 15
        private const val NIGHT_START_HOUR = 23
        private const val NIGHT_END_HOUR = 6 // exclusive: last night reading at 05:00

        /** Next reading time for the given interval mode, aligned to clock boundaries. */
        fun computeNextTrigger(mode: String, now: Calendar = Calendar.getInstance()): Calendar {
            val next = (now.clone() as Calendar).apply {
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            when (mode) {
                "30M" -> {
                    if (next.get(Calendar.MINUTE) < 30) {
                        next.set(Calendar.MINUTE, 30)
                    } else {
                        next.add(Calendar.HOUR_OF_DAY, 1)
                        next.set(Calendar.MINUTE, 0)
                    }
                }
                "2H" -> {
                    next.set(Calendar.MINUTE, 0)
                    next.add(Calendar.HOUR_OF_DAY, 1)
                    if (next.get(Calendar.HOUR_OF_DAY) % 2 != 0) next.add(Calendar.HOUR_OF_DAY, 1)
                }
                "NIGHT" -> {
                    next.set(Calendar.MINUTE, 0)
                    next.add(Calendar.HOUR_OF_DAY, 1)
                    val h = next.get(Calendar.HOUR_OF_DAY)
                    if (h in NIGHT_END_HOUR until NIGHT_START_HOUR) {
                        next.set(Calendar.HOUR_OF_DAY, NIGHT_START_HOUR)
                    }
                }
                else -> { // "1H"
                    next.set(Calendar.MINUTE, 0)
                    next.add(Calendar.HOUR_OF_DAY, 1)
                }
            }
            return next
        }

        /** Without this Android may take a scheduled reading late, or not let it start. Off after a new install. */
        fun exactAllowed(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

        /** Android's page for it, or null on a watch that has none. */
        fun exactPage(context: Context): Intent? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) null
            else Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).takeIf { it.resolveActivity(context.packageManager) != null }

        private fun scheduled(context: Context) = MorningReading.isOn(context) ||
            context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE).getBoolean("hourly_sync_enabled", true)

        /** Readings are scheduled, the permission is missing, and this watch can give it. */
        fun needsPermission(context: Context) = scheduled(context) && !exactAllowed(context) && exactPage(context) != null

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

            val mode = context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
                .getString(PREF_INTERVAL_MODE, "1H") ?: "1H"
            val nextCal = computeNextTrigger(mode)
            Log.i("HourlyScheduler", "Interval mode=$mode")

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

        /** Arms the alarm while automatic readings or the morning reading are on, else cancels it. */
        fun applySchedule(context: Context) {
            if (scheduled(context)) scheduleNextHourlyAlarm(context) else cancelHourlyAlarm(context)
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
