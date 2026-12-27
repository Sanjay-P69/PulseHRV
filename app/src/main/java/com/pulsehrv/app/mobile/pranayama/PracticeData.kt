package com.pulsehrv.app.mobile.pranayama

import com.google.gson.Gson

/** One finished (or stopped) breathing session. */
data class PracticeRecord(
    val practiceId: String,
    val completedCycles: Int,
    val durationSec: Int,
    val baseInhaleSec: Double,
    val mudraUsed: String?,
    val timestamp: Long,
    val completed: Boolean,
    /** Name shown in the log (a saved own version keeps its own name). */
    val name: String? = null,
    /** Heart rate from the watch just before and at the end; null when the watch sent none. */
    val hrBefore: Int? = null,
    val hrAfter: Int? = null,
    /** The watch's heart rate during the practice: seconds from the start, bpm, and 1 while breathing in. */
    val hrLine: List<List<Int>>? = null,
    /** Seconds spent breathing in and out. */
    val inSec: Int? = null,
    val outSec: Int? = null,
    /** HRV while breathing: seconds from the start and RMSSD of the last minute, in ms. Kept apart from readings. */
    val hrvLine: List<List<Int>>? = null,
    /** Share of the heart's movement in time with the guide, %. */
    val followPct: Int? = null,
    /** Best-pace test: for each pace, breaths a minute × 10, heart swing × 10 and follow %. */
    val paces: List<List<Int>>? = null,
    /** Averages over the practice from each instrument, when the strap was worn: heart, then HRV. */
    val strap: List<Int>? = null,
    val watch: List<Int>? = null
) {
    val endTs: Long get() = timestamp + durationSec * 1000L
}

/** What the user last chose for a practice; reopens next time. */
data class SavedSettings(
    val baseInhaleSec: Double,
    val cycles: Int,
    val difficulty: String = Difficulty.L2.name,
    val autoIncrease: Boolean = false,
    val mudraId: String? = null,
    /** Sudarshan Kriya: breaths of each stage (the finish last) and the rest at the end. */
    val stageCycles: List<Int>? = null,
    val restSec: Int = 0,
    /** Own seconds: each part per stage. */
    val parts: List<List<Double>>? = null,
    /** Growing pause: start, step and top in seconds. */
    val ramp: List<Double>? = null,
    /** "Also measure HRV"; null (kept before this existed) means on. */
    val hrv: Boolean? = null,
    val build: BuildUp? = null
)

/** "Save my version": a practice with the user's own settings and name. */
data class OwnVersion(val id: String, val name: String, val practiceId: String, val settings: SavedSettings)

/** Everything the breathing tab keeps. Stored as one JSON blob and carried in the Drive backup. */
data class PracticeData(
    val history: List<PracticeRecord> = emptyList(),
    val settings: Map<String, SavedSettings> = emptyMap(),
    val completions: Map<String, Int> = emptyMap(),
    val favourites: Set<String> = emptySet(),
    val ownVersions: List<OwnVersion> = emptyList(),
    val reminderMinuteOfDay: Int? = null,
    val lowReadingPrompts: Boolean = true,
    val lastPromptTs: Long = 0L,
    /** Breaths a minute that gave the highest HRV in the best-pace test. */
    val bestPaceBpm: Double? = null,
    /** Breath-hold check results: timestamp → seconds. */
    val holdChecks: List<Pair<Long, Int>> = emptyList(),
    val activePlan: ActivePlan? = null,
    /** When each practice was last started, so it shows under Recent at once. */
    val lastStarted: Map<String, Long> = emptyMap()
) {
    fun withRecord(r: PracticeRecord): PracticeData = copy(
        history = (history + r).takeLast(MAX_HISTORY).let { all -> all.mapIndexed { i, x -> if (i < all.size - MAX_LINES && (x.hrLine != null || x.hrvLine != null)) x.copy(hrLine = null, hrvLine = null) else x } },
        completions = if (r.completed) completions + (r.practiceId to (completions[r.practiceId] ?: 0) + 1) else completions
    )

    /** Restore: merge keeps both histories (no duplicates); replace takes the backup as it is. */
    fun mergedWith(other: PracticeData, merge: Boolean): PracticeData = if (!merge) other else copy(
        history = (history + other.history).distinctBy { it.timestamp to it.practiceId }.sortedBy { it.timestamp }.takeLast(MAX_HISTORY),
        settings = other.settings + settings,
        completions = (completions.keys + other.completions.keys).associateWith { maxOf(completions[it] ?: 0, other.completions[it] ?: 0) },
        favourites = favourites + other.favourites,
        ownVersions = (ownVersions + other.ownVersions).distinctBy { it.id },
        holdChecks = (holdChecks + other.holdChecks).distinctBy { it.first }.sortedBy { it.first },
        lastStarted = (lastStarted.keys + other.lastStarted.keys).associateWith { maxOf(lastStarted[it] ?: 0L, other.lastStarted[it] ?: 0L) }
    )

    fun toJson(): String = gson.toJson(this)

    companion object {
        const val MAX_HISTORY = 2000
        /** Heart lines are bulky, so only the newest practices keep theirs. */
        const val MAX_LINES = 100
        private val gson = Gson()
        fun fromJson(json: String?): PracticeData =
            json?.let { runCatching { gson.fromJson(it, PracticeData::class.java) }.getOrNull() }?.normalised() ?: PracticeData()

        // Gson leaves missing fields null in Kotlin data classes; put the defaults back.
        @Suppress("SENSELESS_COMPARISON")
        private fun PracticeData.normalised() = PracticeData(
            history = history ?: emptyList(), settings = settings ?: emptyMap(), completions = completions ?: emptyMap(),
            favourites = favourites ?: emptySet(), ownVersions = ownVersions ?: emptyList(), reminderMinuteOfDay = reminderMinuteOfDay,
            lowReadingPrompts = lowReadingPrompts, lastPromptTs = lastPromptTs, bestPaceBpm = bestPaceBpm,
            holdChecks = holdChecks ?: emptyList(), activePlan = activePlan, lastStarted = lastStarted ?: emptyMap()
        )
    }
}

/** A 7- or 14-day plan: one practice a day, stepping up gently. */
data class ActivePlan(val planId: String, val startedAt: Long)
