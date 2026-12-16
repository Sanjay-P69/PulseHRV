package com.pulsehrv.app.mobile.ui.reading

import com.pulsehrv.app.mobile.insights.ReadingScores
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.data.AppReadingsRepository

private fun toneColor(t: ReadingInsights.Tone) = when (t) {
    ReadingInsights.Tone.GOOD -> HealthColors.optimal
    ReadingInsights.Tone.MID -> HealthColors.moderate
    ReadingInsights.Tone.LOW -> HealthColors.strained
}

/** Under a reading's write-up: editable tags, then the tachogram and "Recalculate with current filter". */
@Composable
fun ReadingExtras(session: MeasurementSession) {
    // The sheet owns its ViewModel: closing it clears the ViewModel, so the next open reloads the
    // beats and the current Beat filter setting, and an unsaved recalculation is dropped (as before).
    val context = LocalContext.current
    val owner = remember(session.id) { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    val viewModel: ReadingDetailViewModel = viewModel(
        viewModelStoreOwner = owner,
        factory = ReadingDetailViewModel.factory(session, AppReadingsRepository(context))
    )
    ReadingExtrasContent(session, viewModel)
}

@Composable
private fun ReadingExtrasContent(session: MeasurementSession, viewModel: ReadingDetailViewModel) {
    val state by viewModel.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tags", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
        TagPicker(state.tags) { viewModel.setTags(it) }
        HorizontalDivider(color = HealthColors.divider)
        // Engineering views (beat chart, filter, method comparison) stay one tap away, closed by default.
        var advanced by rememberSaveable(session.id) { mutableStateOf(false) }
        TextButton(onClick = { advanced = !advanced }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
            Text(
                if (advanced) "Hide advanced: beats and methods" else "Advanced: beats and methods",
                color = HealthColors.teal, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body
            )
        }
        if (advanced) {
            BeatDetailSection(
                session = session,
                beats = state.beats,
                preview = state.preview,
                onRecalculate = viewModel::previewRecalc,
                onSave = viewModel::saveRecalc,
                onCancel = viewModel::cancelRecalc
            )
            if (state.comparison.isNotEmpty()) {
                HorizontalDivider(color = HealthColors.divider)
                MethodComparison(state.comparison, session.beatSource)
            }
        }
    }
}


@Composable
private fun Chip(text: String, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(99.dp)).background(color.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) { Text(text, color = color, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold) }
}

/** Reading card, option D: a plain sentence first, numbers underneath, full write-up on "Read more". */
@Composable
fun StoryReadingCardContent(
    session: MeasurementSession,
    baseline: ReadingInsights.Baseline,
    onExportPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val b = baseline
    val state = remember(session, b) { ReadingInsights.state(session, b) }
    val color = toneColor(state.tone)
    var expanded by remember(session.id) { mutableStateOf(false) }
    val time = remember(session.timestamp) { SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(session.timestamp)) }
    val headline = when (state) {
        ReadingInsights.State.CALM -> "Calm and recovered. Your nervous system is in rest mode."
        ReadingInsights.State.BALANCED -> "Balanced. Calm and alert systems are in step."
        ReadingInsights.State.BUSY -> "Mildly busy. A little more alert than your usual."
        ReadingInsights.State.STRAINED -> "Strained. Your body is in fight-or-flight mode."
        ReadingInsights.State.LOW_RECOVERY -> "Low recovery. Your system is still catching up."
    }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$time · ${session.getTriggerLabel()}" + if (session.isLowQuality) " · Low quality" else "",
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f)
            )
            Chip("${toneSymbol(state.tone)} ${state.title}", color)
            IconButton(onClick = onExportPdf, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Download, contentDescription = "Export PDF", tint = HealthColors.subtitleColor, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reading", tint = HealthColors.subtitleColor, modifier = Modifier.size(18.dp))
            }
        }
        Text(headline, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
        TagContext.sentence(session.tagList, state)?.let {
            Text(it, color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        }
        Text(
            // RMSSD gets its own band line below once "your normal" exists, so it is not shown twice.
            (if (b.normal == null) "RMSSD ${session.rmssdStandard.roundToInt()} ms · " else "") +
                "HR ${session.heartRateAvg} · Stress ${session.stressBaevsky}% · Energy ${session.energyWelltory}",
            color = HealthColors.bodyColor, fontSize = TypeScale.body
        )
        b.normal?.let { NormalBand("RMSSD", session.rmssdStandard, it.rmssd, "ms") }
        TrustLine(session)
        if (session.tagList.isNotEmpty()) {
            Text("Tags: " + session.tagList.joinToString(" · "), color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
        TextButton(onClick = { expanded = true }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
            Text("Read more", color = HealthColors.teal, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body)
        }
        if (expanded) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { expanded = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp), color = HealthColors.cardBackground,
                    modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f)
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("$time · ${session.getTriggerLabel()}", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                                Text(state.title, color = color, fontWeight = FontWeight.Bold, fontSize = TypeScale.title)
                            }
                            TextButton(onClick = { expanded = false }) { Text("Close", color = HealthColors.teal) }
                        }
                        ReadingWriteUp(session, b)
                        HorizontalDivider(color = HealthColors.divider)
                        ReadingExtras(session)
                    }
                }
            }
        }
    }
}

@Composable
fun ReadingWriteUp(session: MeasurementSession, b: ReadingInsights.Baseline) {
    val state = ReadingInsights.state(session, b)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val q = ReadingInsights.quality(session)
        Text("Reading precision · ${q.label}", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.body)
        Text(q.explain, color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        Text("Summary", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.body)
        TagContext.sentence(session.tagList, state)?.let {
            Text(it, color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        }
        Text(ReadingInsights.executiveSummary(session, b), color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        Text("Recommended", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.body)
        Text(ReadingInsights.recommendation(state), color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        HorizontalDivider(color = HealthColors.divider)
        ReadingInsights.parameterNotes(session, b).forEach { p ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row {
                    Text(p.name, color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                    Text(p.value, color = HealthColors.teal, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body)
                }
                NoteLine("What it is", p.whatItIs)
                NoteLine("Physiology", p.physiology)
                NoteLine("Objective", p.objective)
                NoteLine("If low or off", p.ifOff)
            }
        }
        AdvancedMeasures(session, b)
        Text(
            if (b.isPersonal) "Compared with your own 7‑day normal." else "Compared with typical adult values until 7 days of readings exist.",
            color = HealthColors.captionColor, fontSize = TypeScale.caption
        )
        Text("Wellness guidance, not a medical device. See a doctor about symptoms.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
    }
}

@Composable
internal fun NoteLine(label: String, text: String) {
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = HealthColors.titleColor))
            append("$label. ")
            pop()
            append(text)
        },
        color = HealthColors.bodyColor, fontSize = TypeScale.caption, lineHeight = 18.sp
    )
}



@Composable
internal fun PagerDots(count: Int, current: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(count) { i ->
            Box(Modifier.padding(horizontal = 3.dp).size(if (i == current) 8.dp else 6.dp).clip(RoundedCornerShape(50))
                .background(if (i == current) HealthColors.teal else HealthColors.captionColor.copy(alpha = 0.4f)))
        }
    }
}


/** Specialist measures, collapsed by default, each with one plain line. */
@Composable
fun AdvancedMeasures(s: MeasurementSession, b: ReadingInsights.Baseline? = null) {
    var open by remember(s.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface)) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Advanced measures", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
            Text(if (open) "Hide ▲" else "Show ▼", color = HealthColors.teal, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
        }
        if (open) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fun f(v: Float, unit: String) = if (v > 0f) "%.1f".format(v) + unit else "n/a"
            val cv = ReadingScores.cvPct(s.sdnnStandard, s.meanIbiMs) ?: 0f
            val score = ReadingScores.hrvScore(s.rmssdStandard)
            val rest = b?.let { ReadingScores.restSharePct(s.rmssdStandard, s.heartRateAvg.toFloat(), s.baevskySi, it.rmssd, it.hr, it.si) }
            val inNormal = b?.let {
                ReadingScores.inNormalCount(listOf(
                    s.rmssdStandard to it.rmssd, s.sdnnStandard to it.sdnn, s.heartRateAvg.toFloat() to it.hr,
                    s.baevskySi to it.si, s.breathingRateAvg to it.breathing
                ))
            }
            listOfNotNull(
                Triple("HRV score", score?.let { "$it / 100 · ${ReadingScores.hrvScoreWord(it)}" } ?: "n/a", "RMSSD on a 0 to 100 scale (natural log), the way Elite HRV shows it. Most adults at rest sit between 50 and 70."),
                rest?.let { Triple("Rest vs alert", "$it% rest · ${100 - it}% alert", ReadingScores.balanceSentence(it) + " 50/50 means the same balance as your normal.") },
                inNormal?.takeIf { it.second > 0 }?.let { Triple("Measures in your normal", "${it.first} of ${it.second}", "RMSSD, SDNN, heart rate, stress index and breathing within 20% of your normal.") },
                Triple("Mean beat interval", if (s.meanIbiMs > 0) "${s.meanIbiMs} ms" else "n/a", "Average time between beats; 60000 divided by it is your heart rate."),
                Triple("pNN50", "%.0f%%".format(s.pnn50Standard), "Share of beat pairs that differ by more than 50 ms. Higher means more relaxed."),
                Triple("Mode", if (s.modaMs > 0) "${s.modaMs} ms" else "n/a", "The most common beat interval in the reading."),
                Triple("AMo50", f(s.amo50Pct, "%"), "How many beats sit at the most common interval. High values mean a rigid, stressed rhythm."),
                Triple("MxDMn", f(s.mxdmnSec * 1000f, " ms"), if (s.mathsVersion >= com.pulsehrv.app.HrvMaths.VERSION) "Spread of beat lengths (the middle 95 %, so one odd beat can't skew it). Wider usually means more flexibility." else "Spread between the longest and shortest beat. Wider usually means more flexibility."),
                Triple("CV", f(cv, "%"), "SDNN as a share of the mean interval, so people with different heart rates can be compared."),
                Triple("Stress index (Baevsky)", if (s.baevskySi > 0f) "${s.baevskySi.roundToInt()}" else "n/a", if (s.mathsVersion >= com.pulsehrv.app.HrvMaths.VERSION) "Combines Mode, AMo50 and MxDMn. About 60 to 175 at rest." else "Combines Mode, AMo50 and MxDMn. About 50 to 150 at rest."),
                Triple("LF/HF", if (s.lfHfRatio > 0f) "%.2f".format(s.lfHfRatio) else "n/a", "Low- to high-frequency power. A supporting hint of balance only."),
                Triple("Coherence", if (s.coherenceScore > 0) "${s.coherenceScore}" else "n/a", "How smooth and wave-like your rhythm is; slow breathing raises it."),
                Triple("Beats used", "${s.validIbiCount} of ${s.rawIbiCount}", "Clean beats kept after the artifact filter.")
            ).forEach { (name, value, line) ->
                Row {
                    Text(name, color = HealthColors.titleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(value, color = HealthColors.teal, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
                }
                Text(line, color = HealthColors.bodyColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
            }
        }
    }
}

/**
 * A tolerance band: the shaded strip is your normal (middle half of your last 30 days), the dot is
 * this reading. Words say where it falls, so the meaning never depends on colour alone.
 */
@Composable
internal fun NormalBand(name: String, value: Float, range: PersonalNormal.Range, unit: String) {
    val place = range.place(value)
    val word = when (place) {
        PersonalNormal.Place.BELOW -> "below your normal"
        PersonalNormal.Place.WITHIN -> "within your normal"
        PersonalNormal.Place.ABOVE -> "above your normal"
    }
    // For HRV, higher than usual is good news: only "below" gets the amber caution colour.
    val tint = if (place == PersonalNormal.Place.BELOW) HealthColors.moderate else HealthColors.optimal
    val dot = tint
    val band = HealthColors.teal.copy(alpha = 0.22f)
    val track = HealthColors.innerSurface
    // Scale: from 40% under the band's low edge to 40% over its high edge, widened to include the value.
    val span = (range.high - range.low).coerceAtLeast(1f)
    val min = minOf(range.low - span * 0.8f, value - span * 0.1f).coerceAtLeast(0f)
    val max = maxOf(range.high + span * 0.8f, value + span * 0.1f)
    fun x(v: Float, w: Float) = ((v - min) / (max - min)).coerceIn(0f, 1f) * w
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$name ${value.roundToInt()} $unit", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
            Text(word, color = tint, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
        }
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val mid = size.height / 2
            drawRoundRect(track, topLeft = Offset(0f, mid - 4.dp.toPx()), size = Size(size.width, 8.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            val l = x(range.low, size.width); val h = x(range.high, size.width)
            drawRoundRect(band, topLeft = Offset(l, mid - 8.dp.toPx()), size = Size(h - l, 16.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            drawCircle(dot, radius = 7.dp.toPx(), center = Offset(x(value, size.width), mid))
            drawCircle(HealthColors.cardBackground, radius = 7.dp.toPx(), center = Offset(x(value, size.width), mid), style = Stroke(2.dp.toPx()))
        }
        Text(
            "Shaded: your normal, ${range.low.roundToInt()}–${range.high.roundToInt()} $unit (middle half of your last 30 days)",
            color = HealthColors.captionColor, fontSize = TypeScale.caption
        )
    }
}

/**
 * One line that says how trustworthy the reading is: clean beats and the precision word.
 * A tick or warning symbol carries the meaning as well as colour.
 */
@Composable
internal fun TrustLine(session: MeasurementSession) {
    val q = ReadingInsights.quality(session)
    if (session.validIbiCount <= 0) return
    val clean = ((1f - session.artifactRatio.coerceIn(0f, 1f)) * 100f).roundToInt()
    val good = q.label == "High" || q.label == "Good"
    Text(
        (if (good) "✓ " else "⚠ ") + "${session.validIbiCount} clean beats · $clean% clean · ${q.label} precision",
        color = if (good) HealthColors.subtitleColor else HealthColors.moderate,
        fontSize = TypeScale.caption
    )
}
