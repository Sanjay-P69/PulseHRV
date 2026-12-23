package com.pulsehrv.app.mobile.ui

import android.content.Context
import android.os.Looper
import org.robolectric.RuntimeEnvironment
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.SessionIbiEntity
import com.pulsehrv.app.mobile.SkippedReadings
import com.pulsehrv.app.mobile.TelemetryPacket
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.data.ReadingsRepository
import com.pulsehrv.app.mobile.data.ReportExporter
import com.pulsehrv.app.mobile.data.WatchLink
import com.pulsehrv.app.mobile.insights.NightInsight
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** In-memory readings store; records every call so tests can check what a ViewModel did. */
class FakeReadings(initial: List<MeasurementSession> = emptyList()) : ReadingsRepository {
    override val sessions = MutableStateFlow(initial)
    override val sleep = MutableStateFlow<List<HealthConnectRepository.Sleep>>(emptyList())
    override val workouts = MutableStateFlow<List<HealthConnectRepository.Workout>>(emptyList())
    override val skippedReadings = MutableStateFlow<List<SkippedReadings.Skip>>(emptyList())
    override val healthProfile = MutableStateFlow(HealthConnectRepository.Profile())
    var age: Int? = null
    override fun userProfile(profile: HealthConnectRepository.Profile) = UserProfile(age, null, profile.weightKg, profile.heightCm)

    var beats: SessionIbiEntity? = null
    var beatLoads = 0
    var filter = 0.25 to Double.MAX_VALUE
    val recalculated = mutableListOf<Pair<String, MeasurementSession>>()
    var healthConnectRefreshes = 0
    var skipLoads = 0

    override fun save(session: MeasurementSession) {
        sessions.value = (sessions.value.filter { it.id != session.id } + session).sortedByDescending { it.timestamp }
    }
    override fun delete(id: String) { sessions.value = sessions.value.filter { it.id != id } }
    override suspend fun loadBeats(id: String): SessionIbiEntity? { beatLoads++; return beats }
    override fun beatFilterSetting() = filter
    override fun saveRecalculated(id: String, recalculated: MeasurementSession) { this.recalculated += id to recalculated }
    override suspend fun refreshHealthConnect() { healthConnectRefreshes++ }
    override fun loadSkippedReadings() { skipLoads++ }
}

/** A watch that only records the commands it gets. */
class FakeWatch : WatchLink {
    override val packet = MutableStateFlow(TelemetryPacket(timestamp = 0L))
    override val history = MutableStateFlow<List<TelemetryPacket>>(emptyList())
    override val connectionStatus = MutableStateFlow("")
    override val isConnected = MutableStateFlow(true)
    override val startRejected = MutableStateFlow<Pair<String, Long>?>(null)

    val commands = mutableListOf<String>()
    override fun setPendingTags(tags: String) { commands += "tags:$tags" }
    override fun setPendingActivity(activity: String) { commands += "activity:$activity" }
    override fun startReading() { commands += "start" }
    override fun cancelReading() { commands += "cancel" }
    override fun clearUnconfirmedStart() { commands += "clearStart" }
    override fun reconnect() { commands += "reconnect" }
    override fun setExercise(start: Boolean) { commands += "exercise:$start" }
}

class FakeReports : ReportExporter {
    val shared = mutableListOf<String>()
    override fun shareDay(screen: Context, readings: List<MeasurementSession>, packet: TelemetryPacket) { shared += "day:${readings.map { it.id }}" }
    override fun shareReading(screen: Context, session: MeasurementSession) { shared += "reading:${session.id}" }
    override fun viewReading(screen: Context, session: MeasurementSession) { shared += "view:${session.id}" }
    override fun sharePeriod(screen: Context, sessions: List<MeasurementSession>, days: Int) { shared += "period:$days:${sessions.size}" }
    override fun shareNight(screen: Context, night: NightInsight.Summary, readings: List<MeasurementSession>) { shared += "night:${night.day}:${readings.size}" }
}

/** Any context will do for the fake PDF maker. */
fun testContext(): Context = RuntimeEnvironment.getApplication()

/** ViewModels run on the main thread; Robolectric holds its tasks until we let time pass. */
fun idle() = shadowOf(Looper.getMainLooper()).idle()
fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
