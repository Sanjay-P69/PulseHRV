package com.pulsehrv.app.mobile.ui.strap

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.LoggerImport
import com.pulsehrv.app.mobile.strap.StrapDiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Reading a file goes on even when its card is out of sight. */
private object FileImport {
    data class State(val busy: Boolean = false, val says: String = "")
    val state = MutableStateFlow(State())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun start(context: Context, file: Uri) {
        if (state.value.busy) return
        state.value = State(true, "Reading the file…")
        scope.launch { state.value = State(false, withContext(Dispatchers.IO) { LoggerImport.bringIn(context, file) }) }
    }
}

/** Bring in another logger's night, and see what the strap connection has been doing. */
@Composable
internal fun StrapExtras() {
    val context = LocalContext.current
    // The card scrolls off the page and comes back: what it says and what is open must not go with it.
    val run by FileImport.state.collectAsState()
    var open by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) FileImport.start(context.applicationContext, uri)

    }
    Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text("Polar Sensor Logger file", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text("Choose the file ending in _RR.txt to add that night here.", color = HealthColors.titleColor, fontSize = TypeScale.body)
            OutlinedButton({ pick.launch(arrayOf("text/*")) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !run.busy) { Text("Bring in a file", color = HealthColors.teal, fontSize = TypeScale.body) }
            if (run.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = HealthColors.teal)
            if (run.says.isNotEmpty()) Text(run.says, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            TextButton({ open = !open }, Modifier.heightIn(min = 48.dp)) { Text(if (open) "Hide connection diary" else "Show connection diary", color = HealthColors.teal, fontSize = TypeScale.body) }
            if (open) {
                val lines = remember { StrapDiary.lines(context) }
                if (lines.isEmpty()) Text("Nothing noted yet.", color = HealthColors.titleColor, fontSize = TypeScale.body)
                else {
                    Text("Newest first. Share this if a night is missing.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                    lines.takeLast(15).asReversed().forEach { Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body) }
                    TextButton({ share(context) }, Modifier.heightIn(min = 48.dp)) { Text("Share the whole diary", color = HealthColors.teal, fontSize = TypeScale.body) }
                }
            }
        }
    }
}

private fun share(context: Context) {
    val copy = File(File(context.cacheDir, "reports").apply { mkdirs() }, "strap-diary.txt").apply { writeText(StrapDiary.lines(context).joinToString("\n")) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share diary"))
}
