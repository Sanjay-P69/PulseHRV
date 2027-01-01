package com.pulsehrv.app.mobile.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.ui.common.AppIcons
import com.pulsehrv.app.mobile.ui.common.MainButton
import kotlinx.coroutines.launch

private data class Card(val icon: ImageVector, val title: String, val points: List<Pair<ImageVector, String>>)

private val cards
    get() = listOf(
        Card(AppIcons.heart, "What HRV tells you", listOf(
            AppIcons.pulse to "The small change in time between heartbeats.",
            AppIcons.chart to "Above your own usual often means rested. Below often means busy or tired.",
            AppIcons.info to "A wellness guide, not a diagnosis.")),
        Card(AppIcons.watch, "Take a reading", listOf(
            AppIcons.watch to "Galaxy Watch: New reading, then 3 minutes. It comes to this phone by itself.",
            AppIcons.pulse to "Chest strap: on Today, tap the round button at the bottom, then Reading.",
            AppIcons.phone to "Neither? Tap that button, then Camera reading.")),
        Card(AppIcons.sun, "Your day", listOf(
            AppIcons.heart to "Today shows your latest reading and how it compares with your usual.",
            AppIcons.moon to "Last night's sleep, and your exercise.",
            AppIcons.sliders to "Settings, Screens and graphs, Customise Today: choose the cards and their order.")),
        Card(AppIcons.run, "Breathe and exercise", listOf(
            AppIcons.note to "Breathe suggests an exercise for this moment. Up is in, down is out.",
            AppIcons.vibrate to "Very quick breaths: a high bell in, a lower bell out.",
            AppIcons.run to "Wearing the strap? The round button also offers Exercise.")),
        Card(AppIcons.chart, "History and reports", listOf(
            AppIcons.chart to "See days, weeks and months.",
            AppIcons.note to "Tap PDF for a report you can share with your doctor.",
            AppIcons.moon to "Long reports: sleep over 30 or 60 nights, exercise over 5 weeks."))
    )
/** Five picture cards to swipe through. Shown at the first start, and from Settings. */
@Composable
fun HowToUse(onDone: () -> Unit) {
    val all = cards
    val pager = rememberPagerState { all.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == all.lastIndex
    Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
            Text("How to use PulseHRV", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                val c = all[i]
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(112.dp).clip(CircleShape).background(HealthColors.tile), contentAlignment = Alignment.Center) {
                        Icon(c.icon, null, Modifier.size(56.dp), tint = HealthColors.onTile)
                    }
                    Text(c.title, color = HealthColors.titleColor, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    c.points.forEach { (icon, words) ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(HealthColors.cardBackground).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, Modifier.size(28.dp), tint = HealthColors.teal)
                            Text(words, color = HealthColors.bodyColor, fontSize = TypeScale.title, lineHeight = 26.sp)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp).semantics { contentDescription = "Card ${pager.currentPage + 1} of ${all.size}" }, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                all.indices.forEach { i -> Box(Modifier.size(10.dp).clip(CircleShape).background(if (i == pager.currentPage) HealthColors.teal else HealthColors.divider)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!last) TextButton(onClick = onDone, modifier = Modifier.heightIn(min = 56.dp)) { Text("Skip", fontSize = TypeScale.title) }
                MainButton(if (last) "Done" else "Next", Modifier.weight(1f)) {
                    if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }
            }
        }
    }
}