package com.pulsehrv.app.mobile.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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

private data class Card(val icon: ImageVector, val title: String, val lines: List<String>)

private val cards
    get() = listOf(
        Card(AppIcons.heart, "What HRV tells you", listOf("HRV is the small change in time between heartbeats.", "Higher than your own usual often means rested. Lower often means busy or tired.", "It is a wellness guide, not a diagnosis.")),
        Card(AppIcons.watch, "Take a reading", listOf("On a Galaxy Watch, tap New reading, then 3 minutes.", "Sit still, with the strap snug. It comes to this phone by itself.", "No Galaxy Watch? Tap the round button at the bottom and use the phone camera.")),
        Card(AppIcons.note, "Breathe", listOf("Open Breathe for an exercise that suits this moment.", "Tap Start and follow the line: up is in, down is out.")),
        Card(AppIcons.chart, "History and report", listOf("Today shows your latest reading and last night.", "History shows days, weeks and months, and makes a PDF for your doctor."))
    )

/** Four picture cards to swipe through. Shown at the first start, and from Settings. */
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
                    Box(Modifier.size(160.dp).clip(CircleShape).background(HealthColors.tile), contentAlignment = Alignment.Center) {
                        Icon(c.icon, null, Modifier.size(80.dp), tint = HealthColors.onTile)
                    }
                    Text(c.title, color = HealthColors.titleColor, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    c.lines.forEach { Text(it, color = HealthColors.bodyColor, fontSize = TypeScale.title, lineHeight = 26.sp, textAlign = TextAlign.Center) }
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