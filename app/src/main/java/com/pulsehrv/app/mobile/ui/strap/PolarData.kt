package com.pulsehrv.app.mobile.ui.strap

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapBeats
import com.pulsehrv.app.mobile.strap.StrapSession
import com.pulsehrv.app.mobile.ui.common.BackBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun day(t: Long) = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()).format(Date(t))

/** Temporary page (owner, 27 Dec 2026): everything the strap recorded, with PulseHRV's figures and the raw beats. */
@Composable
fun PolarDataScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val sessions by produceState<List<Pair<StrapSession, StrapSession.Figures?>>?>(null) { value = withContext(Dispatchers.IO) { StrapBeats.all(context).map { it to it.figures() } } }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar("Polar data", onClose, strong = true)
        val list = sessions
        Box(Modifier.padding(start = Space.l, end = Space.l, top = Space.s)) { NightControls() }
        if (list != null && list.isEmpty()) Text("Nothing yet. Readings, breathing and exercise with the strap appear here.",
            color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(24.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            items(list.orEmpty(), key = { it.first.start }) { (s, f) -> SessionCard(s, f) { share(context, s) } }
        }
    }
}

@Composable
internal fun SessionCard(s: StrapSession, f: StrapSession.Figures?, onShare: () -> Unit) {
    Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l)) {
            Text("${s.kind} · ${maxOf(1, (s.end - s.start) / 60_000)} min", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text(day(s.start), color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            if (f == null) Text("Too few clear beats to work out figures.", color = HealthColors.titleColor, fontSize = TypeScale.body)
            else {
                Text("Heart: average ${f.average}, lowest ${f.lowest}, highest ${f.highest} bpm", color = HealthColors.titleColor, fontSize = TypeScale.body)
                Text("HRV (RMSSD) ${f.rmssd ?: "–"} ms · SDNN ${f.sdnn ?: "–"} ms", color = HealthColors.titleColor, fontSize = TypeScale.body)
                Text("${f.beats} beats, ${f.unusablePct}% unusable", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                if (s.kind == "Exercise") Text("HRV during hard effort does not say much.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            }
            TextButton(onShare, modifier = Modifier.heightIn(min = 48.dp)) { Text("Share beats as a file", color = HealthColors.teal, fontSize = TypeScale.body) }
        }
    }
}

private fun share(context: android.content.Context, s: StrapSession) {
    val file = File(File(context.cacheDir, "reports").apply { mkdirs() }, "polar-${s.start}.csv").apply { writeText(s.csv()) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share beats"))
}
