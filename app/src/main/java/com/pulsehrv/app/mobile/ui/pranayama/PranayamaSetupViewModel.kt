package com.pulsehrv.app.mobile.ui.pranayama

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pulsehrv.app.mobile.data.AppReadingsRepository
import com.pulsehrv.app.mobile.data.ReadingsRepository
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.Difficulty
import com.pulsehrv.app.mobile.pranayama.Mudra
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.PranayamaPractice
import com.pulsehrv.app.mobile.pranayama.PranayamaRecommender
import com.pulsehrv.app.mobile.pranayama.RecommendInput
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import kotlin.math.roundToInt

data class PranayamaSetupUiState(
    val config: SessionConfig,
    val totalSec: Double,
    val autoIncrease: Boolean,
    /** Uninterrupted completions of this practice; every 3 adds +0.5 s to the base when auto is on. */
    val completions: Int,
    val mudras: List<Mudra>,
    val selectedMudra: Int = 0,
    val expandedMudra: Int? = null,
    /** Shown instead of starting when the practice isn't advised right now (night / high stress). */
    val caution: String? = null
) {
    val practice: PranayamaPractice get() = config.practice
    val progressionLevel: Int get() = BreathTimeline.progressionLevel(completions)
}

/**
 * Practice setup: inhale base (ratio lock), cycles ⇄ duration two-way sync, difficulty level and
 * auto-increase. All timing maths is in [BreathTimeline]; this only holds the choices.
 */
class PranayamaSetupViewModel(
    private val readings: ReadingsRepository,
    private val store: PracticeStore,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {
    private val _state = MutableStateFlow<PranayamaSetupUiState?>(null)
    val state: StateFlow<PranayamaSetupUiState?> = _state.asStateFlow()

    fun load(practiceId: String) {
        if (_state.value?.practice?.id == practiceId) return
        val practice = PranayamaCatalog.byId(practiceId) ?: return
        val now = clock()
        val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        val input = RecommendInput.from(readings.sessions.value, now, hour)
        val auto = store.autoIncrease()
        val done = store.completions(practice.id)
        val base = if (auto) BreathTimeline.progressedBase(practice.defaultBaseInhaleSec, done) else practice.defaultBaseInhaleSec
        val config = SessionConfig(practice, baseInhaleSec = base, warmUp = auto)
        val caution = when {
            !PranayamaRecommender.allowed(practice, input) && input.highStress ->
                "Your stress is high. Long holds and fast breathing are better left for a calmer moment."
            !PranayamaRecommender.allowed(practice, input) ->
                "This is an energising practice. Close to bedtime it can make sleep harder."
            else -> null
        }
        _state.value = PranayamaSetupUiState(config, BreathTimeline.totalSec(config), auto, done,
            PranayamaRecommender.topMudras(practice, input), caution = caution)
    }

    private fun update(c: SessionConfig) {
        _state.value = _state.value?.copy(config = c, totalSec = BreathTimeline.totalSec(c))
    }

    /** Snaps to 0.1 s and keeps it in 1–10 s. */
    fun setBase(sec: Double) {
        val s = _state.value ?: return
        update(s.config.copy(baseInhaleSec = ((sec * 10).roundToInt() / 10.0).coerceIn(BreathTimeline.MIN_BASE, BreathTimeline.MAX_BASE)))
    }

    fun stepBase(delta: Double) { _state.value?.let { setBase(it.config.baseInhaleSec + delta) } }

    fun setCycles(cycles: Int) {
        val s = _state.value ?: return
        val p = s.practice
        val n = if (p.isMultiStage) (cycles / p.cyclesPerPass).coerceAtLeast(1) * p.cyclesPerPass else cycles.coerceIn(1, 200)
        update(s.config.copy(cycles = n))
    }

    fun stepCycles(up: Boolean) {
        val s = _state.value ?: return
        val step = if (s.practice.isMultiStage) s.practice.cyclesPerPass else 1
        setCycles(s.config.cycles + if (up) step else -step)
    }

    fun setDurationSec(targetSec: Double) {
        val s = _state.value ?: return
        update(s.config.copy(cycles = BreathTimeline.cyclesForDuration(s.config, targetSec)))
    }

    fun setDifficulty(d: Difficulty) { _state.value?.let { update(it.config.copy(difficulty = d)) } }

    fun setAutoIncrease(on: Boolean) {
        val s = _state.value ?: return
        store.setAutoIncrease(on)
        val p = s.practice
        val base = if (on) BreathTimeline.progressedBase(p.defaultBaseInhaleSec, s.completions) else p.defaultBaseInhaleSec
        _state.value = s.copy(autoIncrease = on)
        update(s.config.copy(baseInhaleSec = base, warmUp = on))
    }

    fun selectMudra(i: Int) {
        val s = _state.value ?: return
        _state.value = s.copy(selectedMudra = i, expandedMudra = if (s.expandedMudra == i) null else i)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!! as Application
                PranayamaSetupViewModel(AppReadingsRepository(app), PracticeStore(app))
            }
        }
    }
}
