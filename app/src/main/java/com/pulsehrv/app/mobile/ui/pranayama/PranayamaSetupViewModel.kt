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
import com.pulsehrv.app.mobile.pranayama.SavedSettings
import com.pulsehrv.app.mobile.pranayama.defaultRamp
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
    /** Shown instead of starting when the practice isn't advised right now (night / high stress). */
    val caution: String? = null,
    /** True when the settings shown are the user's last ones, not the defaults. */
    val isRemembered: Boolean = false,
    val isFavourite: Boolean = false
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
    /** The choices as they were opened or last kept, to see whether anything was changed. */
    private var kept: SavedSettings? = null
    val state: StateFlow<PranayamaSetupUiState?> = _state.asStateFlow()

    /** Opens a practice; [mudraId] is a mudra picked on the Mudras pages. */
    fun load(practiceId: String, mudraId: String? = null) {
        if (_state.value?.practice?.id != practiceId) open(practiceId)
        mudraId?.let(::chooseMudra)
    }

    private fun open(practiceId: String) {
        val practice = PranayamaCatalog.byId(practiceId) ?: return
        val now = clock()
        val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        val input = RecommendInput.from(readings.sessions.value, now, hour)
        val saved = store.settings(practice.id)
        val auto = saved?.autoIncrease ?: false
        val done = store.completions(practice.id)
        // Remembered settings reopen as last used; auto-increase adds its steps on top of the default base.
        val base = when {
            auto -> maxOf(saved?.baseInhaleSec ?: 0.0, BreathTimeline.progressedBase(practice.defaultBaseInhaleSec, done))
            saved != null -> saved.baseInhaleSec
            else -> practice.defaultBaseInhaleSec
        }
        // "Advanced" now means each part on its own; an old saved Advanced level opens as Deep.
        val difficulty = (saved?.difficulty?.let { d -> Difficulty.entries.firstOrNull { it.name == d } } ?: Difficulty.L2).let { if (it == Difficulty.L4) Difficulty.L3 else it }
        val config = SessionConfig(practice, baseInhaleSec = base, cycles = saved?.cycles ?: practice.defaultCycles,
            difficulty = difficulty, warmUp = auto, stageCycles = saved?.stageCycles, restSec = saved?.restSec ?: 0,
            parts = saved?.parts?.takeIf { practice.id != PranayamaCatalog.SUDARSHAN_KRIYA },
            ramp = saved?.ramp?.takeIf { it.size == 3 }?.let { com.pulsehrv.app.mobile.pranayama.Ramp(it[0], it[1], it[2]) } ?: practice.defaultRamp(),
            measureHrv = saved?.hrv ?: true)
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
        _state.value = PranayamaSetupUiState(config, BreathTimeline.totalSec(config), auto, done, mudras, selectedMudra = sel,
            caution = caution, isRemembered = saved != null, isFavourite = practice.id in store.data.value.favourites)
        kept = _state.value?.let(::current)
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

    fun setMeasureHrv(on: Boolean) { _state.value?.let { update(it.config.copy(measureHrv = on)) } }

    fun setDifficulty(d: Difficulty) { _state.value?.let { update(it.config.copy(difficulty = d)) } }

    /** Sudarshan Kriya and Morning Wake-Up: breaths of stage [i] (the slow finish is the last one). */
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
    }

    /** Called on Start: the next visit reopens with these settings. */
    fun rememberCurrent() {
        val s = _state.value ?: return
        store.remember(s.practice.id, current(s))
        kept = current(s)
        _state.value = s.copy(isRemembered = true)
    }

    /** Leaving the page: a changed length, pace or mudra is kept too, even when the practice was not started. */
    fun rememberIfChanged() {
        val s = _state.value ?: return
        if (current(s) != kept) rememberCurrent()
    }

    private fun current(s: PranayamaSetupUiState) = SavedSettings(s.config.baseInhaleSec, s.config.cycles, s.config.difficulty.name,
        s.autoIncrease, s.mudras.getOrNull(s.selectedMudra)?.id, s.config.stageCycles, s.config.restSec,
        s.config.parts, s.config.ramp?.let { listOf(it.startSec, it.stepSec, it.stopSec) }, s.config.measureHrv)

    /** Easy, Standard or Deep: the breath in proportion, as the exercise is made. Advanced: each part on its own, starting from the present seconds. */
    fun setLevel(d: Difficulty) {
        val c = _state.value?.config ?: return
        if (d == Difficulty.L4) {
            if (c.parts == null) update(c.copy(parts = (0 until c.practice.stages.size + (if (c.practice.finish != null) 1 else 0)).map { i -> c.secondsOf(i).map(::half) }))
        } else update(c.copy(difficulty = d, parts = null))
    }

    /** Advanced: one part of one stage, in half seconds, 0 to 20 s (in-breath and out-breath at least 1 s). */
    fun stepPart(stage: Int, part: Int, delta: Double) {
        val c = _state.value?.config ?: return
        val now = c.parts ?: return
        val min = if (part == 0 || part == 2) 1.0 else 0.0
        update(c.copy(parts = now.mapIndexed { i, p -> if (i != stage) p else p.mapIndexed { k, v -> if (k == part) (v + delta).coerceIn(min, MAX_PART) else v } }))
    }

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
        _state.value = s.copy(config = c, totalSec = BreathTimeline.totalSec(c), autoIncrease = false, isRemembered = false, selectedMudra = 0)
        kept = _state.value?.let(::current)
    }

    fun ownVersions(): List<com.pulsehrv.app.mobile.pranayama.OwnVersion> {
        val id = _state.value?.practice?.id ?: return emptyList()
        return store.data.value.ownVersions.filter { it.practiceId == id }
    }

    /** "Save my version": keeps these settings under a name and adds the practice to Favourites. */
    fun saveOwnVersion(name: String) {
        val s = _state.value ?: return
        val set = current(s)
        val v = com.pulsehrv.app.mobile.pranayama.OwnVersion("own_${System.currentTimeMillis()}", name.trim().ifEmpty { "My ${s.practice.name}" }, s.practice.id, set)
        store.update { d -> d.copy(ownVersions = d.ownVersions + v, favourites = d.favourites + s.practice.id) }
        _state.value = s.copy(isFavourite = true)
    }

    fun applyOwnVersion(v: com.pulsehrv.app.mobile.pranayama.OwnVersion) {
        val s = _state.value ?: return
        val d = Difficulty.entries.firstOrNull { it.name == v.settings.difficulty } ?: Difficulty.L2
        update(s.config.copy(baseInhaleSec = v.settings.baseInhaleSec, cycles = v.settings.cycles, difficulty = if (d == Difficulty.L4) Difficulty.L3 else d, stageCycles = v.settings.stageCycles, restSec = v.settings.restSec, parts = v.settings.parts))
        val sel = v.settings.mudraId?.let { id -> s.mudras.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
        _state.value = _state.value?.copy(autoIncrease = v.settings.autoIncrease, selectedMudra = sel ?: s.selectedMudra)
    }

    fun deleteOwnVersion(v: com.pulsehrv.app.mobile.pranayama.OwnVersion) =
        store.update { d -> d.copy(ownVersions = d.ownVersions.filter { it.id != v.id }) }

    fun toggleFavourite() {
        val s = _state.value ?: return
        store.toggleFavourite(s.practice.id)
        _state.value = s.copy(isFavourite = !s.isFavourite)
    }

    fun setAutoIncrease(on: Boolean) {
        val s = _state.value ?: return
        val p = s.practice
        val base = if (on) BreathTimeline.progressedBase(p.defaultBaseInhaleSec, s.completions) else p.defaultBaseInhaleSec
        _state.value = s.copy(autoIncrease = on)
        update(s.config.copy(baseInhaleSec = base, warmUp = on))
    }

    fun selectMudra(i: Int) {
        val s = _state.value ?: return
        _state.value = s.copy(selectedMudra = i)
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
