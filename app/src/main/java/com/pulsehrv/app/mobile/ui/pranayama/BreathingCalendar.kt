package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Month view with a dot on each day that had a breathing session. Tap a day to see its sessions. */
@Composable
fun BreathingCalendar(practiceDays: Set<LocalDate>, streak: Int, monthMinutes: Int, onDay: (LocalDate) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    val today = LocalDate.now()
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month", tint = HealthColors.subtitleColor)
                }
                Text("${month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${month.year}", color = HealthColors.titleColor,
                    fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                IconButton(onClick = { month = month.plusMonths(1) }, enabled = month < YearMonth.now()) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month", tint = HealthColors.subtitleColor)
                }
            }
            Text("$streak-day streak · $monthMinutes min this month", color = HealthColors.subtitleColor, fontSize = TypeScale.caption,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Spacer(Modifier.height(Space.s))
            Row { listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            } }
            val first = month.atDay(1)
            val lead = first.dayOfWeek.value - 1
            val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
            cells.chunked(7).forEach { week ->
                Row {
                    (0 until 7).forEach { k ->
                        val d = week.getOrNull(k)
                        Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                            if (d != null) {
                                val did = d in practiceDays
                                Column(
                                    Modifier.clip(RoundedCornerShape(10.dp)).then(
                                        if (d == today) Modifier.background(HealthColors.teal.copy(alpha = 0.15f)) else Modifier
                                    ).clickableIf(did) { onDay(d) }.padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("${d.dayOfMonth}", color = if (d > today) HealthColors.captionColor else HealthColors.bodyColor, fontSize = TypeScale.body)
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (did) HealthColors.teal else androidx.compose.ui.graphics.Color.Transparent))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


private fun Modifier.clickableIf(on: Boolean, onClick: () -> Unit) =
    if (on) this.clickable(onClick = onClick) else this
