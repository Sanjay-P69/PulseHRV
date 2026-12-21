package com.pulsehrv.app.mobile.ui.pranayama

import com.pulsehrv.app.mobile.pranayama.RecommendInput
import com.pulsehrv.app.mobile.pranayama.PranayamaRecommender
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.ReadingInsights
import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.data.AppReadingsRepository
import com.pulsehrv.app.mobile.data.ReadingsRepository
import com.pulsehrv.app.mobile.pranayama.PracticeData
import com.pulsehrv.app.mobile.pranayama.PracticeEffects
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.PranayamaPractice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class BreathingUiState(
    val query: String = "",
    val results: List<PranayamaPractice> = PranayamaCatalog.all,
    val data: PracticeData = PracticeData(),
    val readings: List<MeasurementSession> = emptyList(),
    val practiceDays: Set<LocalDate> = emptySet(),
    val streak: Int = 0,
    val monthMinutes: Int = 0,
    val effects: List<PracticeEffects.Effect> = emptyList(),
    val suggestion: Suggestion? = null,
    /** Finished lately, newest first: Start goes straight to the practice with the user's own settings. */
    val recent: List<com.pulsehrv.app.mobile.pranayama.PracticeStats.Recent> = emptyList()
) {
    /** One practice for now, with the reason in a few words ("your 1:15 PM reading was busy"). */
    data class Suggestion(val practice: PranayamaPractice, val reason: String)

    val favourites: List<PranayamaPractice> get() = data.favourites.mapNotNull { PranayamaCatalog.byId(it) }
    fun sessionsOn(day: LocalDate): List<PracticeRecord> = data.history.filter { it.localDate() == day }
}

fun PracticeRecord.localDate(): LocalDate = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()

/** The Breathing tab: search, calendar, sections. Reads the practice log and the readings (for before/after). */
class BreathingViewModel(private val readings: ReadingsRepository, private val storeRef: PracticeStore) : ViewModel() {
    private val store get() = storeRef
    private fun sessionsNow() = readings.sessions.value
    private val query = MutableStateFlow("")
    private val now = MutableStateFlow(System.currentTimeMillis())

    /** The suggestion follows the time of day; called whenever the tab opens. */
    fun refreshSuggestion() { now.value = System.currentTimeMillis() }

    val state: StateFlow<BreathingUiState> = combine(query, store.data, readings.sessions, now) { q, data, sessions, t ->
        val days = data.history.map { it.localDate() }.toSet()
        val today = LocalDate.now()
        BreathingUiState(
            query = q,
            results = PranayamaCatalog.search(q),
            data = data,
            readings = sessions,
            practiceDays = days,
            streak = PracticeEffects.streak(days, today),
            monthMinutes = data.history.filter { it.localDate().month == today.month && it.localDate().year == today.year }.sumOf { it.durationSec } / 60,
            effects = PracticeEffects.effects(data.history, sessions),
            suggestion = suggest(sessions, t),
            recent = com.pulsehrv.app.mobile.pranayama.PracticeStats.recent(data, today)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BreathingUiState())

    fun search(q: String) { query.value = q }

    /** Start without the setup page: the user's own settings and mudra, else the best mudras for now. */
    fun startNow(r: com.pulsehrv.app.mobile.pranayama.PracticeStats.Recent): PranayamaRoute.Pacer {
        val t = System.currentTimeMillis()
        val input = RecommendInput.from(sessionsNow(), t, Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).hour)
        val saved = storeRef.data.value.settings[r.practice.id]?.mudraId?.let { com.pulsehrv.app.mobile.pranayama.MudraCatalog.byId(it) }
        val mudras = (listOfNotNull(saved) + PranayamaRecommender.topMudras(r.practice, input)).distinct().take(3)
        return PranayamaRoute.Pacer(r.config, mudras, 0)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!! as Application
                BreathingViewModel(AppReadingsRepository(app), PracticeStore(app))
            }
        }
    }
}

/** The practice for now and why: today's latest clear reading when it calls for calm, else the time of day. */
internal fun suggest(sessions: List<MeasurementSession>, now: Long): BreathingUiState.Suggestion {
    val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
    val input = RecommendInput.from(sessions, now, hour)
    val rec = PranayamaRecommender.recommend(input)
    val last = sessions.filter { !it.isLowQuality && !it.isExercise && it.timestamp in ReadingTrends.dayStart(now)..now }.maxByOrNull { it.timestamp }
    val state = last?.let { ReadingInsights.state(it, ReadingInsights.baseline(sessions, now)) }
    val reason = if (state == ReadingInsights.State.BUSY || state == ReadingInsights.State.STRAINED)
        "your ${java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(last!!.timestamp))} reading was ${state.title.lowercase()}"
    else "fits the ${PranayamaRecommender.dayPart(hour).label.lowercase()}"
    return BreathingUiState.Suggestion(rec.practice, reason)
}
