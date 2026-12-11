package com.pulsehrv.app.mobile.ui.reading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pulsehrv.app.HrvMethods
import com.pulsehrv.app.MethodResult
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingRecalc
import com.pulsehrv.app.mobile.ReadingTags
import com.pulsehrv.app.mobile.SessionIbiEntity
import com.pulsehrv.app.mobile.data.ReadingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The reading's beat intervals as the "Read more" sheet draws them. */
sealed interface BeatsState {
    data object Loading : BeatsState
    /** Taken before beats were stored: can't be drawn or recalculated. */
    data object NotStored : BeatsState
    /** [beats] = (sequence number, interval ms); [kept] = sequence numbers the filter keeps. */
    data class Loaded(val beats: List<Pair<Int, Int>>, val kept: Set<Int>, val tolerance: Double, val capMs: Double) : BeatsState
}

data class ReadingDetailUiState(
    val tags: Set<String>,
    val beats: BeatsState = BeatsState.Loading,
    /** New values from "Recalculate", shown before the user saves them. */
    val preview: MeasurementSession? = null,
    /** Every HRV method run on this reading, side by side; empty until the beats are loaded. */
    val comparison: List<MethodResult> = emptyList()
)

/**
 * One reading's "Read more" sheet: its tags, its beat intervals, and recalculating it with the
 * current Beat filter. The sheet draws [state] and calls these functions; it never touches storage.
 */
class ReadingDetailViewModel(
    private val reading: MeasurementSession,
    private val readings: ReadingsRepository,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _state = MutableStateFlow(ReadingDetailUiState(tags = reading.tagList.toSet()))
    val state: StateFlow<ReadingDetailUiState> = _state.asStateFlow()

    private var ibis: SessionIbiEntity? = null

    init {
        viewModelScope.launch {
            showBeats(readings.loadBeats(reading.id))
            // A reading that just arrived may have its beats written a moment later: look again briefly.
            var tries = 0
            while (ibis == null && tries < 10 && now() - reading.timestamp < 5 * 60_000L) {
                delay(1000L); tries++
                readings.loadBeats(reading.id)?.let { showBeats(it) }
            }
        }
    }

    private fun showBeats(data: SessionIbiEntity?) {
        ibis = data
        _state.update {
            it.copy(beats = if (data == null) BeatsState.NotStored else {
                val (tol, cap) = readings.beatFilterSetting()
                BeatsState.Loaded(
                    beats = ReadingRecalc.parse(data.raw).map { b -> b.seq to b.ibiMs },
                    kept = ReadingRecalc.filter(data, tol).cleaned.map { b -> b.seq }.toSet(),
                    tolerance = tol, capMs = cap
                )
            }, comparison = if (data == null) emptyList() else {
                val (tol, cap) = readings.beatFilterSetting()
                // Newer readings keep Samsung's beats apart (the stored beats may be ours); older ones store only Samsung's
                val r = current()
                val samsungOwn = r.samsungIbis.isNotEmpty()
                HrvMethods.compare(
                    samsung = ReadingRecalc.parse(if (samsungOwn) r.samsungIbis else data.raw),
                    samsungTotalBeats = if (samsungOwn) r.samsungTotalBeats else data.totalBeats,
                    sensorHr = data.sensorHrAvg,
                    pulseSignal = ReadingRecalc.parse(r.ppgIbis), tolerance = tol, capMs = cap
                )
            })
        }
    }

    /** The stored reading as it is now (another screen may have changed it since this sheet opened). */
    private fun current() = readings.sessions.value.firstOrNull { it.id == reading.id } ?: reading

    fun setTags(tags: Set<String>) {
        _state.update { it.copy(tags = tags) }
        readings.save(current().copy(tags = ReadingTags.join(tags)))
    }

    fun previewRecalc() {
        val data = ibis ?: return
        val loaded = _state.value.beats as? BeatsState.Loaded ?: return
        _state.update { it.copy(preview = ReadingRecalc.recalc(current(), data, loaded.tolerance, loaded.capMs)) }
    }

    fun saveRecalc() {
        val p = _state.value.preview ?: return
        readings.saveRecalculated(reading.id, p)
        _state.update { it.copy(preview = null) }
    }

    fun cancelRecalc() = _state.update { it.copy(preview = null) }

    companion object {
        fun factory(reading: MeasurementSession, readings: ReadingsRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { ReadingDetailViewModel(reading, readings) }
        }
    }
}
