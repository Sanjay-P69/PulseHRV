package com.pulsehrv.app.mobile.ui.strap

import kotlinx.coroutines.launch
import com.pulsehrv.app.mobile.strap.strapPermissions
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.core.location.LocationManagerCompat
import android.provider.Settings
import android.net.Uri
import android.location.LocationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapLink
import com.pulsehrv.app.mobile.strap.StrapPairs
import com.pulsehrv.app.mobile.ui.common.BackBar
import java.util.Calendar

/** The morning reading is offered until 9 am (owner, 27 Dec 2026). */
private const val MORNING_UNTIL = 9

/** Full-screen chest strap reading. [onStartWatch] starts the watch's 3-minute reading at the same moment, to compare. */
@Composable
fun StrapScreen(onStartWatch: () -> Unit, onStopWatch: () -> Unit, onClose: () -> Unit, hasWatch: Boolean, watchBlocker: String?, viewModel: StrapViewModel = viewModel(),
                /** Opened by the one-tap button: starts by itself, or calls this when no strap answers. */ onNoStrap: (() -> Unit)? = null,
                /** The one-tap countdown was cancelled: nothing was recorded. */ onCancelled: () -> Unit = onClose) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val all by MeasurementHistoryRepository.allSessions.collectAsState()
    fun held() = strapPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    var allowed by remember { mutableStateOf(held()) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = held(); refused = !allowed }
    // Android 11 and older finds nothing with Location switched off.
    val locationOff = Build.VERSION.SDK_INT < 31 && !LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))
    var leaving by remember { mutableStateOf(false) }
    var started by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val back = { if (state.secondsLeft != null) leaving = true else if (onNoStrap != null && !started) onCancelled() else onClose() }
    if (leaving) AlertDialog(onDismissRequest = { leaving = false }, title = { Text("Stop the reading?") },
        text = { Text("Nothing from it will be saved.") },
        confirmButton = { TextButton(onClick = { leaving = false; if (hasWatch) onStopWatch(); onClose() }) { Text("Stop") } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Carry on") } })
    LaunchedEffect(allowed) {
        if (allowed) {
            viewModel.setMorning(Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < MORNING_UNTIL && all.none { it.isMorning && android.text.format.DateUtils.isToday(it.timestamp) })
            viewModel.open()
        } else ask.launch(strapPermissions)
    }
    val scope = rememberCoroutineScope()
    val blockedNow by androidx.compose.runtime.rememberUpdatedState(watchBlocker)
    val useWatch by androidx.compose.runtime.rememberUpdatedState(onNoStrap)
    val quick = onNoStrap != null && !started
    var step by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(FallbackStep.LOOKING) }
    var wait by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(STRAP_WAIT_SECONDS) }
    fun startStrap() {
        started = true; if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) >= MORNING_UNTIL) viewModel.setMorning(false); viewModel.start()
    }
    // With no watch this hands back to the ordinary strap screen.
    fun goWatch() { if (hasWatch && blockedNow != null) step = FallbackStep.CHECKING else useWatch?.invoke() }
    // Give a watch that is still being found a few seconds before saying it is not ready.
    if (quick && step == FallbackStep.CHECKING) LaunchedEffect(Unit) {
        kotlinx.coroutines.withTimeoutOrNull(5_000) { while (blockedNow != null) kotlinx.coroutines.delay(250) }
        if (blockedNow == null) useWatch?.invoke() else step = FallbackStep.WATCH_NOT_READY
    }
    if (quick && allowed && !locationOff && (step == FallbackStep.LOOKING || step == FallbackStep.NOT_FOUND)) LaunchedEffect(step) {
        while (wait > 0) {
            val link = viewModel.state.value.link
            if (link == StrapLink.State.CONNECTED && viewModel.state.value.contact) {
                startStrap()
                // The watch may still be being found when the app has only just opened.
                // Not in this effect: starting the strap removes it, which would drop the watch request.
                if (hasWatch) scope.launch { kotlinx.coroutines.withTimeoutOrNull(8_000) { while (blockedNow != null) kotlinx.coroutines.delay(250) }; if (blockedNow == null) onStartWatch() }
                return@LaunchedEffect
            }
            if (step == FallbackStep.LOOKING && link == StrapLink.State.BLUETOOTH_OFF) break
            kotlinx.coroutines.delay(1_000)
            wait--
        }
        if (step == FallbackStep.LOOKING && hasWatch) { wait = STRAP_WAIT_SECONDS; step = FallbackStep.NOT_FOUND } else goWatch()
    }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) allowed = held() }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false; viewModel.close() } }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar(if (quick) "New reading" else "Chest strap", back, strong = true)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            val result = state.resultId?.let { id -> all.firstOrNull { it.id == id } }
            if (!quick && hasWatch && watchBlocker != null) Say("Watch not ready: $watchBlocker. The strap still works on its own.", small = true)
            when {
                !allowed -> {
                    Say("PulseHRV needs permission to find the strap nearby.")
                    if (refused) Big("Open settings") {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    } else Big("Allow") { ask.launch(strapPermissions) }
                }
                result != null -> Result(result, StrapPairs.watchFor(result, all), StrapPairs.difference(all), hasWatch, viewModel::again)
                locationOff -> Say("Switch on Location on your phone, then come back. This Android version needs it to find the strap.")
                quick -> FallbackView(step, wait, strapReason(state.link, state.contact), watchBlocker, hasWatch, onNow = ::goWatch, onCancel = onCancelled)
                else -> Reading(state, hasWatch, viewModel::search, viewModel::choose, viewModel::setMorning) { startStrap(); if (hasWatch && watchBlocker == null) onStartWatch() }
            }
        }
    }
}

@Composable
internal fun Say(text: String, small: Boolean = false) =
    Text(text, color = if (small) HealthColors.subtitleColor else HealthColors.titleColor, fontSize = if (small) TypeScale.caption else TypeScale.body)

@Composable
internal fun Big(label: String, onClick: () -> Unit) = Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp),
    colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) { Text(label, fontSize = TypeScale.body) }

@Composable
internal fun Reading(state: StrapUiState, hasWatch: Boolean, onSearch: () -> Unit, onChoose: (String) -> Unit, onMorning: (Boolean) -> Unit, onStart: () -> Unit) {
    val left = state.secondsLeft
    Say(when (state.link) {
        StrapLink.State.BLUETOOTH_OFF -> "Bluetooth is off. Switch it on, then search."
        StrapLink.State.SEARCHING -> "Looking for your strap. Wet its pads and put it on."
        StrapLink.State.CONNECTING -> "Connecting to the strap…"
        StrapLink.State.CONNECTED -> if (state.contact) "Strap connected." else "The strap does not feel your skin. Wet the pads and tighten it."
        StrapLink.State.IDLE -> "Not connected."
    })
    if (state.link == StrapLink.State.CONNECTED) {
        Text(state.bpm?.let { "$it bpm" } ?: "– bpm", color = HealthColors.titleColor, fontSize = TypeScale.display, fontWeight = FontWeight.SemiBold)
    }
    if (state.link == StrapLink.State.CONNECTED && state.heartOnly) Text("Only heart rate is coming through, so HRV cannot be measured. With a Polar H10, wet the pads and wear it snugly. Many wrist bands never send the beat timing.",
        color = HealthColors.moderate, fontSize = TypeScale.body)
    state.failReason?.let { Text(it, color = HealthColors.strained, fontSize = TypeScale.body) }
    if (left != null) {
        Text("%d:%02d left".format(left / 60, left % 60), color = HealthColors.titleColor, fontSize = TypeScale.headline)
        LinearProgressIndicator(progress = { 1f - left / 180f }, modifier = Modifier.fillMaxWidth(), color = HealthColors.teal)
        Say("${state.beats} beats. Sit still and breathe as usual.")
        return
    }
    if (state.link == StrapLink.State.CONNECTED) {
        if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < MORNING_UNTIL) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(state.morning, role = Role.Switch, onValueChange = onMorning), verticalAlignment = Alignment.CenterVertically) {
            Text("This is my morning reading", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
            Switch(state.morning, null)
        }
        if (!state.heartOnly) Big("Start 3-minute reading", onStart)
        if (hasWatch) Say("The watch starts at the same moment, to compare. Only the strap reading counts.", small = true)
    } else {
        if (state.link == StrapLink.State.SEARCHING) state.found.forEach { f -> Big(f.name) { onChoose(f.address) } }
        OutlinedButton(onSearch, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Search for a strap", color = HealthColors.teal, fontSize = TypeScale.body) }
    }
}
