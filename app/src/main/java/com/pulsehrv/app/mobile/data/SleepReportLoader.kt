package com.pulsehrv.app.mobile.data

import android.content.Context
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.insights.SleepReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Heart rate of nights already read, so a finished night is asked for once (an empty answer is asked again). */
private val nightHeart = java.util.concurrent.ConcurrentHashMap<Pair<Long, Long>, List<Pair<Long, Int>>>()

/** The night ending on [day] with its week, with the heart rate Health Connect holds for those nights. Null without sleep. */
suspend fun loadSleepReport(context: Context, day: Long, sleep: List<HealthConnectRepository.Sleep>): SleepReport? = withContext(Dispatchers.IO) {
    val heart = SleepReport.nights(sleep, day).associate { n ->
        // A night may still be arriving from the watch for some hours, so only older ones are remembered.
        val old = n.end < System.currentTimeMillis() - 12 * 3600_000L
        n.start to (nightHeart[n.start to n.end].takeIf { old }
            ?: HealthConnectRepository.heartRate(context, n.start, n.end).also { if (old && it.isNotEmpty()) nightHeart[n.start to n.end] = it })
    }
    val age = UserProfile.load(context, HealthConnectRepository.profile.value).ageYears ?: 0
    SleepReport.of(day, sleep, heart, age)
}
