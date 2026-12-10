package com.pulsehrv.app.mobile.data

import android.content.Context
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingRecalc
import com.pulsehrv.app.mobile.SessionIbiEntity
import com.pulsehrv.app.mobile.SkippedReadings
import com.pulsehrv.app.mobile.UserProfile
import kotlinx.coroutines.flow.StateFlow

/**
 * The saved readings and what the reading screens show next to them (sleep and workouts from
 * Health Connect, auto readings the watch skipped). Screens reach it only through a ViewModel, so
 * a redesign of a screen can't change how readings are stored. Replaced by a fake in tests.
 */
interface ReadingsRepository {
    val sessions: StateFlow<List<MeasurementSession>>
    val sleep: StateFlow<List<HealthConnectRepository.Sleep>>
    val workouts: StateFlow<List<HealthConnectRepository.Workout>>
    val skippedReadings: StateFlow<List<SkippedReadings.Skip>>
    /** Weight and height from Health Connect. */
    val healthProfile: StateFlow<HealthConnectRepository.Profile>

    /** Age and sex from Settings plus [profile], for calorie estimates. */
    fun userProfile(profile: HealthConnectRepository.Profile): UserProfile

    /** Adds a reading, or replaces the one with the same id (also used to undo a delete). */
    fun save(session: MeasurementSession)
    fun delete(id: String)

    /** The reading's stored beat intervals, or null for readings taken before beats were stored. */
    suspend fun loadBeats(id: String): SessionIbiEntity?

    /** Settings > Beat filter: tolerance (0.20–0.30) and cap in ms ([Double.MAX_VALUE] = off). */
    fun beatFilterSetting(): Pair<Double, Double>

    /** Saves recalculated values over the stored reading (keeps its time, tags and trigger). */
    fun saveRecalculated(id: String, recalculated: MeasurementSession)

    suspend fun refreshHealthConnect()
    fun loadSkippedReadings()
}

/** The real store: Room history, Health Connect and the phone's settings, as before. */
class AppReadingsRepository(context: Context) : ReadingsRepository {
    private val app = context.applicationContext

    override val sessions get() = MeasurementHistoryRepository.sessions
    override val sleep get() = HealthConnectRepository.sleep
    override val workouts get() = HealthConnectRepository.workouts
    override val skippedReadings get() = SkippedReadings.all
    override val healthProfile get() = HealthConnectRepository.profile
    override fun userProfile(profile: HealthConnectRepository.Profile) = UserProfile.load(app, profile)

    override fun save(session: MeasurementSession) = MeasurementHistoryRepository.addSession(session)
    override fun delete(id: String) = MeasurementHistoryRepository.deleteSession(id)
    override suspend fun loadBeats(id: String) = MeasurementHistoryRepository.loadIbis(id)
    override fun beatFilterSetting() = ReadingRecalc.currentSetting(app)
    override fun saveRecalculated(id: String, recalculated: MeasurementSession) =
        MeasurementHistoryRepository.applyRecalc(id, recalculated)
    override suspend fun refreshHealthConnect() = HealthConnectRepository.refresh(app)
    override fun loadSkippedReadings() = SkippedReadings.load(app)
}
