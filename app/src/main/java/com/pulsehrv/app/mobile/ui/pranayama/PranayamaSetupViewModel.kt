package com.pulsehrv.app.mobile.ui.pranayama

import com.pulsehrv.app.mobile.pranayama.BuildUp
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
import com.pulsehrv.app.mobile.pranayama.PracticeStats
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.PranayamaPractice
import com.pulsehrv.app.mobile.pranayama.PranayamaRecommender
import com.pulsehrv.app.mobile.pranayama.RecommendInput
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import com.pulsehrv.app.mobile.pranayama.SavedSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import kotlin.math.roundToInt

data class PranayamaSetupUiState(
    val config: SessionConfig,
    val totalSec: Double,
    val mudras: List<Mudra>,
    val selectedMudra: Int = 0,
    /** Shown instead of starting when the practice isn't advised right now (night / high stress). */
    val caution: String? = null,
    /** True when the settings shown are the user's last ones, not the defaults. */
    val isRemembered: Boolean = false,
    val isFavourite: Boolean = false
) {
    val practice: PranayamaPractice get() = config.practice
}

/** Practice setup. All timing maths is in [BreathTimeline]; this only holds the choices and stores each change. */
class PranayamaSetupViewModel(
    private val readings: ReadingsRepository,
    private val store: PracticeStore,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {
    private val _state = MutableStateFlow<PranayamaSetupUiState?>(null)
    /** What storage held when the page was last in step with it. */
    private var kept: SavedSettings? = null
    val state: StateFlow<PranayamaSetupUiState?> = _state.asStateFlow()

    /** Opens a practice; [mudraId] is a mudra picked on the Mudras pages. */
    fun load(practiceId: String, mudraId: String? = null) {
        // A finished session may have changed what is stored (breaths added), so read it again.
        if (_state.value?.practice?.id != practiceId || store.settings(practiceId) != kept) open(practiceId)
        mudraId?.let(::chooseMudra)
    }

    private fun open(practiceId: String) {
        val practice = PranayamaCatalog.byId(practiceId) ?: return
        val now = clock()
        val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        val input = RecommendInput.from(readings.sessions.value, now, hour)
        val saved = store.settings(practice.id)
        val config = PracticeStats.configFor(practice, saved)
        val caution = when {
            !PranayamaRecommender.allowed(practice, input) && input.highStress ->
                "Your stress is high. Long holds and fast breathing are better left for a calmer moment."
            !PranayamaRecommender.allowed(practice, input) ->
                "This is an energising practice. Close to bedtime it can make sleep harder."
            else -> null
        }
        val mudras = PranayamaRecommender.topMudras(practice, input).let { top ->
            val chosen = saved?.mudraId?.let { com.pulsehrv.app.mobile.pranayama.MudraCatalog.byId(it) }
            if (chosen == null || chosen in top) top else listOf(chosen) + top.take(2)
        }
        val sel = saved?.mudraId?.let { id -> mudras.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
        _state.value = PranayamaSetupUiState(config, BreathTimeline.totalSec(config), mudras, selectedMudra = sel,
            caution = caution, isRemembered = saved != null, isFavourite = practice.id in store.data.value.favourites)
        kept = saved
    }

    /** Every change is stored at once. */
    private fun update(c: SessionConfig) {
        _state.value = _state.value?.copy(config = c, totalSec = BreathTimeline.totalSec(c))
        rememberCurrent()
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
        val n = if (p.isMultiStage) (cycles / p.cyclesPerPass).coerceAtLeast(1) * p.cyclesPerPass else cycles.coerceIn(1, BreathTimeline.MAX_BREATHS)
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

    fun setMeasureHrv(on: Boolean) { _state.value?.let { update(it.config.copy(measureHrv = on)) } }

    fun setDifficulty(d: Difficulty) { _state.value?.let { update(it.config.copy(difficulty = d)) } }

    /** Breaths of stage [i] (the slow finish is the last one). */
    fun stepStage(i: Int, delta: Int) {
        val c = _state.value?.config ?: return
        val now = c.stages.map { it.cycles } + listOfNotNull(c.finish?.cycles)
        update(c.copy(stageCycles = now.mapIndexed { k, n -> if (k == i) (n + delta).coerceIn(1, 60) else n }))
    }

    fun setRounds(n: Int) { _state.value?.let { update(it.config.copy(cycles = n * it.practice.cyclesPerPass)) } }
    fun setRest(on: Boolean) { _state.value?.let { update(it.config.copy(restSec = if (on) REST_SEC else 0)) } }

    /** Puts a mudra first and selects it. */
    fun chooseMudra(id: String) {
        val s = _state.value ?: return
        val m = com.pulsehrv.app.mobile.pranayama.MudraCatalog.byId(id) ?: return
        val i = s.mudras.indexOf(m)
        _state.value = if (i >= 0) s.copy(selectedMudra = i) else s.copy(mudras = listOf(m) + s.mudras.take(2), selectedMudra = 0)
        rememberCurrent()
    }

    fun rememberCurrent() {
        val s = _state.value ?: return
        val set = current(s)
        store.remember(s.practice.id, set)
        kept = set
        _state.value = s.copy(isRemembered = true)
    }

    private fun current(s: PranayamaSetupUiState) = SavedSettings(s.config.baseInhaleSec, s.config.cycles, s.config.difficulty.name,
        s.config.grow, s.mudras.getOrNull(s.selectedMudra)?.id, s.config.stageCycles, s.config.restSec,
        s.config.parts, s.config.ramp?.let { listOf(it.startSec, it.stepSec, it.stopSec) }, s.config.measureHrv, s.config.build)

    /** Easy, Standard or Deep: the breath in proportion, as the exercise is made. */
    fun setLevel(d: Difficulty) { _state.value?.takeIf { d != it.config.difficulty || it.config.parts != null }?.let { update(it.config.copy(difficulty = d, parts = null, build = it.config.build.copy(steps = 0, done = 0))) } }

    fun setBuildUp(on: Boolean) { _state.value?.let { update(it.config.copy(build = it.config.build.copy(on = on))) } }

    fun stepBuildMax(delta: Int) {
        _state.value?.let { update(it.config.copy(build = it.config.build.copy(maxInSec = (it.config.build.maxInSec + delta).coerceIn(BuildUp.MAX_CHOICES)))) }
    }

    /** One part of one stage, in half seconds, 0 to 20 s (in-breath and out-breath at least 1 s). Sudarshan Kriya's are fixed. */
    fun stepPart(stage: Int, part: Int, delta: Double) {
        val c = _state.value?.config ?: return
        if (c.practice.id == PranayamaCatalog.SUDARSHAN_KRIYA) return
        val count = c.practice.stages.size + if (c.practice.finish != null) 1 else 0
        // Seconds set by hand start from what is shown, and the steps start again from there.
        val built = c.canBuildUp && c.build.extraSec > 0
        val now = if (built) listOf(c.secondsOf(0)) else c.parts ?: (0 until count).map { i -> c.secondsOf(i).map(::half) }
        val min = if (part == 0 || part == 2) 1.0 else 0.0
        update(c.copy(build = c.build.copy(steps = 0, done = 0), parts = now.mapIndexed { i, p -> if (i != stage) p else p.mapIndexed { k, v -> if (k == part) (v + delta).coerceIn(min, MAX_PART) else v } }))
    }

    fun setGrow(on: Boolean) { _state.value?.let { update(it.config.copy(grow = on)) } }

    /** Stress Relief and Growing Pause: where the pause starts, how much it grows each breath, where it stops. */
    fun stepRamp(which: Int, delta: Double) {
        val c = _state.value?.config ?: return
        val r = c.ramp ?: return
        val v = listOf(r.startSec, r.stepSec, r.stopSec).toMutableList()
        v[which] = (v[which] + delta).coerceIn(if (which == 1) 0.5 else 0.0, MAX_PART)
        if (v[0] > v[2]) v[if (which == 0) 2 else 0] = v[which]
        update(c.copy(ramp = com.pulsehrv.app.mobile.pranayama.Ramp(v[0], v[1], v[2])))
    }

    /** Sets of a practice with sets: any number from 1 to 10. */
    fun stepSets(delta: Int) { _state.value?.let { s -> update(s.config.copy(cycles = (s.config.passes + delta).coerceIn(1, 10) * s.practice.cyclesPerPass)) } }

    private fun half(v: Double) = kotlin.math.round(v * 2) / 2

    fun resetToDefault() {
        val s = _state.value ?: return
        store.forget(s.practice.id)
        val c = SessionConfig(s.practice)
        _state.value = s.copy(config = c, totalSec = BreathTimeline.totalSec(c), isRemembered = false, selectedMudra = 0)
        kept = null
    }

    fun ownVersions(): List<com.pulsehrv.app.mobile.pranayama.OwnVersion> {
        val id = _state.value?.practice?.id ?: return emptyList()
        return store.data.value.ownVersions.filter { it.practiceId == id }
    }

    fun applyOwnVersion(v: com.pulsehrv.app.mobile.pranayama.OwnVersion) {
        val s = _state.value ?: return
        val mudra = v.settings.mudraId?.let { id -> s.mudras.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
        _state.value = s.copy(selectedMudra = mudra ?: s.selectedMudra)
        update(PracticeStats.configFor(s.practice, v.settings).copy(build = s.config.build))
    }

    fun deleteOwnVersion(v: com.pulsehrv.app.mobile.pranayama.OwnVersion) =
        store.update { d -> d.copy(ownVersions = d.ownVersions.filter { it.id != v.id }) }

    fun toggleFavourite() {
        val s = _state.value ?: return
        store.toggleFavourite(s.practice.id)
        _state.value = s.copy(isFavourite = !s.isFavourite)
    }

    fun selectMudra(i: Int) {
        val s = _state.value ?: return
        _state.value = s.copy(selectedMudra = i)
        rememberCurrent()
    }

    companion object {
        const val REST_SEC = 300
        const val MAX_PART = 20.0
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!! as Application
                PranayamaSetupViewModel(AppReadingsRepository(app), PracticeStore(app))
            }
        }
    }
}
