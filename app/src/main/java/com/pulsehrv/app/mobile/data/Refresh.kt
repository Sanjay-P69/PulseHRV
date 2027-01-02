package com.pulsehrv.app.mobile.data

import android.content.Context
import com.pulsehrv.app.mobile.HealthConnectRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * "Pull down to refresh" on Today. Readings arrive by themselves; this reads Health Connect again (sleep, workouts,
 * heart rate, steps, blood pressure) and counts up [tick], so screens that read once for a day read again.
 */
object Refresh {
    private val count = MutableStateFlow(0)
    val tick = count.asStateFlow()

    suspend fun all(context: Context) {
        HealthConnectRepository.refresh(context)
        count.update { it + 1 }
    }
}
