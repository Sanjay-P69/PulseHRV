package com.pulsehrv.app.mobile

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/**
 * Reads sleep and workouts that Samsung Health (or any app) shares through Health Connect.
 * Also writes each new reading's RMSSD (HeartRateVariabilityRmssdRecord) when the user allows it.
 */
object HealthConnectRepository {
    private const val TAG = "HealthConnect"

    data class Sleep(val start: Long, val end: Long, val stages: Map<String, Long>) {
        val durationMin: Long get() = (end - start) / 60000
    }
    data class Workout(val start: Long, val end: Long, val type: String, val title: String?) {
        val durationMin: Long get() = (end - start) / 60000
    }

    /** Body measurements from Health Connect, for calorie estimates. */
    data class Profile(val weightKg: Float? = null, val heightCm: Float? = null)

    /** One blood-oxygen value, for the watch face. */
    data class Spo2(val percent: Double, val time: Long)

    /** Needed for the sleep and workout card. */
    private val corePermissions = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    )
    private val bodyPermissions = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeightRecord::class)
    )
    /** Lets PulseHRV save each reading's RMSSD to Health Connect (optional). */
    val writeHrvPermission = HealthPermission.getWritePermission(HeartRateVariabilityRmssdRecord::class)
    /** Blood oxygen for the watch face (optional). The watch asks while this app is closed, hence "background". */
    private val spo2Permissions = setOf(
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
    )
    /** Everything the Connect button asks for; all but sleep and exercise are optional. */
    val permissions = corePermissions + bodyPermissions + writeHrvPermission + spo2Permissions

    /**
     * Saves one reading's RMSSD as a HeartRateVariabilityRmssdRecord, if the user allowed it.
     * The client record id is the reading id, so a repeat write updates instead of duplicating.
     */
    suspend fun writeHrv(context: Context, session: MeasurementSession) {
        if (session.isLowQuality || session.isExercise || session.rmssdStandard < 1f || !isAvailable(context)) return
        try {
            val client = HealthConnectClient.getOrCreate(context)
            if (writeHrvPermission !in client.permissionController.getGrantedPermissions()) return
            val rmssd = session.rmssdStandard.toDouble().coerceIn(1.0, 200.0) // Health Connect's allowed range
            val record = HeartRateVariabilityRmssdRecord(
                time = Instant.ofEpochMilli(session.timestamp),
                zoneOffset = java.time.ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(session.timestamp)),
                heartRateVariabilityMillis = rmssd,
                metadata = androidx.health.connect.client.records.metadata.Metadata.autoRecorded(
                    device = androidx.health.connect.client.records.metadata.Device(type = androidx.health.connect.client.records.metadata.Device.TYPE_WATCH),
                    clientRecordId = "pulsehrv-${session.id}"
                )
            )
            client.insertRecords(listOf(record))
        } catch (e: Exception) {
            Log.w(TAG, "Health Connect HRV write failed", e)
        }
    }

    private val _profile = MutableStateFlow(Profile())
    val profile: StateFlow<Profile> = _profile.asStateFlow()

    private val _sleep = MutableStateFlow<List<Sleep>>(emptyList())
    val sleep: StateFlow<List<Sleep>> = _sleep.asStateFlow()
    private val _workouts = MutableStateFlow<List<Workout>>(emptyList())
    val workouts: StateFlow<List<Workout>> = _workouts.asStateFlow()
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()
    private val _hrvWriteAllowed = MutableStateFlow(false)
    val hrvWriteAllowed: StateFlow<Boolean> = _hrvWriteAllowed.asStateFlow()

    private val _spo2Allowed = MutableStateFlow(false)
    val spo2Allowed: StateFlow<Boolean> = _spo2Allowed.asStateFlow()

    /** Newest blood oxygen of the last two days, or null (none, or not allowed). */
    suspend fun latestSpo2(context: Context): Spo2? {
        if (!isAvailable(context)) return null
        return try {
            val now = Instant.now()
            HealthConnectClient.getOrCreate(context).readRecords(
                ReadRecordsRequest(
                    OxygenSaturationRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(now.minusSeconds(48L * 3600), now),
                    ascendingOrder = false,
                    pageSize = 1
                )
            ).records.firstOrNull()?.let { Spo2(it.percentage.value, it.time.toEpochMilli()) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Health Connect blood oxygen read failed", e)
            null
        }
    }

    fun isAvailable(context: Context): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun permissionContract() = PermissionController.createRequestPermissionResultContract()

    /** Refreshes the last 30 days of sleep and workouts (for Trends) when permission is granted. */
    suspend fun refresh(context: Context) {
        if (!isAvailable(context)) { _connected.value = false; return }
        try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            _connected.value = granted.containsAll(corePermissions)
            _hrvWriteAllowed.value = writeHrvPermission in granted
            _spo2Allowed.value = granted.containsAll(spo2Permissions)
            if (!_connected.value) return
            val end = Instant.now()
            val start = end.minusSeconds(31L * 24 * 3600)
            val range = TimeRangeFilter.between(start, end)
            _sleep.value = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, range)).records.map { r ->
                val stages = r.stages.groupBy { stageName(it.stage) }
                    .mapValues { (_, list) -> list.sumOf { (it.endTime.toEpochMilli() - it.startTime.toEpochMilli()) / 60000 } }
                Sleep(r.startTime.toEpochMilli(), r.endTime.toEpochMilli(), stages)
            }.sortedByDescending { it.start }
            _workouts.value = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, range)).records.map { r ->
                Workout(r.startTime.toEpochMilli(), r.endTime.toEpochMilli(), exerciseName(r.exerciseType), r.title)
            }.sortedByDescending { it.start }
            readProfile(client, granted)
        } catch (e: Exception) {
            Log.w(TAG, "Health Connect read failed", e)
        }
    }

    /** Latest weight and height (last 2 years), if those permissions were granted. */
    private suspend fun readProfile(client: HealthConnectClient, granted: Set<String>) {
        val range = TimeRangeFilter.between(Instant.now().minusSeconds(730L * 24 * 3600), Instant.now())
        val w = if (HealthPermission.getReadPermission(WeightRecord::class) in granted)
            client.readRecords(ReadRecordsRequest(WeightRecord::class, range)).records.maxByOrNull { it.time }?.weight?.inKilograms?.toFloat() else null
        val h = if (HealthPermission.getReadPermission(HeightRecord::class) in granted)
            client.readRecords(ReadRecordsRequest(HeightRecord::class, range)).records.maxByOrNull { it.time }?.height?.inMeters?.let { (it * 100).toFloat() } else null
        _profile.value = Profile(w, h)
    }

    /** Last night's main sleep: the longest session ending between 18:00 yesterday and 14:00 on [dayStart]'s day. */
    fun lastNight(dayStart: Long): Sleep? =
        _sleep.value.filter { it.end in (dayStart - 6 * 3600_000L)..(dayStart + 14 * 3600_000L) }.maxByOrNull { it.durationMin }

    private fun stageName(stage: Int) = when (stage) {
        SleepSessionRecord.STAGE_TYPE_DEEP -> "Deep"
        SleepSessionRecord.STAGE_TYPE_REM -> "REM"
        SleepSessionRecord.STAGE_TYPE_LIGHT -> "Light"
        SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED -> "Awake"
        else -> "Asleep"
    }

    private fun exerciseName(type: Int) = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walking"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Running"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Swimming"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Strength"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
        else -> "Workout"
    }
}
