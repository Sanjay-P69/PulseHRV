package com.pulsehrv.app.mobile.ui.pranayama

import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.PaceFit
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.BreathingNotices
import com.pulsehrv.app.mobile.BreathingSession
import com.pulsehrv.app.mobile.BreathingTune
import com.pulsehrv.app.mobile.LiveHeart
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.TelemetryRepository
import com.pulsehrv.app.mobile.pranayama.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * The live guide. The session itself runs in BreathingService, so it goes on with the screen off; this
 * screen draws it. Back and Pause do the same: pause and ask. The screen stays on until the end.
 */
@Composable
fun PranayamaPacerScreen(config: SessionConfig, mudras: List<Mudra>, startMudra: Int, onClose: () -> Unit, onCheckHrv: () -> Unit, onBack: () -> Unit = onClose) {
    val context = LocalContext.current
    val store = remember { PracticeStore(context) }
    // Five seconds to settle first, unless this practice is already running (coming back to the screen).
    var ready by remember(config) { mutableStateOf(BreathingSession.run.value?.config == config) }
    LaunchedEffect(config, ready) {
        val r = BreathingSession.run.value
        if (ready && (r == null || r.config != config)) {
            BreathingSession.start(context, config)
            store.started(config.practice.id)
        }
    }
    val live by BreathingSession.run.collectAsState()
    var finished by remember { mutableStateOf<PracticeRecord?>(null) }
    var buildNote by remember { mutableStateOf<String?>(null) }
    // The mudra is chosen after Start; the one used last time is kept when coming back to a running practice.
    var picked by rememberSaveable(config.practice.id) { mutableStateOf(if (ready) BreathingSession.mudraId ?: mudras.getOrNull(startMudra.coerceIn(0, max(0, mudras.size - 1)))?.id else null) }
    var pickedYet by rememberSaveable(config.practice.id) { mutableStateOf(ready || mudras.isEmpty()) }
    LaunchedEffect(ready, picked) { if (ready) BreathingSession.mudraId = picked }
    // Closing the nostrils in turn is itself a hand position, so those exercises always show it.
    val mudra = MudraCatalog.shown(picked, config.practice)
    var showAbout by remember { mutableStateOf(false) }

    // Heart rate from the watch: the newest within 10 s, and the first and last of this session for the summary.
    val packet by TelemetryRepository.currentPacket.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val watchBeat by LiveHeart.beat.collectAsState()
    var askHeart by remember { mutableStateOf(config.measureHrv || com.pulsehrv.app.mobile.strap.savedStrap(context) != null) }
    // "Measure HRV" off means no HRV from either instrument; heart rate still shows.
    // Heart rate only, never a reading: breathing on purpose changes HRV, so a reading now would mislead.
    val ended = live?.finished == true
    if (askHeart && !ended) DisposableEffect(Unit) { onDispose { LiveHeart.stop(context) } }
    LaunchedEffect(askHeart, ended, ready) { while (askHeart && !ended && ready) { LiveHeart.ask(context, config.measureHrv); delay(LiveHeart.ASK_EVERY_MS) } }
    // HRV through the practice, a point for each value from the watch.
    val liveHrv by LiveHeart.hrv.collectAsState()
    val watchHrv = liveHrv.takeIf { config.measureHrv }
    // The strap leads while it is worn; the watch carries on if it drops out. Both are kept to compare.
    val strap = com.pulsehrv.app.mobile.strap.rememberStrapNow(askHeart && !ended && ready).let { if (config.measureHrv) it else it.copy(hrv = null) }
    val strapOn = strap.beat != null && now - strap.beat.at < 10_000
    val beat = if (strapOn) strap.beat else watchBeat
    val hrvNow = strap.hrv?.takeIf { strapOn && now - it.at < 10_000 } ?: watchHrv
    val compare = remember { com.pulsehrv.app.mobile.strap.Compare() }
    LaunchedEffect(strap) { if (BreathingSession.run.value?.paused == false) compare.strap(strap) }
    LaunchedEffect(watchBeat, watchHrv) { if (BreathingSession.run.value?.paused == false) compare.watch(watchBeat, watchHrv) }
    val hrvLine = remember { mutableStateListOf<Pair<Int, Int>>() }
    LaunchedEffect(hrvNow) {
        val v = hrvNow ?: return@LaunchedEffect
        val run = BreathingSession.run.value ?: return@LaunchedEffect
        if (!run.paused && !run.finished && run.elapsedSec >= 30 && (hrvLine.isEmpty() || run.elapsedSec - hrvLine.last().first >= 4)) hrvLine += run.elapsedSec.toInt() to v.bpm
    }
    val strapLine = remember { mutableStateListOf<Pair<Int, Int>>() }
    val watchLine = remember { mutableStateListOf<Pair<Int, Int>>() }
    fun add(line: MutableList<Pair<Int, Int>>, v: LiveHeart.Beat?) {
        val run = BreathingSession.run.value ?: return
        if (v != null && !run.paused && !run.finished && run.elapsedSec >= 30 && (line.isEmpty() || run.elapsedSec - line.last().first >= 4)) line += run.elapsedSec.toInt() to v.bpm
    }
    LaunchedEffect(strap.hrv) { add(strapLine, strap.hrv) }
    var sent by remember { mutableLongStateOf(0L) }
    LaunchedEffect(strap.beat) {
        val b = strap.beat ?: return@LaunchedEffect
        if (b.at - sent >= 2_000) { sent = b.at; LiveHeart.strap(context, b.bpm, strap.hrv?.takeIf { b.at - it.at < 10_000 }?.bpm) }
    }
    LaunchedEffect(watchHrv) { add(watchLine, watchHrv) }
    // An old number must not look live: after 20 s without one (or 90 s with none at all) say so.
    val hrvLost = hrvNow?.let { now - it.at > 20_000 } ?: ((live?.elapsedSec ?: 0.0) > 90)
    val heartRate = LiveHeart.fresh(beat, now) ?: packet.heartRate.takeIf { it > 0 && now - packet.timestamp < 10_000 }
    var firstHr by remember { mutableStateOf<Int?>(null) }
    var lastHr by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(heartRate) { heartRate?.let { if (firstHr == null) firstHr = it; lastHr = it } }
    // The heart line for the breathing card: each value from the watch, one every 2 seconds.
    val hrLine = remember { mutableListOf<List<Int>>() }
    LaunchedEffect(beat) {
        val b = beat ?: return@LaunchedEffect
        val run = BreathingSession.run.value ?: return@LaunchedEffect
        if (run.paused || run.finished || run.elapsedSec < 0 || (hrLine.isNotEmpty() && run.elapsedSec - hrLine.last()[0] < 2)) return@LaunchedEffect
        hrLine += listOf(run.elapsedSec.toInt(), b.bpm, if (run.phase?.type == BreathPhaseType.INHALE) 1 else 0)
    }

    // The service ticks 20 times a second; every frame in between is worked out here, so the line moves smoothly.
    val served = live?.elapsedSec ?: -BreathingSession.LEAD_IN_SEC
    var elapsed by remember { mutableDoubleStateOf(served) }
    val paused = live?.paused == true
    LaunchedEffect(served, paused) {
        elapsed = served
        if (paused) return@LaunchedEffect
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { f -> elapsed = served + minOf(0.1, (f - t0) / 1e9) }
    }

    LaunchedEffect(live?.finished) {
        val r = live ?: return@LaunchedEffect
        if (!r.finished || finished != null) return@LaunchedEffect
        if (r.discarded) { BreathingSession.clear(); onClose(); return@LaunchedEffect }
        val t = r.elapsedSec.coerceIn(0.0, r.totalSec)
        val whole = r.elapsedSec >= r.totalSec
        val cycles = if (whole) r.cycles else (r.phase?.let { if (it.type == BreathPhaseType.REST) it.cycle else it.cycle - 1 } ?: 0)
        val start = System.currentTimeMillis() - (t * 1000).toLong()
        val rec = PracticeRecord(config.practice.id, cycles, t.toInt(), config.baseInhaleSec, mudra?.name, start, whole, config.practice.name, firstHr, lastHr.takeIf { firstHr != null },
            hrLine.toList().takeIf { it.size >= 2 },
            r.phases.filter { it.type == BreathPhaseType.INHALE && it.startSec < t }.sumOf { minOf(it.endSec, t) - it.startSec }.toInt(),
            r.phases.filter { it.type == BreathPhaseType.EXHALE && it.startSec < t }.sumOf { minOf(it.endSec, t) - it.startSec }.toInt(),
            hrvLine.map { listOf(it.first, it.second) }.takeIf { it.size >= 2 },
            followPct = if (PaceFit.canScore(r.phases)) PaceFit.fit(hrLine, r.phases)?.followPct else null,
            // Only a whole test can name a best pace: every pace has to have had its turn.
            paces = if (config.practice.id != PranayamaCatalog.PACE_TEST || !whole) null else
                PaceFit.paces(hrLine, r.phases).map { listOf((it.bpm * 10).roundToInt(), (it.fit.swing * 10).roundToInt(), it.fit.followPct) },
            strap = compare.strapAverages(), watch = compare.strapAverages()?.let { compare.watchAverages() })
        // Breaths or sets added in a finished practice become its length next time.
        if (whole && r.added > 0) store.settings(config.practice.id)?.let { saved ->
            val p = config.practice
            val n = if (p.isMultiStage) (r.phases.filter { it.stageName != p.finish?.name && it.type != BreathPhaseType.REST }.maxOfOrNull { it.round } ?: 1) * p.cyclesPerPass else r.cycles
            store.remember(p.id, saved.copy(cycles = n))
        }
        // A full session counts towards the next longer breath; a stopped one changes nothing.
        if (whole && config.canBuildUp && config.build.on) store.settings(config.practice.id)?.let { saved ->
            val secs = config.secondsOf(0)
            val inSec = secs[0]
            val next = config.build.afterSession(secs)
            store.remember(config.practice.id, saved.copy(build = next))
            buildNote = when {
                next.steps > config.build.steps -> "Well done. Next time your in-breath is ${BreathTimeline.fmt(config.copy(build = next).secondsOf(0)[0])} s (today ${BreathTimeline.fmt(inSec)} s)."
                next.atTop(secs) -> "You are at your longest in-breath, ${next.maxInSec} s."
                else -> (BuildUp.EVERY - next.done).let { "Build-up: $it more full ${if (it == 1) "session" else "sessions"} to the next step." }
            }
        }
        if (rec.durationSec >= 10) {
            store.save(rec)
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch { BreathingNotices.writeMindfulness(app, rec) }
        }
        finished = rec
    }

    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    finished?.let { rec ->
        val sessions by MeasurementHistoryRepository.sessions.collectAsState()
        BackHandler { BreathingSession.clear(); onClose() }
        PracticeSummary(rec, mudra, sessions, config.measureHrv, note = buildNote, onSaveBest = { bpm -> store.update { it.copy(bestPaceBpm = bpm) } }, onCheckHrv = { BreathingSession.clear(); onCheckHrv() }, onDone = { BreathingSession.clear(); onClose() })
        return
    }
    if (!ready) {
        if (!pickedYet) {
            BackHandler { onBack() }
            MudraStep(config.practice.name, mudras, onBack = onBack) { m ->
                picked = m?.id; pickedYet = true
                m?.let { store.settings(config.practice.id)?.let { saved -> store.remember(config.practice.id, saved.copy(mudraId = it.id)) } }
            }
        } else {
            val again = { if (mudras.isEmpty()) onBack() else pickedYet = false }
            BackHandler { again() }
            GetReady(config, mudra, onBack = again) { ready = true }
        }
        return
    }
    val run = live ?: return

    val haptics = LocalHapticFeedback.current
    val step = BreathTimeline.indexAt(run.phases, elapsed.coerceAtLeast(0.0))
    LaunchedEffect(step, elapsed >= 0) { if (elapsed >= 0 && !paused) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    fun pause() { if (!paused) BreathingSession.togglePause(context) }
    BackHandler { pause() }
    LivePractice(run, elapsed, mudra, heartRate, askingHeart = askHeart, hrv = if (!config.measureHrv) null else if (strapOn) strapLine else hrvLine, hrvWatch = if (strapOn && config.measureHrv) watchLine else null, hrvLost = hrvLost, go = LiveActions(
        onPause = ::pause, onAddCycle = BreathingSession::addCycle, onMusic = { BreathingSession.toggleMusic(context) }, onVoice = BreathingSession::toggleMute,
        onStage = BreathingSession::goTo, onHeart = { if (!config.measureHrv) askHeart = !askHeart }, onAddSet = BreathingSession::addSet
    ))
    if (paused && !run.finished) PauseSheet(run, BreathingTune.chosen(context).label,
        onResume = { if (BreathingSession.run.value?.paused == true) BreathingSession.togglePause(context) },
        onEnd = { BreathingSession.stop(context) }, onDiscard = { BreathingSession.discard(context) },
        onMusic = { BreathingSession.toggleMusic(context) }, onVoice = BreathingSession::toggleMute,
        onAdd = { repeat(2) { BreathingSession.addCycle() } }, onAbout = { showAbout = true })

    if (showAbout) Info(config.practice.name, (ExerciseInfos.of(config.practice.id)?.let { it.howTo + it.restrictions }) ?: listOf(config.practice.subtitle)) { showAbout = false }
}

@Composable
private fun Info(title: String, lines: List<String>, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose, confirmButton = { TextButton(onClick = onClose) { Text("OK") } }, title = { Text(title) },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { lines.forEach { Text(it) } } }
)
