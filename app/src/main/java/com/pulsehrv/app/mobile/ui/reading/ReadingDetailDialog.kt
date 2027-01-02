package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.data.AppReadingsRepository
import com.pulsehrv.app.mobile.insights.ReadingScores
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.main.BackToToday
import com.pulsehrv.app.mobile.ui.today.NormalStrip
import com.pulsehrv.app.mobile.insights.PracticeReadings
import com.pulsehrv.app.mobile.ui.today.stateColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** One reading in full, over the whole screen. The same page opens from Today and from History; [backTo] names the way back. */
@Composable
fun ReadingDetailDialog(
    s: MeasurementSession, baseline: ReadingInsights.Baseline, backTo: String,
    onViewPdf: () -> Unit, onDownloadPdf: () -> Unit, onDelete: () -> Unit, onClose: () -> Unit,
    /** Taken during a breathing practice: its numbers are shown without a verdict. */
    duringBreathing: Boolean = false
) {
    // The page owns its ViewModel: closing it drops an unsaved recalculation, and the next open reads the beats afresh.
    val context = LocalContext.current
    val owner = remember(s.id) { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    val vm: ReadingDetailViewModel = viewModel(viewModelStoreOwner = owner, factory = ReadingDetailViewModel.factory(s, AppReadingsRepository(context)))
    val state by vm.state.collectAsState()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        com.pulsehrv.app.mobile.MatchBars()
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
            ReadingPage(s, baseline, state, backTo, onClose, onViewPdf, onDownloadPdf, vm::previewRecalc, onDelete, vm::setTags, duringBreathing = duringBreathing)
        }
    }
    state.preview?.let { p -> RecalculatedDialog(s, p, onSave = vm::saveRecalc, onCancel = vm::cancelRecalc) }
}

private enum class Part { RECOVERY, STRESS, BALANCE, ADVANCED }

@Composable
internal fun ReadingPage(
    s: MeasurementSession, b: ReadingInsights.Baseline, ui: ReadingDetailUiState, backTo: String, onClose: () -> Unit = {}, onViewPdf: () -> Unit = {}, onDownloadPdf: () -> Unit = {},
    onRecalculate: () -> Unit = {}, onDelete: () -> Unit = {}, onTags: (Set<String>) -> Unit = {}, startMenu: Boolean = false, startAdvanced: Boolean = false,
    duringBreathing: Boolean = false
) {
    val state = ReadingInsights.state(s, b)
    val ref = b.referenceFor(s)
    // No verdict for a weak signal, or for a reading taken while breathing slowly.
    val plain = s.isLowQuality || duringBreathing
    var menu by remember { mutableStateOf(startMenu) }
    var open by remember(s.id) { mutableStateOf(if (startAdvanced) Part.ADVANCED else null) }
    var tagging by remember { mutableStateOf(false) }
    fun toggle(p: Part) { open = if (open == p) null else p }
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 112.dp)) {
            Row(Modifier.padding(start = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(heading(s), color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) { Icon(AppIcons.more, "More", tint = HealthColors.titleColor) }
                    DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = HealthColors.innerSurface, shape = RoundedCornerShape(20.dp)) {
                        fun act(f: () -> Unit): () -> Unit = { menu = false; f() }
                        MenuItem("View PDF", AppIcons.pdf, onClick = act(onViewPdf))
                        MenuItem("Download PDF", AppIcons.download, onClick = act(onDownloadPdf))
                        MenuItem("Recalculate", AppIcons.redo, enabled = ui.beats is BeatsState.Loaded, onClick = act(onRecalculate))
                        MenuItem("Delete reading", AppIcons.bin, HealthColors.danger, onClick = act(onDelete))
                    }
                }
            }
            com.pulsehrv.app.mobile.ui.common.SourceStamp(s, Modifier.padding(start = 4.dp, bottom = 4.dp))
            Text(if (s.isLowQuality) "Not clear" else if (duringBreathing) "During breathing" else state.title, color = if (plain) HealthColors.subtitleColor else stateColor(state), fontSize = TypeScale.display, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
            Text(if (s.isLowQuality) ReadingInsights.quality(s).explain else if (duringBreathing) PracticeReadings.NO_VERDICT else ReadingInsights.sentence(s, b), color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp))
            com.pulsehrv.app.mobile.ui.common.rememberReadingNote()(s)?.let { Text(it.full, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp)) }
            TagContext.sentence(s.tagList, state)?.takeIf { !plain }?.let { Text(it, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp)) }
            Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Row {
                        Text("${s.rmssdStandard.roundToInt()}", color = HealthColors.titleColor, fontSize = TypeScale.hero, fontWeight = FontWeight.Medium, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.alignByBaseline())
                        Text(" ms HRV (RMSSD)", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.alignByBaseline())
                    }
                    if (!duringBreathing) NormalStrip(s.rmssdStandard, ref.range, if (s.isLowQuality) HealthColors.subtitleColor else stateColor(state), HealthColors.cardBackground, Modifier.fillMaxWidth().padding(top = 8.dp))
                    if (!duringBreathing) Text("Shaded: ${ref.name}, ${ref.range.low.roundToInt()}–${ref.range.high.roundToInt()}\u00A0ms", color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 21.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            com.pulsehrv.app.mobile.ui.common.rememberWatchBeside()[s.id]?.let { BothDevices(s, it) }
            // Too few clean beats for a verdict: no word for recovery, stress or balance either. The raw numbers stay under Advanced.
            if (!plain) {
            val place = ref.range.place(s.rmssdStandard)
            PartRow("Recovery", "How rested your nervous system is", when (place) { PersonalNormal.Place.ABOVE -> "Above normal"; PersonalNormal.Place.BELOW -> "Below normal"; else -> "Normal" },
                if (place == PersonalNormal.Place.BELOW) HealthColors.moderate else HealthColors.optimal, 0, open == Part.RECOVERY, { toggle(Part.RECOVERY) }) { Notes(s, b, "Recovery", "Variability", "Rhythm") }
            PartRow("Stress", "How hard your body is working", "${when { s.stressBaevsky >= ReadingInsights.HIGH_STRESS -> "High"; s.stressBaevsky >= 45 -> "Raised"; else -> "Low" }} · ${s.stressBaevsky}%",
                if (s.stressBaevsky >= 45) HealthColors.moderate else HealthColors.titleColor, 1, open == Part.STRESS, { toggle(Part.STRESS) }) { Notes(s, b, "Stress", "Heart rate") }
            val rest = ReadingScores.restSharePct(s.rmssdStandard, s.heartRateAvg.toFloat(), s.baevskySi, b.rmssd, b.hr, b.si)
            PartRow("Balance", "Rest side vs alert side", rest?.let { "${if (it >= 60) "Rest" else if (it <= 40) "Alert" else "Even"} · $it%" } ?: "–", HealthColors.titleColor, 2, open == Part.BALANCE, { toggle(Part.BALANCE) }) {
                rest?.let { Text("$it% rest, ${100 - it}% alert. ${ReadingScores.balanceSentence(it)}", color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp) }
                Notes(s, b, "Balance", "Breathing")
            }
            }
            val q = ReadingInsights.quality(s)
            Text("Heart rate ${s.heartRateAvg}\u00A0bpm${if (s.isLowQuality) "" else ", Energy ${s.energyWelltory}"}. " + if (s.validIbiCount > 0) "${s.validIbiCount} clean beats, ${signal(q.label)}." else "Signal not known for this older reading.",
                color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp))
            TagRow(ui.tags) { tagging = true }
            ListRow("Advanced: HRV Lab", null, 0, 1, onClick = { toggle(Part.ADVANCED) }, arrow = if (open == Part.ADVANCED) AppIcons.up else AppIcons.next,
                below = if (open != Part.ADVANCED) null else ({ Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Advanced(s, b, ui) } }))
            Text("Wellness guidance, not a medical device. See a doctor about symptoms.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
        }
        BackToToday(onClose, text = backTo)
    }
    if (tagging) AlertDialog(onDismissRequest = { tagging = false }, title = { Text("Tags") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TagPicker(ui.tags, onTags) } },
        confirmButton = { TextButton(onClick = { tagging = false }) { Text("Done") } })
}

/** The strap reading and the watch reading of the same moment, side by side. */
@Composable
private fun BothDevices(s: MeasurementSession, w: MeasurementSession) = Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable
        fun line(what: String, strap: String, watch: String, quiet: Boolean = false) = Row(Modifier.clearAndSetSemantics { contentDescription = "$what: strap $strap, watch $watch" }) {
            val color = if (quiet) HealthColors.subtitleColor else HealthColors.titleColor
            Text(what, color = color, fontSize = TypeScale.body, modifier = Modifier.weight(1.4f))
            Text(strap, color = color, fontSize = TypeScale.body, fontWeight = if (quiet) FontWeight.Normal else FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
            Text(watch, color = HealthColors.subtitleColor, fontSize = TypeScale.body, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
        }
        line("Same moment", "Strap", "Watch", quiet = true)
        line("HRV", "${s.rmssdStandard.roundToInt()} ms", "${w.rmssdStandard.roundToInt()} ms")
        line("Heart rate", "${s.heartRateAvg} bpm", "${w.heartRateAvg} bpm")
    }
}

/** "Morning reading, 7:00 AM", with the date when it isn't today's. */
private fun heading(s: MeasurementSession): String {
    val today = ReadingTrends.dayStart(s.timestamp) == ReadingTrends.dayStart(System.currentTimeMillis())
    val kind = when (s.getTriggerLabel()) { "Morning" -> "Morning reading"; "Manual", com.pulsehrv.app.mobile.strap.StrapPairs.SOURCE -> "Reading"; "Phone camera" -> "Phone camera reading"; "Exercise", "Cool-down" -> s.getTriggerLabel(); else -> "Automatic reading" }
    return "$kind, " + SimpleDateFormat(if (today) "h:mm a" else "EEE d MMM, h:mm a", Locale.getDefault()).format(Date(s.timestamp))
}

private fun signal(label: String) = when (label) { "High", "Good" -> "good signal"; "Fair" -> "fair signal"; else -> "poor signal" }

@Composable
private fun MenuItem(text: String, icon: ImageVector, color: Color = HealthColors.titleColor, enabled: Boolean = true, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(text, fontSize = TypeScale.body, color = if (enabled) color else HealthColors.subtitleColor.copy(alpha = 0.6f)) }, enabled = enabled, onClick = onClick,
    leadingIcon = { Icon(icon, null, tint = if (enabled) color else HealthColors.subtitleColor.copy(alpha = 0.6f)) }, modifier = Modifier.heightIn(min = 56.dp).widthIn(min = 220.dp))

@Composable
private fun PartRow(title: String, what: String, value: String, color: Color, i: Int, open: Boolean, onClick: () -> Unit, notes: @Composable ColumnScope.() -> Unit) =
    ListRow(title, what, i, 3, onClick = onClick, value = value, valueColor = color, arrow = if (open) AppIcons.up else AppIcons.next,
        below = if (!open) null else ({ Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = notes) }))

/** The plain explanations of the measures behind a row. */
@Composable
private fun Notes(s: MeasurementSession, b: ReadingInsights.Baseline, vararg names: String) {
    val all = remember(s, b) { ReadingInsights.parameterNotes(s, b) }
    names.mapNotNull { n -> all.firstOrNull { it.name.startsWith(n) } }.forEach { p ->
        Column {
            Row { Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); Text(p.value, color = HealthColors.titleColor, fontSize = TypeScale.body) }
            Text(p.whatItIs + " " + p.objective, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp)
            Text("If it is off: " + p.ifOff, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagRow(tags: Set<String>, onAdd: () -> Unit) = FlowRow(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    tags.forEach { t ->
        Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.background, border = BorderStroke(1.dp, HealthColors.subtitleColor), modifier = Modifier.heightIn(min = 48.dp)) {
            Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text(t.replaceFirstChar { it.uppercase() }, color = HealthColors.titleColor, fontSize = TypeScale.body) }
        }
    }
    Surface(onClick = onAdd, shape = RoundedCornerShape(12.dp), color = HealthColors.innerSurface, modifier = Modifier.heightIn(min = 48.dp)) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text(if (tags.isEmpty()) "+ Add tag" else "Change tags", color = HealthColors.titleColor, fontSize = TypeScale.body) }
    }
}

/** For those who want to look inside: every measure, the beats, and the methods side by side. */
@Composable
private fun Advanced(s: MeasurementSession, b: ReadingInsights.Baseline, ui: ReadingDetailUiState) {
    AdvancedMeasures(s, b)
    BeatDetailSection(ui.beats)
    if (ui.comparison.isNotEmpty() && s.beatSource != "STRAP") MethodComparison(ui.comparison, s.beatSource)
}

@Composable
private fun RecalculatedDialog(old: MeasurementSession, new: MeasurementSession, onSave: () -> Unit, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel, title = { Text("Recalculated") },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("With the beat filter now chosen in Settings:")
            listOf(Triple("HRV (RMSSD)", old.rmssdStandard.roundToInt(), new.rmssdStandard.roundToInt()) to " ms", Triple("SDNN", old.sdnnStandard.roundToInt(), new.sdnnStandard.roundToInt()) to " ms",
                Triple("pNN50", old.pnn50Standard.roundToInt(), new.pnn50Standard.roundToInt()) to "%", Triple("Energy", old.energyWelltory, new.energyWelltory) to "").forEach { (t, unit) ->
                Row { Text(t.first, Modifier.weight(1f)); Text("${t.second} → ${t.third}$unit", fontWeight = FontWeight.Medium) }
            }
        }
    },
    confirmButton = { TextButton(onClick = onSave) { Text("Save new values") } }, dismissButton = { TextButton(onClick = onCancel) { Text("Keep as it was") } }
)
