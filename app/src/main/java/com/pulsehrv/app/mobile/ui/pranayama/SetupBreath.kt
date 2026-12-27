package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.*
import com.pulsehrv.app.mobile.ui.common.*

private val PART = listOf("In", "Hold", "Out", "Hold out")
private fun s(v: Double) = "${BreathTimeline.fmt(v)} s"

/** In, Hold, Out and Hold out of stage [stage], each with - and +. One caution the first time a hold goes over 10 s. */
@Composable
internal fun PartRows(c: SessionConfig, stage: Int, onPart: (Int, Int, Double) -> Unit) {
    val sec = c.secondsOf(stage)
    var warned by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    val name = c.stages.getOrNull(stage)?.name ?: "Slow finish"
    Surface(shape = RoundedCornerShape(22.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            PART.forEachIndexed { k, part ->
                Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(part, color = HealthColors.titleColor, fontSize = TypeScale.title, modifier = Modifier.weight(1f))
                    val ramp = c.ramp
                    if (k == 3 && ramp != null) Text("grows ${BreathTimeline.fmt(ramp.startSec)} to ${s(ramp.stopSec)}", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                    else Stepper(s(sec[k]), { onPart(stage, k, -0.5) }, {
                        if ((k == 1 || k == 3) && sec[k] + 0.5 > 10.0 && !warned) ask = true else onPart(stage, k, 0.5)
                    }, "$name $part", width = 72.dp)
                }
            }
        }
    }
    RatioText(c, stage)
    if (c.practice.id.startsWith("long_out") && sec[2] < sec[0]) Text("The out-breath is now shorter than the in-breath, so this is no longer a long out-breath.", color = HealthColors.moderate, fontSize = TypeScale.caption)
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Holds over 10 seconds") },
        text = { Text("Long holds are for people who already practise them. Skip them with high blood pressure, heart trouble or in pregnancy, and stop if you feel dizzy.") },
        confirmButton = { TextButton(onClick = { warned = true; ask = false }) { Text("I understand") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } })
}

/** The ratio the exercise is taught with, and the user's own beside it once it differs, so a change is never made unknowingly. */
@Composable
private fun RatioText(c: SessionConfig, stage: Int) {
    val normal = Ratio.normal(c.practice, stage); val mine = Ratio.of(c.secondsOf(stage)); val grows = c.ramp != null
    val same = Ratio.same(normal, mine, grows)
    Surface(shape = RoundedCornerShape(22.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RatioLine("Normal ratio", Ratio.text(normal, grows), HealthColors.titleColor)
            if (!same) RatioLine("Yours now", Ratio.text(mine, grows), HealthColors.moderate)
            Text("In : Hold : Out : Hold out" + if (same) "" else ". Yours differs from the normal one.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
    }
}

@Composable
private fun RatioLine(name: String, value: String, colour: androidx.compose.ui.graphics.Color) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(name, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
    Text(value, color = colour, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
}

/** Where Slow down or Build up is missing, the page says why instead of leaving a question. */
@Composable
internal fun WhyNotOffered(c: SessionConfig) {
    val slow = c.noSlowDown; val build = c.noBuildUp
    val lines = if (slow != null && slow == build) listOf("Slow down and Build up over days are not offered here. $slow")
        else listOfNotNull(slow?.let { "Slow down is not offered here. $it" }, build?.let { "Build up over days is not offered here. $it" })
    lines.forEach { Text(it, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = 4.dp)) }
}

/** An exercise with stages: one row per stage, a tap opens its seconds and breaths. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StageRows(s: PranayamaSetupUiState, go: SetupActions) {
    val c = s.config
    val fixed = s.practice.id == PranayamaCatalog.SUDARSHAN_KRIYA
    var open by remember(s.practice.id) { mutableStateOf<Int?>(null) }
    val rows = c.stages + listOfNotNull(c.finish)
    fun title(i: Int) = if (s.practice.finish != null && i == rows.size - 1) "Slow finish, once" else rows[i].name
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, st ->
            val sec = c.secondsOf(i)
            val words = "${st.cycles} breaths · in ${s(sec[0])}, " + (if (sec[1] > 0) "hold ${s(sec[1])}, " else "") + "out ${s(sec[2])}" + (if (sec[3] > 0) ", hold ${s(sec[3])}" else "") + " · ratio ${Ratio.text(Ratio.of(sec))}"
            ListRow(title(i), words, i, rows.size, color = HealthColors.cardBackground, onClick = { open = i })
        }
    }
    val i = open ?: return
    ModalBottomSheet(onDismissRequest = { open = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = HealthColors.background) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title(i), color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.Medium)
            if (fixed) Text("Sudarshan Kriya keeps its seconds as your teacher taught them.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            else PartRows(c, i, go.onPart)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Breaths", color = HealthColors.titleColor, fontSize = TypeScale.title, modifier = Modifier.weight(1f).padding(start = 16.dp))
                Stepper("${rows[i].cycles}", { go.onStage(i, -1) }, { go.onStage(i, 1) }, "breaths", width = 72.dp)
            }
            MainButton("Done", onClick = { open = null })
        }
    }
}

/** The growing pause, the rest at the end, versions saved before, and reset: all on the setup page itself. */
@Composable
internal fun ExtraSettings(s: PranayamaSetupUiState, go: SetupActions, vm: PranayamaSetupViewModel) {
    var versions by remember(s.practice.id) { mutableStateOf(vm.ownVersions()) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        s.config.ramp?.let { RampBlock(it, go.onRamp) }
        if (s.practice.finish != null) {
            SwitchRow("Rest at the end", "5 minutes lying down, with music only", s.config.restSec > 0, 0, 1, onChange = go.onRest)
            Text(PranayamaCatalog.KRIYA_CARE, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
        MyVersionsRow(versions, s.isRemembered, onApply = vm::applyOwnVersion,
            onDelete = { vm.deleteOwnVersion(it); versions = vm.ownVersions() }, onReset = vm::resetToDefault)
    }
}

/** Stress Relief and Growing Pause: the pause after breathing out starts at, grows by, and stops at. */
@Composable
internal fun RampBlock(r: Ramp, onStep: (Int, Double) -> Unit) = Column {
    SectionHead("Pause after breathing out")
    listOf(Triple("Starts at", r.startSec, 0), Triple("Grows by, each breath", r.stepSec, 1), Triple("Stops at", r.stopSec, 2)).forEachIndexed { i, (label, v, k) ->
        ListRow(label, null, i, 3, color = HealthColors.cardBackground, trailing = { Stepper(s(v), { onStep(k, -0.5) }, { onStep(k, 0.5) }, label, width = 56.dp) })
    }
}

/** "Build up over days": the switch, the longest in-breath to reach, and where it stands. */
@Composable
internal fun BuildUpCard(c: SessionConfig, onOn: (Boolean) -> Unit, onMax: (Int) -> Unit) =
    Surface(shape = RoundedCornerShape(22.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column {
            SwitchRow("Build up over days", "After ${BuildUp.EVERY} full sessions, breathe in 0.1 s longer", c.build.on, 0, 1, onChange = onOn)
            if (c.build.on) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Longest in-breath", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                    Stepper("${c.build.maxInSec} s", { onMax(-1) }, { onMax(1) }, "longest in-breath", width = 56.dp)
                }
                val left = BuildUp.EVERY - c.build.done
                Text(if (c.build.atTop(c.secondsOf(0))) "You are at your longest in-breath." else "Now in ${s(c.secondsOf(0)[0])}, out ${s(c.secondsOf(0)[2])}. $left more full ${if (left == 1) "session" else "sessions"} to the next step.",
                    color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                Text("The out-breath never goes past 16 s. Changing the level or seconds starts again. If it makes you strained or dizzy, switch this off.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            }
        }
    }
