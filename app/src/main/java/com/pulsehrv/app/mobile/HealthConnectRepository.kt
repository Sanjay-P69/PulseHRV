package com.pulsehrv.app.mobile

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.pulsehrv.app.mobile.insights.Movement
import kotlin.math.roundToInt
import java.time.Instant

/**
 * Reads sleep and workouts that Samsung Health (or any app) shares through Health Connect.
 * Also writes each new reading's RMSSD (HeartRateVariabilityRmssdRecord) when the user allows it.
 */
object HealthConnectRepository {
    private const val TAG = "HealthConnect"

    data class Sleep(val start: Long, val end: Long, val stages: Map<String, Long>, val awakenings: Int = 0, /** When each stage came; null for nights kept before this was stored. */ val timeline: List<Stage>? = null) {
        val durationMin: Long get() = (end - start) / 60000
    }
    data class Stage(val from: Long, val to: Long, val name: String)

    /** Minutes in each stage. Added up first and rounded once: a broken night has dozens of short pieces, and rounding each down lost most of an hour. */
    fun stageMinutes(timeline: List<Stage>): Map<String, Long> {
        val exact = timeline.groupBy { it.name }.mapValues { (_, l) -> l.sumOf { it.to - it.from } }
        val whole = exact.mapValues { it.value / 60_000 }.toMutableMap()
        // The minutes left over go to the stages that lost most, so the parts add up to the whole.
        exact.keys.sortedByDescending { exact.getValue(it) % 60_000 }.take((exact.values.sum() / 60_000 - whole.values.sum()).toInt()).forEach { whole[it] = whole.getValue(it) + 1 }
        return whole
    }
    data class Workout(val start: Long, val end: Long, val type: String, val title: String?, /** The app that shared it (package name). */ val source: String = "") {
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
    /** Without it Health Connect hides anything older than a month, such as a height entered once long ago. */
    private val historyPermission = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
    /** Heart rate during workouts, for the workout report (optional). */
    val heartRatePermission = HealthPermission.getReadPermission(HeartRateRecord::class)
    /** Lets PulseHRV save each reading's RMSSD to Health Connect (optional). */
    val writeHrvPermission = HealthPermission.getWritePermission(HeartRateVariabilityRmssdRecord::class)
    /** Everything the Connect button asks for; weight, height and HRV writing are optional. */
    val vo2Permission = HealthPermission.getReadPermission(Vo2MaxRecord::class)
    /** Cuff readings, only to hold back unsuitable breathing exercises (optional). */
    val bloodPressurePermission = HealthPermission.getReadPermission(BloodPressureRecord::class)
    private val stepsPermission = HealthPermission.getReadPermission(StepsRecord::class)
    private val floorsPermission = HealthPermission.getReadPermission(FloorsClimbedRecord::class)
    val permissions = corePermissions + stepsPermission + floorsPermission + bodyPermissions + writeHrvPermission + heartRatePermission + vo2Permission + bloodPressurePermission + BreathingNotices.mindfulnessPermission + historyPermission

    private val _bloodPressure = MutableStateFlow<Triple<Long, Int, Int>?>(null)
    /** The newest cuff reading of the last week: when, systolic, diastolic. Held in memory only. */
    val bloodPressure: StateFlow<Triple<Long, Int, Int>?> = _bloodPressure.asStateFlow()

    private val _bodyAllowed = MutableStateFlow(false)
    /** Weight, height and older data are all allowed, so asking again would show nothing. */
    val bodyAllowed: StateFlow<Boolean> = _bodyAllowed.asStateFlow()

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

    private val _bloodPressureAllowed = MutableStateFlow(false)
    val bloodPressureAllowed: StateFlow<Boolean> = _bloodPressureAllowed.asStateFlow()

    private val _stepsAllowed = MutableStateFlow(false)
    /** Steps and floors may both be read. */
    val stepsAllowed: StateFlow<Boolean> = _stepsAllowed.asStateFlow()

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

    fun isAvailable(context: Context): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun permissionContract() = PermissionController.createRequestPermissionResultContract()

    private var shared: List<Workout> = emptyList()

    /** Workouts other apps shared, plus the strap recordings none of them covers. */
    fun showStrapWorkouts(context: Context) {
        val since = System.currentTimeMillis() - 31L * 24 * 3600_000
        val mine = com.pulsehrv.app.mobile.strap.StrapExercises.read(context)
            // Hidden only when another app's workout (not a short walk) covers most of it.
            .filter { e -> e.start >= since && shared.none { !it.type.contains("walk", true) && minOf(it.end, e.end) - maxOf(it.start, e.start) > (e.end - e.start) / 2 } }
            .map { Workout(it.start, it.end, "Exercise", "Chest strap", context.packageName) }
        _workouts.value = (shared + mine).sortedByDescending { it.start }
    }

    /** Notes when something new came from another app, for the line at the bottom of Today. */
    private fun noteReceived(context: Context, sleep: List<Sleep>) {
        val newest = (shared.map { it.source to it.end } + listOfNotNull(sleep.maxOfOrNull { it.end }?.let { "" to it })).maxByOrNull { it.second } ?: return
        val samsung = newest.first == "com.sec.android.app.shealth" || newest.first.isEmpty() && shared.any { it.source == "com.sec.android.app.shealth" }
        val received = com.pulsehrv.app.mobile.data.Received
        received.noteIfNewer(context, if (samsung) received.SAMSUNG else received.OTHER, newest.second)
    }

    /** Refreshes the last 30 days of sleep and workouts (for Trends) when permission is granted. */
    suspend fun refresh(context: Context) {
        // What was kept earlier (or restored from a backup) shows even when Health Connect has nothing.
        if (_sleep.value.isEmpty()) _sleep.value = SleepStore(context).read().nights
        showStrapWorkouts(context)
        if (!isAvailable(context)) { _connected.value = false; return }
        try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            _connected.value = granted.containsAll(corePermissions)
            _hrvWriteAllowed.value = writeHrvPermission in granted
            _bloodPressureAllowed.value = bloodPressurePermission in granted
            _stepsAllowed.value = stepsPermission in granted && floorsPermission in granted
            _bodyAllowed.value = granted.containsAll(bodyPermissions + historyPermission)
            if (!_connected.value) return
            val end = Instant.now()
            val start = end.minusSeconds(36L * 24 * 3600) // the five-week exercise report
            val range = TimeRangeFilter.between(start, end)
            val fresh = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, range)).records.map { r ->
                // An awakening = an awake stage between two sleep stages (lying awake before sleep or after waking doesn't count).
                val ordered = r.stages.sortedBy { it.startTime }
                val firstSleep = ordered.indexOfFirst { stageName(it.stage) != "Awake" }
                val lastSleep = ordered.indexOfLast { stageName(it.stage) != "Awake" }
                val wakes = if (firstSleep < 0) 0 else (firstSleep..lastSleep).count { i ->
                    stageName(ordered[i].stage) == "Awake" && (i == firstSleep || stageName(ordered[i - 1].stage) != "Awake")
                }
                val timeline = ordered.map { Stage(it.startTime.toEpochMilli(), it.endTime.toEpochMilli(), stageName(it.stage)) }
                Sleep(r.startTime.toEpochMilli(), r.endTime.toEpochMilli(), stageMinutes(timeline), wakes, timeline)
            }.sortedByDescending { it.start }
            _sleep.value = SleepStore(context).add(fresh).nights
            shared = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, range)).records.map { r ->
                Workout(r.startTime.toEpochMilli(), r.endTime.toEpochMilli(), exerciseName(r.exerciseType), r.title, r.metadata.dataOrigin.packageName)
            }
            showStrapWorkouts(context)
            noteReceived(context, fresh)
            readProfile(client, granted)
            _bloodPressure.value = if (bloodPressurePermission !in granted) null else
                client.readRecords(ReadRecordsRequest(BloodPressureRecord::class, TimeRangeFilter.between(end.minusSeconds(7L * 24 * 3600), end))).records
                    .maxByOrNull { it.time }?.let { Triple(it.time.toEpochMilli(), it.systolic.inMillimetersOfMercury.toInt(), it.diastolic.inMillimetersOfMercury.toInt()) }
        } catch (e: Exception) {
            Log.w(TAG, "Health Connect read failed", e)
        }
    }

    /** Samsung Health packs heart rate into blocks of about an hour, and Health Connect finds a block by its start. */
    private const val HEART_BLOCK_MS = 3 * 3600_000L

    /** Heart-rate samples (time, bpm) between [from] and [to]; empty when not allowed or not there. */
    suspend fun heartRate(context: Context, from: Long, to: Long): List<kotlin.Pair<Long, Int>> =
        com.pulsehrv.app.mobile.strap.StrapExercise.overlay(sharedHeartRate(context, from, to),
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.pulsehrv.app.mobile.strap.StrapHeart.exercises(context) }, from, to)

    /** The watch's own heart rate, without the strap laid over it. */
    suspend fun watchHeart(context: Context, from: Long, to: Long) = sharedHeartRate(context, from, to)

    private suspend fun sharedHeartRate(context: Context, from: Long, to: Long): List<kotlin.Pair<Long, Int>> {
        if (!isAvailable(context)) return emptyList()
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            if (heartRatePermission !in client.permissionController.getGrantedPermissions()) return emptyList()
            // Asked for from earlier, or the block already running at [from] would be missed; samples outside are dropped below.
            val range = TimeRangeFilter.between(Instant.ofEpochMilli(from - HEART_BLOCK_MS), Instant.ofEpochMilli(to))
            val records = mutableListOf<HeartRateRecord>()
            var page: String? = null
            do { // a whole day can be more records than one answer holds
                val answer = client.readRecords(ReadRecordsRequest(HeartRateRecord::class, range, pageToken = page))
                records += answer.records
                page = answer.pageToken
            } while (!page.isNullOrEmpty())
            records.flatMap { r -> r.samples.map { it.time.toEpochMilli() to it.beatsPerMinute.toInt() } }
                .filter { it.first in from..to }.sortedBy { it.first }
        } catch (e: Exception) { Log.w(TAG, "Heart rate read failed", e); emptyList() }
    }

    /**
     * Steps, floors and (with [walks]) the stretches of walking between [from] and [to]; null when nothing is allowed or shared.
     * Health Connect adds them up itself, so steps counted by both the phone and the watch are not counted twice.
     */
    suspend fun movement(context: Context, from: Long, to: Long, walks: Boolean = true): Movement.Day? {
        if (to <= from || !isAvailable(context)) return null
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            val steps = stepsPermission in granted; val floors = floorsPermission in granted
            if (!steps && !floors) return null
            val range = TimeRangeFilter.between(Instant.ofEpochMilli(from), Instant.ofEpochMilli(to))
            val sum = client.aggregate(AggregateRequest(setOfNotNull(StepsRecord.COUNT_TOTAL.takeIf { steps }, FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL.takeIf { floors }), range))
            val slices = if (!steps || !walks) emptyList() else client.aggregateGroupByDuration(AggregateGroupByDurationRequest(setOf(StepsRecord.COUNT_TOTAL), range, java.time.Duration.ofMinutes(Movement.SLICE_MIN.toLong())))
                .map { Movement.Slice(it.startTime.toEpochMilli(), it.endTime.toEpochMilli(), it.result[StepsRecord.COUNT_TOTAL] ?: 0L) }
            Movement.Day(sum[StepsRecord.COUNT_TOTAL], sum[FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL]?.roundToInt(), Movement.walks(slices))
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { Log.w(TAG, "Steps read failed", e); null }
    }

    /** The newest VO2 max any app shared in the last 180 days (Samsung Health may keep its own to itself). */
    suspend fun latestVo2Max(context: Context, now: Long = System.currentTimeMillis()): com.pulsehrv.app.mobile.workout.Vo2Max? = vo2History(context, now).lastOrNull()

    /** Every VO2 max shared in the last 180 days, oldest first. */
    suspend fun vo2History(context: Context, now: Long = System.currentTimeMillis()): List<com.pulsehrv.app.mobile.workout.Vo2Max> {
        if (!isAvailable(context)) return emptyList()
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            if (vo2Permission !in client.permissionController.getGrantedPermissions()) return emptyList()
            client.readRecords(ReadRecordsRequest(Vo2MaxRecord::class, TimeRangeFilter.between(Instant.ofEpochMilli(now - 180 * 86_400_000L), Instant.ofEpochMilli(now))))
                .records.sortedBy { it.time }.map { com.pulsehrv.app.mobile.workout.Vo2Max(it.vo2MillilitersPerMinuteKilogram, measured = true, date = it.time.toEpochMilli()) }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { Log.w(TAG, "VO2 max read failed", e); emptyList() }
    }

    /** True when the app [pkg] has shared any workout with Health Connect in the last year (needs the workout permission). */
    suspend fun sharesWorkouts(context: Context, pkg: String): Boolean? {
        if (!isAvailable(context)) return null
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            if (!client.permissionController.getGrantedPermissions().containsAll(corePermissions)) return null
            val range = TimeRangeFilter.between(Instant.now().minusSeconds(365L * 24 * 3600), Instant.now())
            client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, range, dataOriginFilter = setOf(androidx.health.connect.client.records.metadata.DataOrigin(pkg)), pageSize = 1)).records.isNotEmpty()
        } catch (e: Exception) { Log.w(TAG, "Workout source check failed", e); null }
    }

    /** Shows nights that came from a backup. */
    fun showStoredSleep(context: Context) { _sleep.value = SleepStore(context).read().nights }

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
