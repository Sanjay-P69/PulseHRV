package com.pulsehrv.app.mobile.ui.pranayama

import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.BreathingRun
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.*
import com.pulsehrv.app.mobile.ui.common.*
import kotlin.math.ceil

private val tabular = TextStyle(fontFeatureSettings = "tnum")
internal fun clock(sec: Double): String = sec.coerceAtLeast(0.0).toInt().let { "%d:%02d".format(it / 60, it % 60) }

internal class LiveActions(
    val onPause: () -> Unit = {}, val onAddCycle: () -> Unit = {}, val onMusic: () -> Unit = {}, val onVoice: () -> Unit = {},
    val onStage: (Double) -> Unit = {}, val onHeart: () -> Unit = {}, val onAddSet: () -> Unit = {}
)

/**
 * The live practice. In the middle: the word and its seconds, still. Below: the breath line with the moving cue (nose, lips,
 * open mouth, a ring for a hold, and the sound). Then the time done riding a line, the time left right under it, a tip that
 * fills as you breathe out, and one row of buttons: music, voice, a large Pause, and + 1 breath (or + 1 set).
 */
@Composable
internal fun LivePractice(run: BreathingRun, elapsed: Double, mudra: Mudra?, heartRate: Int?, go: LiveActions, askingHeart: Boolean = false, hrv: List<Pair<Int, Int>>? = null, hrvLost: Boolean = false, startBig: Boolean = false, hrvWatch: List<Pair<Int, Int>>? = null) {
    // The hand position large over the breath line; a tap makes it small again (owner, 26 Dec 2026).
    var big by remember { mutableStateOf(startBig) }
    val phases = run.phases
    val phase = phases.getOrNull(BreathTimeline.indexAt(phases, elapsed.coerceAtLeast(0.0)))
    val p = run.config.practice
    val resting = phase?.type == BreathPhaseType.REST
    val sets = p.isMultiStage
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar(p.name, go.onPause, strong = true) {
            Text(when {
                phase == null || resting -> "Rest"
                p.finish != null && phase.stageName == p.finish.name -> "Finish"
                sets -> "Set ${phase.round} of ${phases.filter { it.stageName != p.finish?.name && it.type != BreathPhaseType.REST }.maxOfOrNull { it.round } ?: 1}"
                else -> "${phase.cycle} / ${run.cycles}"
            }, color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.padding(end = 8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            // The chosen hand position stays in view, small and slowly turning; a tap shows it large, with how to hold it.
            if (mudra != null) Column(Modifier.padding(end = 10.dp).widthIn(max = 128.dp).then(if (big) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier).clickable(enabled = !big, onClickLabel = "Show ${mudra.name} large", role = Role.Button) { big = true },
                horizontalAlignment = Alignment.CenterHorizontally) {
                MudraPicture(mudra, Modifier.size(76.dp), turn = true)
                Text(mudra.name, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 20.sp, textAlign = TextAlign.Center, maxLines = 2)
            }
            Text(if (sets && phase != null && !resting) "${phase.stageName}, breath ${phase.breath} of ${phase.stageBreaths}" else "", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.weight(1f))
            HeartChip(heartRate, askingHeart, go.onHeart)
        }
        if (p.finish != null && phase != null && !resting) StageTabs(p, phases, phase, go.onStage)
        val cue = phase?.let(::cueOf)
        val restarting = run.restartIn > 0 && !run.paused
        val word = when { elapsed < 0 -> "Get ready"; run.paused -> "Paused"; restarting -> "Get ready"; resting -> "Rest"; else -> cue?.word ?: "" }
        val left = if (elapsed < 0) ceil(-elapsed).toInt() else if (restarting) ceil(run.restartIn).toInt() else phase?.let { ceil(it.endSec - elapsed - 1e-6).toInt().coerceAtLeast(1) } ?: 0
        Text(word, color = HealthColors.teal, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        Text(if (resting) clock(phase!!.endSec - elapsed) else "$left", color = HealthColors.titleColor, fontSize = 64.sp, lineHeight = 66.sp, fontWeight = FontWeight.SemiBold, style = tabular,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        val longHolds = remember(phases) { phases.any(BreathTimeline::isLongHold) }
        val longHoldNow = phase != null && elapsed >= 0 && !run.paused && !restarting && BreathTimeline.isLongHold(phase)
        Box(Modifier.weight(1f)) {
            // Under the large hand nothing here is read out, and the caution is given once, below it.
            Column(Modifier.fillMaxSize().then(if (big && mudra != null) Modifier.clearAndSetSemantics { } else Modifier)) {
                if (resting) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("Lie down, close your eyes and breathe normally.", color = HealthColors.titleColor, fontSize = TypeScale.section, lineHeight = 28.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
                } else BreathWave(phases, elapsed, run.paused, Modifier.weight(1f).heightIn(min = if (hrv != null) 110.dp else 160.dp), showWord = false)
                DoneLine(elapsed.coerceAtLeast(0.0), run.totalSec)
                val tip = remember(p.id) { SessionCues.tips(p) }
                val outFill = if (phase?.type == BreathPhaseType.EXHALE) ((elapsed - phase.startSec) / phase.durationSec).toFloat().coerceIn(0f, 1f) else if (phase?.type == BreathPhaseType.HOLD_OUT) 1f else 0f
                // While HRV is measured its curve takes the tip's place.
                // A long hold puts the caution in this place; what was there stays laid out, so the screen does not jump.
                Box {
                    Box(Modifier.alpha(if (longHoldNow) 0f else 1f)) {
                        if (hrv != null) HrvCurve(hrv, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), height = 48, lost = hrvLost, watch = hrvWatch)
                        else if (!resting) TipCard(SessionCues.tipAt(tip, phase?.cycle ?: 1) ?: "", outFill)
                    }
                    if (longHoldNow && !(big && mudra != null)) HoldWarning()
                }
            }
            if (big && mudra != null) Column(Modifier.fillMaxSize().background(HealthColors.background)) {
                BigMudra(mudra, Modifier.weight(1f)) { big = false }
                // The caution has its own place, kept free where holds are long, so it hides nothing and nothing jumps.
                if (longHolds) Box(if (longHoldNow) Modifier else Modifier.alpha(0f).clearAndSetSemantics { }) { HoldWarning() }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleSquare(AppIcons.note, "Music", run.music, go.onMusic)
            ToggleSquare(AppIcons.voice, "Voice", !run.muted, go.onVoice)
            Button(onClick = go.onPause, modifier = Modifier.weight(1.3f).height(84.dp), shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) { Icon(AppIcons.pause, "Pause", Modifier.size(36.dp)) }
            // The best-pace test has fixed timings.
            if (run.config.practice.id != PranayamaCatalog.PACE_TEST) FilledTonalButton(onClick = if (sets) go.onAddSet else go.onAddCycle, enabled = !resting, modifier = Modifier.weight(1.2f).heightIn(min = 56.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = HealthColors.tile, contentColor = HealthColors.onTile), contentPadding = PaddingValues(horizontal = 6.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(AppIcons.plus, null, Modifier.size(20.dp)); Text(if (sets) "1 set" else "1 breath", fontSize = TypeScale.body, maxLines = 1)
                }
            }
        }
    }
}

/** Over everything between the seconds and the buttons, so the hand is as large as the phone allows, with how to hold it. */
@Composable
private fun BigMudra(mudra: Mudra, modifier: Modifier, onSmall: () -> Unit) {
    // The lines about sitting and breathing are the same for all; here only the fingers matter.
    val how = (MudraInfos.of(mudra.id)?.howTo ?: mudra.steps).filterNot { it in MudraInfos.GENERAL }
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(28.dp)).background(HealthColors.cardBackground)
        .clickable(onClickLabel = "Make it small again", role = Role.Button, onClick = onSmall).padding(horizontal = 16.dp, vertical = 12.dp)) {
        // The hand keeps at least 200 dp (or 60% of a short screen); longer words scroll.
        val words = maxHeight - minOf(200.dp, maxHeight * 0.6f)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MudraPicture(mudra, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true), turn = true) }
            Column(Modifier.heightIn(max = words).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(mudra.name, color = HealthColors.titleColor, fontSize = TypeScale.title, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                how.forEach { Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp)) }
                Text("Tap to make it small", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** The time done in a small label that rides a thin line, and the time left right under its end. */
@Composable
private fun DoneLine(done: Double, total: Double) = Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
    val f = if (total > 0) (done / total).toFloat().coerceIn(0f, 1f) else 0f
    BoxWithConstraints(Modifier.fillMaxWidth().height(34.dp)) {
        val w = 64.dp
        Box(Modifier.offset(x = ((maxWidth - w) * f)).width(w).height(30.dp).clip(CircleShape).background(HealthColors.measure), contentAlignment = Alignment.Center) {
            Text(clock(done), color = HealthColors.onMeasure, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, style = tabular)
        }
    }
    LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp), color = HealthColors.teal, trackColor = HealthColors.track, drawStopIndicator = {})
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) {
        Text(clock(total - done), color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold, style = tabular)
        Text(" left", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    }
}

/** Shown for as long as a long hold lasts. It pulses slowly (under once a second), so it is noticed without alarming. */
@Composable
private fun HoldWarning() {
    val pulse = rememberInfiniteTransition(label = "hold").animateFloat(0.05f, 0.4f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "warn")
    val red = HealthColors.danger; val card = HealthColors.cardBackground
    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).drawBehind { drawRect(card); drawRect(red, alpha = pulse.value) }
        .border(2.dp, red, RoundedCornerShape(24.dp)).heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.CenterStart) {
        Text("Breathless? Breathe now. You can stop and change the timing.", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
    }
}

/** One short tip; its background fills from the left while you breathe out. */
@Composable
private fun TipCard(text: String, fill: Float) {
    val fillColor = HealthColors.tile
    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(HealthColors.cardBackground)
        .drawBehind { drawRect(fillColor, size = size.copy(width = size.width * fill)) }.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.calm, null, tint = HealthColors.teal, modifier = Modifier.size(28.dp))
            Text(text, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp))
        }
    }
}

/** Heart rate from the watch with a heart that beats at that pace; "Heart rate" asks the watch for it. */
@Composable
private fun HeartChip(bpm: Int?, asking: Boolean, onClick: () -> Unit) {
    val beat = if (bpm != null) {
        val t = rememberInfiniteTransition(label = "beat")
        t.animateFloat(1f, 1.18f, infiniteRepeatable(tween((60_000 / bpm.coerceIn(30, 200)) / 2), RepeatMode.Reverse), label = "k").value
    } else 1f
    Surface(onClick = onClick, shape = CircleShape, color = HealthColors.cardBackground, modifier = Modifier.heightIn(min = 48.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.heart, null, tint = HealthColors.strained, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = beat; scaleY = beat })
            Text(when { bpm != null -> " $bpm"; asking -> " …"; else -> " Heart rate" }, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, style = tabular)
            if (bpm != null) Text(" bpm", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
    }
}

@Composable
private fun RowScope.ToggleSquare(icon: ImageVector, what: String, on: Boolean, onClick: () -> Unit) = Surface(
    onClick = onClick, shape = RoundedCornerShape(16.dp), color = if (on) HealthColors.tile else HealthColors.cardBackground, contentColor = if (on) HealthColors.onTile else HealthColors.subtitleColor,
    modifier = Modifier.weight(0.7f).height(56.dp).semantics { role = Role.Switch; toggleableState = ToggleableState(on); contentDescription = "$what ${if (on) "on" else "off"}" }
) { Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp)) } }

/** Slow, Medium, Fast of the present round; a tap goes to that part. */
@Composable
private fun StageTabs(p: PranayamaPractice, phases: List<BreathPhase>, now: BreathPhase, onStage: (Double) -> Unit) {
    val finish = now.stageName == p.finish?.name
    val round = if (finish) phases.filter { it.stageName == p.stages[0].name }.maxOf { it.round } else now.round
    Segments(p.stages.map { it.name to it.name }, if (finish) p.stages[0].name else now.stageName, Modifier.padding(horizontal = 16.dp)) { name ->
        phases.firstOrNull { it.stageName == name && it.round == round }?.let { onStage(it.startSec) }
    }
}

@Composable
private fun SoundChip(label: String, icon: ImageVector, on: Boolean, onClick: () -> Unit) = Surface(
    onClick = onClick, shape = CircleShape, color = if (on) HealthColors.teal else HealthColors.background, contentColor = if (on) HealthColors.onAccent else HealthColors.titleColor,
    border = BorderStroke(1.5.dp, if (on) HealthColors.teal else HealthColors.subtitleColor),
    modifier = Modifier.semantics { role = Role.Switch; toggleableState = ToggleableState(on) }
) {
    Row(Modifier.heightIn(min = 48.dp).padding(start = 14.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp)); Text("$label ${if (on) "on" else "off"}", fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
internal fun BigQuiet(text: String, sub: String?, icon: ImageVector, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 64.dp), contentPadding = PaddingValues(horizontal = 8.dp),
    colors = ButtonDefaults.buttonColors(containerColor = HealthColors.tile, contentColor = HealthColors.titleColor)
) {
    Icon(icon, null, Modifier.size(22.dp)); Spacer(Modifier.width(8.dp))
    Column { Text(text, fontSize = TypeScale.title, fontWeight = FontWeight.Medium); sub?.let { Text(it, fontSize = TypeScale.caption) } }
}

/** Paused: go on, end and keep it, or throw it away (asked once more). Nothing is lost by tapping Back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PauseSheet(run: BreathingRun, tune: String, onResume: () -> Unit, onEnd: () -> Unit, onDiscard: () -> Unit, onMusic: () -> Unit, onVoice: () -> Unit, onAdd: () -> Unit, onAbout: () -> Unit) {
    val hv = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(Unit) { Haptics.soft(hv); onDispose { Haptics.soft(hv) } }
    ModalBottomSheet(onDismissRequest = onResume, containerColor = HealthColors.background, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        PauseChoices(run, tune, onResume, onEnd, onDiscard, onMusic, onVoice, onAdd, onAbout)
    }
}

@Composable
internal fun PauseChoices(run: BreathingRun, tune: String, onResume: () -> Unit, onEnd: () -> Unit, onDiscard: () -> Unit, onMusic: () -> Unit, onVoice: () -> Unit, onAdd: () -> Unit, onAbout: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    val done = clock(run.elapsedSec)
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text("Paused", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium)
            Text("$done done of ${clock(run.totalSec)} · breath ${run.phase?.cycle ?: 1} of ${run.cycles}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular)
        }
        MainButton("Resume", icon = AppIcons.play, onClick = onResume)
        BigQuiet("End and save", null, AppIcons.check, Modifier.fillMaxWidth(), onClick = onEnd)
        Column(Modifier.padding(top = 4.dp)) {
            SwitchRow("Music: $tune", null, run.music, 0, 2) { onMusic() }
            SwitchRow("Voice: Inhale, Hold in, Exhale, Hold out", null, !run.muted, 1, 2) { onVoice() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (run.config.practice.id != PranayamaCatalog.PACE_TEST) OutlinedButton(onClick = onAdd, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) { Text("Add 2 cycles", fontSize = TypeScale.body) }
            OutlinedButton(onClick = onAbout, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) { Text("About this practice", fontSize = TypeScale.body, textAlign = TextAlign.Center) }
        }
        TextButton(onClick = { sure = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Discard this session", color = HealthColors.danger, fontSize = TypeScale.body) }
    }
    if (sure) AlertDialog(onDismissRequest = { sure = false }, title = { Text("Discard this session?") },
        text = { Text("The $done you have done will not be saved.", fontSize = TypeScale.body) },
        confirmButton = { TextButton(onClick = onDiscard) { Text("Discard", color = HealthColors.danger) } },
        dismissButton = { TextButton(onClick = { sure = false }) { Text("Cancel") } })
}
