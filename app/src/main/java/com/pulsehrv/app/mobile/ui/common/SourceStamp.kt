package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.ReadingSource
import com.pulsehrv.app.mobile.strap.StrapPairs

/** The device a reading came from, in one word. */
internal fun sourceWord(s: MeasurementSession) = when { ReadingSource.isStrap(s) -> "Strap"; s.isCamera -> "Camera"; else -> "Watch" }

/** For each strap reading, the watch reading of the same moment. It is shown beside it and never counted. */
@Composable
internal fun rememberWatchBeside(): Map<String, MeasurementSession> {
    val all by MeasurementHistoryRepository.allSessions.collectAsState()
    return remember(all) { StrapPairs.companions(all) }
}

/** An icon and a word, so the device never rests on colour alone. */
@Composable
internal fun SourceStamp(s: MeasurementSession, modifier: Modifier = Modifier, extra: String? = null) =
    DeviceLine(sourceWord(s), listOfNotNull(sourceWord(s), extra).joinToString(" · "), modifier)

/** The same stamp where there is no one reading, such as a strap night. */
@Composable
internal fun StrapStamp(text: String, modifier: Modifier = Modifier) = DeviceLine("Strap", text, modifier)

/** "Watch 43 ms", smaller and grey under a strap figure. */
@Composable
internal fun WatchBeside(text: String, modifier: Modifier = Modifier) = DeviceLine("Watch", text, modifier)

@Composable
private fun DeviceLine(device: String, text: String, modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val icon = when (device) { "Strap" -> AppIcons.heart; "Camera" -> AppIcons.phone; else -> AppIcons.watch }
    Icon(icon, null, Modifier.size(16.dp), tint = HealthColors.subtitleColor)
    Text(text, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
}
