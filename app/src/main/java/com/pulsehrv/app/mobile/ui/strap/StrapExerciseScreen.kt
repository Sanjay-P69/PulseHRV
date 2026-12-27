package com.pulsehrv.app.mobile.ui.strap

import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.strap.*
import com.pulsehrv.app.mobile.ui.common.BackBar
import com.pulsehrv.app.mobile.workout.WorkoutDay

/** Exercise with the chest strap only. Recording carries on when this screen is left. */
@Composable
fun StrapExerciseScreen(onClose: () -> Unit, viewModel: StrapViewModel = viewModel()) {
    val context = LocalContext.current
    val run by StrapExerciseService.run.collectAsState()
    val state by viewModel.state.collectAsState()
    fun held() = strapPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    var allowed by remember { mutableStateOf(held()) }
    var refused by remember { mutableStateOf(false) }
    // Android 11 and older finds nothing with Location switched off.
    val locationOff = android.os.Build.VERSION.SDK_INT < 31 && !androidx.core.location.LocationManagerCompat.isLocationEnabled(context.getSystemService(android.location.LocationManager::class.java))
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) allowed = held() }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = held(); refused = !allowed }
    // The connection here is only for finding the strap; the recording has its own.
    LaunchedEffect(allowed, run.running) { if (allowed && !run.running && run.done == null) viewModel.open() else if (run.running) viewModel.close() }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(strapPermissions) }
    val leave = { viewModel.close(); StrapExerciseService.clear(); onClose() }
    BackHandler(onBack = leave)
    val age = remember { UserProfile.load(context, HealthConnectRepository.profile.value).ageYears }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar("Exercise with strap", leave, strong = true)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            val done = run.done
            when {
                run.running -> Recording(run, age, { StrapExerciseService.skip(context) }) { StrapExerciseService.finish(context) }
                done != null -> Summary(done, age, leave)
                run.nothing -> { Say("Nothing saved: the strap sent too little. Wet its pads and try again."); Big("Done", leave) }
                !allowed -> {
                    Say("PulseHRV needs permission to find the strap nearby.")
                    if (refused) Big("Open settings") {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
                    } else Big("Allow") { ask.launch(strapPermissions) }
                }
                locationOff -> Say("Switch on Location on your phone, then come back. This Android version needs it to find the strap.")
                else -> Connect(state, viewModel::search, viewModel::choose) {
                    savedStrap(context)?.let { viewModel.close(); StrapExerciseService.start(context, it) }
                }
            }
        }
    }
}

@Composable
internal fun Connect(state: StrapUiState, onSearch: () -> Unit, onChoose: (String) -> Unit, onStart: () -> Unit) {
    Say(when (state.link) {
        StrapLink.State.BLUETOOTH_OFF -> "Bluetooth is off. Switch it on, then search."
        StrapLink.State.SEARCHING -> "Looking for your strap. Wet its pads and put it on."
        StrapLink.State.CONNECTING -> "Connecting to the strap…"
        StrapLink.State.CONNECTED -> if (state.contact) "Strap connected." else "The strap does not feel your skin. Wet the pads and tighten it."
        StrapLink.State.IDLE -> "Not connected."
    })
    if (state.link == StrapLink.State.CONNECTED) {
        Text(state.bpm?.let { "$it bpm" } ?: "– bpm", color = HealthColors.titleColor, fontSize = TypeScale.display, fontWeight = FontWeight.SemiBold)
        Big("Start exercise", onStart)
        Say("You can put the phone in your pocket. Keep it on you.")
    } else {
        if (state.link == StrapLink.State.SEARCHING) state.found.forEach { f -> Big(f.name) { onChoose(f.address) } }
        OutlinedButton(onSearch, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Search for a strap", color = HealthColors.teal, fontSize = TypeScale.body) }
    }
}

private fun clock(s: Int) = "%d:%02d".format(s / 60, s % 60)

@Composable
internal fun Recording(run: ExerciseRun, age: Int?, onSkip: () -> Unit, onFinish: () -> Unit) {
    val cooling = run.cooling
    Text(run.bpm?.toString() ?: "–", color = HealthColors.titleColor, fontSize = 72.sp, lineHeight = 80.sp, fontWeight = FontWeight.Bold)
    val edges = WorkoutDay.edges(age)
    val zone = run.bpm?.let { b -> (0 until 5).lastOrNull { b >= edges[it] } }
    Say("Heart beats a minute" + (zone?.let { " · " + listOf("Light", "Moderate", "Vigorous", "Hard", "Very hard")[it] } ?: ""))
    if (run.bpm == null) Say("No signal from the strap. Keep the phone close and check the strap.")
    if (cooling != null) {
        Text("Now stand or sit still: $cooling s", color = HealthColors.titleColor, fontSize = TypeScale.headline)
        Say("This shows how fast your heart settles.")
        OutlinedButton(onSkip, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Skip and save", color = HealthColors.teal, fontSize = TypeScale.body) }
    } else {
        Say("Time ${clock(run.seconds)}")
        Big("Finish exercise", onFinish)
        Say("You can lock the phone. Recording carries on.")
    }
}

@Composable
internal fun Summary(e: StrapExercise, age: Int?, onDone: () -> Unit) {
    val heart = WorkoutDay.heart(e.times, age)
    Text("Saved · Polar H10", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    Text(clock(((e.end - e.start) / 1000).toInt()), color = HealthColors.titleColor, fontSize = TypeScale.display, fontWeight = FontWeight.SemiBold)
    heart?.let { h ->
        Say("Average ${h.average} bpm · highest ${h.highest} bpm")
        h.zones.filter { it.minutes > 0 }.forEach { Say("${it.name} (${it.fromBpm}–${it.toBpm}): ${it.minutes} min") }
    }
    e.recovery?.takeIf { it > 0 }?.let { Say("Heart rate fell $it bpm in the first minute after.") }
    Big("Done", onDone)
}
