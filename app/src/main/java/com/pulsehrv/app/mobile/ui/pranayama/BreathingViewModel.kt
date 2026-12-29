package com.pulsehrv.app.mobile.ui.pranayama

import com.pulsehrv.app.mobile.pranayama.RecommendInput
import com.pulsehrv.app.mobile.pranayama.PranayamaRecommender
import com.pulsehrv.app.mobile.pranayama.ForYouNow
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
    data class Suggestion(val practice: PranayamaPractice, val reason: String, val why: List<String> = emptyList())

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

    val state: StateFlow<BreathingUiState> = combine(query, store.data, readings.sessions, now, readings.workouts) { q, data, sessions, t, workouts ->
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
            suggestion = suggest(sessions, t, data.history, workouts.map { it.end }, com.pulsehrv.app.mobile.HealthConnectRepository.bloodPressure.value),
            recent = com.pulsehrv.app.mobile.pranayama.PracticeStats.recent(data, today)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BreathingUiState())

    fun search(q: String) { query.value = q }

    /** The switch on a recent card: kept with the practice's other settings. */
    fun setMeasureHrv(r: com.pulsehrv.app.mobile.pranayama.PracticeStats.Recent, on: Boolean) {
        val c = r.config
        val saved = storeRef.settings(r.practice.id) ?: com.pulsehrv.app.mobile.pranayama.SavedSettings(c.baseInhaleSec, c.cycles, c.difficulty.name, c.grow, null, c.stageCycles, c.restSec,
            c.parts, c.ramp?.let { listOf(it.startSec, it.stepSec, it.stopSec) }, on, c.build)
        storeRef.remember(r.practice.id, saved.copy(hrv = on))
    }

    /** Start without the setup page: the user's own settings and mudra, else the best mudras for now. */
    fun startNow(r: com.pulsehrv.app.mobile.pranayama.PracticeStats.Recent): PranayamaRoute {
        val t = System.currentTimeMillis()
        val input = RecommendInput.from(sessionsNow(), t, Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).hour)
        // A practice with a consent or a caution goes through the setup page, as from its own page.
        if (r.practice.advanced || !PranayamaRecommender.allowed(r.practice, input)) return PranayamaRoute.Setup(r.practice.id)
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

/** The practice for now and why (see [ForYouNow]). */
internal fun suggest(
    sessions: List<MeasurementSession>, now: Long,
    practices: List<PracticeRecord> = emptyList(), exerciseEnds: List<Long> = emptyList(), pressure: Triple<Long, Int, Int>? = null
): BreathingUiState.Suggestion {
    val pick = ForYouNow.pick(ForYouNow.at(now, sessions, practices, exerciseEnds, pressure))
    return BreathingUiState.Suggestion(PranayamaCatalog.byId(pick.practiceId)!!, "why this one", pick.why)
}