package com.pulsehrv.app.mobile.ui.pranayama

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
    val effects: List<PracticeEffects.Effect> = emptyList()
) {
    val favourites: List<PranayamaPractice> get() = data.favourites.mapNotNull { PranayamaCatalog.byId(it) }
    fun sessionsOn(day: LocalDate): List<PracticeRecord> = data.history.filter { it.localDate() == day }
}

fun PracticeRecord.localDate(): LocalDate = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()

/** The Breathing tab: search, calendar, sections. Reads the practice log and the readings (for before/after). */
class BreathingViewModel(readings: ReadingsRepository, store: PracticeStore) : ViewModel() {
    private val query = MutableStateFlow("")

    val state: StateFlow<BreathingUiState> = combine(query, store.data, readings.sessions) { q, data, sessions ->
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
            effects = PracticeEffects.effects(data.history, sessions)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BreathingUiState())

    fun search(q: String) { query.value = q }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!! as Application
                BreathingViewModel(AppReadingsRepository(app), PracticeStore(app))
            }
        }
    }
}
