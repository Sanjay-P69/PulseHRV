package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.launch
import com.pulsehrv.app.mobile.*

private fun stateColor(s: MeasurementSession, b: ReadingInsights.Baseline): Color = when (ReadingInsights.state(s, b).tone) {
    ReadingInsights.Tone.GOOD -> HealthColors.optimal
    ReadingInsights.Tone.MID -> HealthColors.moderate
    ReadingInsights.Tone.LOW -> HealthColors.strained
}

/**
 * Day's readings as a stack: the selected reading is shown in full, the next readings sit
 * behind it as a layered stack showing only their top edge. Tap the stack to bring the front
 * reading forward; "Show all" fans the stack out into a plain list.
 * With [selectMode], every reading shows a checkbox and the list is always fanned out.
 */
@Composable
fun StackedReadings(
    readings: List<MeasurementSession>,
    baseline: ReadingInsights.Baseline,
    onExportPdf: (MeasurementSession) -> Unit,
    onDelete: (MeasurementSession) -> Unit,
    selectMode: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    onToggleSelect: (MeasurementSession) -> Unit = {},
    /** All readings, for the sparklines on each card. */
    history: List<MeasurementSession> = emptyList(),
    /** Long press on a card: start selecting, with that card selected. */
    onLongPress: (MeasurementSession) -> Unit = {}
) {
    if (readings.isEmpty()) return
    // The card you long-pressed moves to the top while selecting, so you can see it is the one ticked.
    var anchorId by remember { mutableStateOf<String?>(null) }
    val outerLongPress = onLongPress
    @Suppress("NAME_SHADOWING") val onLongPress: (MeasurementSession) -> Unit = { s -> anchorId = s.id; outerLongPress(s) }
    if (!selectMode) anchorId = null
    val b = baseline
    var featuredId by remember { mutableStateOf<String?>(null) }
    var fanned by remember { mutableStateOf(false) }
    val featured = readings.firstOrNull { it.id == featuredId } ?: readings.first()
    val rest = readings.filter { it.id != featured.id }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (selectMode) {
            // Selecting: the same wallet cards, same size, one under another; tap to tick or untick.
            readings.sortedByDescending { it.id == anchorId }.forEach { s ->
                WalletCard(s, b, timeFmt, expanded = true, onClick = { onToggleSelect(s) }, onLongClick = { onToggleSelect(s) },
                    onExportPdf = onExportPdf, onDelete = onDelete, selected = s.id in selectedIds)
            }
        } else if (fanned) {
            readings.forEach { s ->
                ReadingSurface(s, b, onExportPdf, onDelete, selectMode, s.id in selectedIds, onToggleSelect, history, onLongPress)
            }
            if (!selectMode && readings.size > 1) {
                TextButton(onClick = { fanned = false }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Stack readings", color = HealthColors.teal, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            // Wallet cards in a horizontal pager: swipe sideways, or tap a card to jump to the next one.
            // The next card peeks in from the right so it's clear there are more.
            val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { readings.size })
            val scope = rememberCoroutineScope()
            androidx.compose.foundation.pager.HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(end = 36.dp),
                pageSpacing = 10.dp,
                key = { readings[it].id },
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val s = readings[page]
                WalletCard(s, b, timeFmt, expanded = true, onClick = {
                    scope.launch { pager.animateScrollToPage((page + 1) % readings.size) }
                }, onLongClick = { onLongPress(s) }, onExportPdf = onExportPdf, onDelete = onDelete)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${pager.currentPage + 1} of ${readings.size} · swipe or tap for the next reading",
                    color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f)
                )
                if (readings.size > 1) {
                    TextButton(onClick = { fanned = true }) {
                        Text("Show all", color = HealthColors.teal, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun walletGradient(state: ReadingInsights.State): List<Color> = when (state) {
    ReadingInsights.State.CALM -> listOf(Color(0xFF17796F), Color(0xFF0E4F49))
    ReadingInsights.State.BALANCED -> listOf(Color(0xFF1F6F86), Color(0xFF144657))
    ReadingInsights.State.BUSY -> listOf(Color(0xFF9A7139), Color(0xFF654823))
    ReadingInsights.State.STRAINED -> listOf(Color(0xFFA2524B), Color(0xFF6B332E))
    ReadingInsights.State.LOW_RECOVERY -> listOf(Color(0xFF55606E), Color(0xFF353C45))
}

@Composable
private fun WalletCard(
    s: MeasurementSession,
    b: ReadingInsights.Baseline,
    timeFmt: SimpleDateFormat,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onExportPdf: (MeasurementSession) -> Unit,
    onDelete: (MeasurementSession) -> Unit,
    /** In selection mode: whether this card is ticked; null when not selecting. */
    selected: Boolean? = null
) {
    val state = ReadingInsights.state(s, b)
    var showDetail by remember(s.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(walletGradient(state)))
            .border(if (selected == true) 3.dp else 1.dp,
                if (selected == true) HealthColors.teal else Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        // Row 1: time | RMSSD.  Row 2: source | state.  Row 3: quality with beat count.
        // Every text is one line (two for the story), so all cards are the same height.
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected != null) {
                Box(
                    Modifier.padding(end = 10.dp).size(22.dp).clip(RoundedCornerShape(50))
                        .background(if (selected) Color.White else Color.Transparent)
                        .border(2.dp, Color.White, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center
                ) { if (selected) Text("✓", color = Color(0xFF111111), fontWeight = FontWeight.Bold, fontSize = TypeScale.caption) }
            }
            Text(timeFmt.format(Date(s.timestamp)), color = Color.White, fontWeight = FontWeight.Bold, fontSize = TypeScale.body,
                maxLines = 1, modifier = Modifier.weight(1f))
            Text("${s.rmssdStandard.roundToInt()} ms", color = Color.White, fontWeight = FontWeight.Bold, fontSize = TypeScale.title, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.getTriggerLabel(), color = Color.White.copy(alpha = 0.8f), fontSize = TypeScale.caption,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${toneSymbol(state.tone)} ${state.title}", color = Color.White, fontWeight = FontWeight.SemiBold,
                fontSize = TypeScale.caption, maxLines = 1, softWrap = false)
        }
        val q = ReadingInsights.quality(s)
        Text(q.short + if (s.validIbiCount > 0) " · ${s.validIbiCount} beats" else "",
            color = Color.White.copy(alpha = 0.8f), fontSize = TypeScale.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (expanded) {
            Spacer(Modifier.height(14.dp))
            Text(storyLine(state), color = Color.White, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp,
                minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("HR ${s.heartRateAvg}  ·  Stress ${s.stressBaevsky}%  ·  SDNN ${s.sdnnStandard.roundToInt()}",
                    color = Color.White.copy(alpha = 0.85f), fontSize = TypeScale.caption, maxLines = 2, minLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White)
                        .clickable { showDetail = true }.padding(horizontal = 14.dp, vertical = 9.dp)
                ) { Text("View details", color = Color(0xFF111111), fontWeight = FontWeight.SemiBold, fontSize = TypeScale.caption) }
            }
        }
    }
    if (showDetail) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showDetail = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${timeFmt.format(Date(s.timestamp))} · ${s.getTriggerLabel()}", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onExportPdf(s) }) { Text("PDF", color = HealthColors.teal) }
                        TextButton(onClick = { showDetail = false; onDelete(s) }) { Text("Delete", color = HealthColors.strained) }
                        TextButton(onClick = { showDetail = false }) { Text("Close", color = HealthColors.teal) }
                    }
                    ReadingWriteUp(s, b)
                    HorizontalDivider(color = HealthColors.divider)
                    ReadingExtras(s)
                }
            }
        }
    }
}

private fun storyLine(state: ReadingInsights.State) = when (state) {
    // The state word is already on the card's third line, so the story only explains it.
    ReadingInsights.State.CALM -> "Your nervous system is in rest mode."
    ReadingInsights.State.BALANCED -> "Calm and alert systems are in step."
    ReadingInsights.State.BUSY -> "A little more alert than your usual."
    ReadingInsights.State.STRAINED -> "Your body is in fight-or-flight mode."
    ReadingInsights.State.LOW_RECOVERY -> "Your system is still catching up."
}

@Composable
private fun ReadingSurface(
    s: MeasurementSession,
    baseline: ReadingInsights.Baseline,
    onExportPdf: (MeasurementSession) -> Unit,
    onDelete: (MeasurementSession) -> Unit,
    selectMode: Boolean,
    selected: Boolean,
    onToggleSelect: (MeasurementSession) -> Unit,
    history: List<MeasurementSession> = emptyList(),
    onLongPress: (MeasurementSession) -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) HealthColors.teal else HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth().then(if (selectMode) Modifier.clickable { onToggleSelect(s) } else Modifier.combinedClickable(onClick = {}, onLongClick = { onLongPress(s) }))
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (selectMode) {
                Checkbox(
                    checked = selected, onCheckedChange = { onToggleSelect(s) },
                    colors = CheckboxDefaults.colors(checkedColor = HealthColors.teal),
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp)
                )
            }
            Box(Modifier.weight(1f)) {
                StoryReadingCardContent(session = s, baseline = baseline, onExportPdf = { onExportPdf(s) }, onDelete = { onDelete(s) }, history = history)
            }
        }
    }
}
