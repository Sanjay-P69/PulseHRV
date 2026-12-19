package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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
    val onStage: (Double) -> Unit = {}, val onHeart: () -> Unit = {}, val onMudra: () -> Unit = {}
)

/** The live practice: count, breath line with its cue, the hand, and only four buttons. Draws what it is given. */
@Composable
internal fun LivePractice(run: BreathingRun, elapsed: Double, mudra: Mudra?, heartRate: Int?, go: LiveActions, askingHeart: Boolean = false) {
    val phases = run.phases
    val phase = phases.getOrNull(BreathTimeline.indexAt(phases, elapsed.coerceAtLeast(0.0)))
    val p = run.config.practice
    val resting = phase?.type == BreathPhaseType.REST
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar(p.name, go.onPause, strong = true) {
            Text(when {
                phase == null || resting -> "Rest"
                p.finish != null -> if (phase.stageName == p.finish.name) "Finish" else "Round ${phase.round} of ${run.config.passes}"
                else -> "${phase.cycle} / ${run.cycles}"
            }, color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.padding(end = 8.dp))
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val roomy = maxHeight > 520.dp; val tall = maxHeight > 440.dp
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (p.finish != null && phase != null && !resting) StageTabs(p, phases, phase, go.onStage)
                if (p.isMultiStage && phase != null && !resting) Text("${phase.stageName} · breath ${phase.breath} of ${phase.stageBreaths}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.padding(top = 6.dp))
                val left = if (elapsed < 0) ceil(-elapsed).toInt() else phase?.let { ceil(it.endSec - elapsed - 1e-6).toInt().coerceAtLeast(1) } ?: 0
                val count = if (p.isMultiStage || !roomy) TypeScale.hero else TypeScale.count
                Text(if (resting) clock(phase!!.endSec - elapsed) else "$left", color = HealthColors.teal, fontSize = count, lineHeight = count, fontWeight = FontWeight.SemiBold, style = tabular, modifier = Modifier.padding(top = 4.dp))
                if (resting) Box(Modifier.weight(0.5f), contentAlignment = Alignment.Center) {
                    Text("Lie down, close your eyes and breathe normally.", color = HealthColors.titleColor, fontSize = TypeScale.section, lineHeight = 28.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
                } else BreathWave(phases, elapsed, run.paused, Modifier.weight(0.46f).heightIn(min = 150.dp))
                val lift = heightAt(phases, elapsed).toFloat()
                if (mudra != null) {
                    // The card rises a little with the breath.
                    MudraPicture(mudra, Modifier.padding(top = 10.dp).weight(0.42f, fill = false).aspectRatio(1f)
                        .graphicsLayer { translationY = -6.dp.toPx() * lift; val k = 0.97f + 0.03f * lift; scaleX = k; scaleY = k }, ring = true, lift = lift)
                    Text(mudra.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp).clickable(onClickLabel = "How to hold it", role = Role.Button, onClick = go.onMudra))
                    if (roomy) Text(mudra.shortHow, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp))
                }
                if (!resting && tall) Text(SessionCues.tipAt(remember(p.id) { SessionCues.tips(p) }, phase?.cycle ?: 1) ?: "", color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp))
                Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${clock(run.totalSec - elapsed.coerceAtLeast(0.0))} left · ", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular)
                    val words = when { heartRate != null -> "heart rate $heartRate"; askingHeart -> "finding heart rate…"; else -> "show heart rate" }
                    Text(words, color = if (heartRate != null || askingHeart) HealthColors.subtitleColor else HealthColors.teal, fontSize = TypeScale.body, style = tabular,
                        modifier = Modifier.clickable(role = Role.Button, onClickLabel = if (askingHeart) "Stop the heart rate" else null, onClick = go.onHeart).padding(vertical = 6.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            SoundChip("Music", AppIcons.note, run.music, go.onMusic)
            SoundChip("Voice", AppIcons.voice, !run.muted, go.onVoice)
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigQuiet("Pause", null, AppIcons.pause, Modifier.weight(1f), onClick = go.onPause)
            BigQuiet("Add cycle", run.added.takeIf { it > 0 }?.let { "$it added" }, AppIcons.plus, Modifier.weight(1f), enabled = !resting, onClick = go.onAddCycle)
        }
    }
}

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
            OutlinedButton(onClick = onAdd, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) { Text("Add 2 cycles", fontSize = TypeScale.body) }
            OutlinedButton(onClick = onAbout, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) { Text("About this practice", fontSize = TypeScale.body, textAlign = TextAlign.Center) }
        }
        TextButton(onClick = { sure = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Discard this session", color = HealthColors.danger, fontSize = TypeScale.body) }
    }
    if (sure) AlertDialog(onDismissRequest = { sure = false }, title = { Text("Discard this session?") },
        text = { Text("The $done you have done will not be saved.", fontSize = TypeScale.body) },
        confirmButton = { TextButton(onClick = onDiscard) { Text("Discard", color = HealthColors.danger) } },
        dismissButton = { TextButton(onClick = { sure = false }) { Text("Cancel") } })
}
