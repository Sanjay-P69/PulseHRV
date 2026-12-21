package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.*
import com.pulsehrv.app.mobile.ui.common.*

private val PART = listOf("In", "Hold", "Out", "Hold out")
private fun s(v: Double) = "${BreathTimeline.fmt(v)} s"

/** A practice with sets: each step with its breaths (tap the numbers), then the number of sets. Sudarshan Kriya keeps its seconds. */
@Composable
internal fun SetsBlock(s: PranayamaSetupUiState, go: SetupActions, onSets: (Int) -> Unit) = Column {
    val c = s.config; val p = s.practice
    SectionHead("Each set, ${c.cyclesPerSet} breaths")
    val rows = c.stages + listOfNotNull(c.finish)
    rows.forEachIndexed { i, st ->
        val finish = p.finish != null && i == rows.size - 1
        if (finish) Spacer(Modifier.height(8.dp))
        val sec = c.secondsOf(i)
        val words = when {
            sec.distinct().size == 1 -> "${s(sec[0])} each part"
            sec[1] > 0.0 || sec[3] > 0.0 -> "In ${BreathTimeline.fmt(sec[0])}, hold ${BreathTimeline.fmt(sec[1])}, out ${BreathTimeline.fmt(sec[2])}, hold ${s(sec[3])}"
            else -> "${s(sec[0])} in, ${s(sec[2])} out"
        }
        ListRow(if (finish) "Slow finish, once at the end" else st.name, words, if (finish) 0 else i, if (finish) 1 else rows.size - (if (p.finish != null) 1 else 0), color = HealthColors.cardBackground,
            trailing = { Stepper("${st.cycles}", { go.onStage(i, -1) }, { go.onStage(i, 1) }, st.name, width = 40.dp) })
    }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Sets", color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text("A whole set each time" + if (p.finish != null) "; the slow finish stays once at the end" else "", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
        Stepper("${c.passes}", { onSets(-1) }, { onSets(1) }, "sets", width = 40.dp)
    }
}

/** Stress Relief and Growing Pause: the pause after breathing out starts at, grows by, and stops at. */
@Composable
internal fun RampBlock(r: Ramp, onStep: (Int, Double) -> Unit) = Column(Modifier.padding(top = 8.dp)) {
    SectionHead("Pause after breathing out")
    listOf(Triple("Starts at", r.startSec, 0), Triple("Grows by, each breath", r.stepSec, 1), Triple("Stops at", r.stopSec, 2)).forEachIndexed { i, (label, v, k) ->
        ListRow(label, null, i, 3, color = HealthColors.cardBackground, trailing = { Stepper(s(v), { onStep(k, -0.5) }, { onStep(k, 0.5) }, label, width = 56.dp) })
    }
    val steps = if (r.stepSec > 0) ((r.stopSec - r.startSec) / r.stepSec).toInt() + 1 else 1
    Text("${(0 until minOf(steps, 5)).joinToString(", ") { BreathTimeline.fmt(r.at(it)) }}${if (steps > 5) " … ${BreathTimeline.fmt(r.stopSec)}" else ""} s, then ${s(r.stopSec)} to the end.",
        color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
}

/**
 * Adjust breath, closed by default. Easy, Standard and Deep keep the breath as the exercise is made; Advanced lets each part
 * of each step be set on its own. Sudarshan Kriya has no Advanced: its seconds are fixed.
 */
@Composable
internal fun AdjustBreathBlock(s: PranayamaSetupUiState, vm: PranayamaSetupViewModel) {
    val c = s.config; val p = s.practice
    var open by remember(p.id) { mutableStateOf(c.isAdvanced) }
    var versions by remember(p.id) { mutableStateOf(vm.ownVersions()) }
    val kriya = p.id == PranayamaCatalog.SUDARSHAN_KRIYA
    val first = c.secondsOf(0)
    Column(Modifier.padding(top = 16.dp)) {
        HorizontalDivider(color = HealthColors.divider)
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close" else "Open") { open = !open }.heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (open) AppIcons.down else AppIcons.next, null, tint = HealthColors.subtitleColor, modifier = Modifier.size(20.dp))
            Text("Adjust breath", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(start = 12.dp))
            Text("  (in ${BreathTimeline.fmt(first[0])}, out ${s(first[2])})", color = HealthColors.subtitleColor, fontSize = TypeScale.body, maxLines = 1, modifier = Modifier.weight(1f))
        }
        HorizontalDivider(color = HealthColors.divider)
        if (open) Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val levels = listOf(Difficulty.L1 to "Easy", Difficulty.L2 to "Standard", Difficulty.L3 to "Deep") + if (kriya) emptyList() else listOf(Difficulty.L4 to "Advanced")
            Segments(levels, if (c.isAdvanced) Difficulty.L4 else c.difficulty, onPick = vm::setLevel)
            if (!c.isAdvanced) {
                Text(if (kriya) "Sudarshan Kriya keeps its seconds as your teacher taught them." else "Easy, Standard and Deep keep the breath as this exercise is made.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                if (!kriya) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("In-breath", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                        Text("The other parts follow it", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                    }
                    Stepper(s(c.baseInhaleSec), { vm.stepBase(-0.5) }, { vm.stepBase(0.5) }, "in-breath", width = 56.dp)
                }
                if (!p.isMultiStage) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Breaths", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Stepper("${c.cycles}", { vm.stepCycles(false) }, { vm.stepCycles(true) }, "breaths", width = 56.dp)
                }
            } else AdvancedParts(c, vm)
            SwitchRow("Increase slowly", "Starts each session gently, and adds half a second after every 3 full sessions (${s.completions} done)", s.autoIncrease, 0, 1, onChange = vm::setAutoIncrease)
            MyVersionsRow(versions, s.isRemembered, onApply = vm::applyOwnVersion,
                onDelete = { vm.deleteOwnVersion(it); versions = vm.ownVersions() },
                onSave = { vm.saveOwnVersion(it); versions = vm.ownVersions() }, onReset = vm::resetToDefault)
        }
    }
}

/** Every part of every step on its own, in half seconds. One caution the first time a hold goes over 10 s. */
@Composable
private fun AdvancedParts(c: SessionConfig, vm: PranayamaSetupViewModel) {
    val p = c.practice
    val names = c.stages.map { it.name } + listOfNotNull(c.finish?.let { "Slow finish" })
    var warned by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    names.forEachIndexed { i, name ->
        val sec = c.secondsOf(i)
        Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                if (p.isMultiStage) Text(name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                PART.forEachIndexed { k, part ->
                    if (k == 3 && c.ramp != null) return@forEachIndexed // the growing pause has its own steps
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(part, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f).padding(start = 4.dp))
                        Stepper(s(sec[k]), { vm.stepPart(i, k, -0.5) }, {
                            if ((k == 1 || k == 3) && sec[k] + 0.5 > 10.0 && !warned) ask = true else vm.stepPart(i, k, 0.5)
                        }, "$name $part", width = 56.dp)
                    }
                }
            }
        }
    }
    if (p.id.startsWith("long_out") && c.secondsOf(0).let { it[2] < it[0] }) Text("The out-breath is now shorter than the in-breath, so this is no longer a long out-breath.", color = HealthColors.moderate, fontSize = TypeScale.caption)
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Holds over 10 seconds") },
        text = { Text("Long holds are for people who already practise them. Skip them with high blood pressure, heart trouble or in pregnancy, and stop if you feel dizzy.") },
        confirmButton = { TextButton(onClick = { warned = true; ask = false }) { Text("I understand") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } })
}
