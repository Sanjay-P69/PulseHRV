package com.pulsehrv.app.mobile.strap

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** The 10 pm start, with and without Android's "alarms and reminders" permission. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NightAlarmTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    @Before fun aStrapIsSetUp() {
        shadowOf(app).grantPermissions(*strapPermissions)
        app.getSharedPreferences("pulse_prefs", 0).edit().clear().putString("strap_address", "00:11:22:33:44:55").commit()
    }

    private fun exact(allowed: Boolean) = ShadowAlarmManager.setCanScheduleExactAlarms(allowed)
    /** An exact alarm has no window; an inexact one has Android's own. */
    private fun isExact(a: ShadowAlarmManager.ScheduledAlarm) = a.windowLengthMs == 0L

    @Test fun withoutPermissionTheNightSaysSo() {
        exact(false); NightAlarm.arm(app)
        assertEquals(NightStart.NEEDS_PERMISSION, NightAlarm.state(app))
        assertEquals(listOf(false), alarms.map(::isExact))
    }

    @Test fun withPermissionTheNightIsOnTime() {
        exact(true); NightAlarm.arm(app)
        assertEquals(NightStart.ON_TIME, NightAlarm.state(app))
        assertEquals(listOf(true), alarms.map(::isExact))
        assertEquals(NightPlan.nextStart(System.currentTimeMillis()), alarms.single().triggerAtMs)
    }

    @Test fun grantingPermissionSetsTheAlarmAgain() {
        exact(false); NightAlarm.arm(app)
        exact(true); StrapNightReceiver().onReceive(app, Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
        assertEquals(listOf(true), alarms.map(::isExact))
    }

    @Test fun switchedOffNothingIsSet() {
        exact(true); NightAlarm.set(app, false)
        assertEquals(NightStart.OFF, NightAlarm.state(app))
        assertEquals(0, alarms.size)
    }

    @Test fun theAppHearsWhenThePermissionIsGiven() = assertEquals(1, app.packageManager.queryBroadcastReceivers(
        Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED).setPackage(app.packageName), 0).size)
}