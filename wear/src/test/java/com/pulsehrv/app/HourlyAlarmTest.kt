package com.pulsehrv.app

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** Scheduled readings, with and without Android's "alarms and reminders" permission. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class HourlyAlarmTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val hourly get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.action == HourlyMeasurementReceiver.ACTION_HOURLY_ALARM }

    @Test fun hourlyReadingsAreStillSetWithoutPermission() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        HourlyMeasurementReceiver.applySchedule(app)
        assertFalse(HourlyMeasurementReceiver.exactAllowed(app))
        assertEquals(1, hourly.size)
        assertTrue(hourly.single().windowLengthMs != 0L)
    }

    @Test fun grantingPermissionMakesThemExact() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        HourlyMeasurementReceiver.applySchedule(app)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        HourlyMeasurementReceiver().onReceive(app, Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
        assertEquals(1, hourly.size)
        assertEquals(0L, hourly.single().windowLengthMs)
    }

    /** No page to open on this watch: no button that does nothing. */
    @Test fun withoutAPageNothingIsAsked() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertFalse(HourlyMeasurementReceiver.needsPermission(app))
    }
}