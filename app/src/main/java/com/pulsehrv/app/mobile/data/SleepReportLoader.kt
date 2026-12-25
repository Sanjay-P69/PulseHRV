package com.pulsehrv.app.mobile.data

import android.content.Context
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.insights.SleepReport

/** The night ending on [day] with its week, with the heart rate Health Connect holds for those nights. Null without sleep. */
suspend fun loadSleepReport(context: Context, day: Long, sleep: List<HealthConnectRepository.Sleep>): SleepReport? {
    val heart = SleepReport.nights(sleep, day).associate { it.start to HealthConnectRepository.heartRate(context, it.start, it.end) }
    val age = UserProfile.load(context, HealthConnectRepository.profile.value).ageYears ?: 0
    return SleepReport.of(day, sleep, heart, age)
}
