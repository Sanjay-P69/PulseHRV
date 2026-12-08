package com.pulsehrv.app.mobile

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeightRecord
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
 * Read-only: PulseHRV never writes to Health Connect.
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

    /** Needed for the sleep and workout card. */
    private val corePermissions = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    )
    private val bodyPermissions = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeightRecord::class)
    )
    /** Everything the Connect button asks for; weight and height are optional. */
    val permissions = corePermissions + bodyPermissions

    private val _profile = MutableStateFlow(Profile())
    val profile: StateFlow<Profile> = _profile.asStateFlow()

    private val _sleep = MutableStateFlow<List<Sleep>>(emptyList())
    val sleep: StateFlow<List<Sleep>> = _sleep.asStateFlow()
    private val _workouts = MutableStateFlow<List<Workout>>(emptyList())
    val workouts: StateFlow<List<Workout>> = _workouts.asStateFlow()
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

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
