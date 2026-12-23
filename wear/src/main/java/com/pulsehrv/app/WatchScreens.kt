package com.pulsehrv.app

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.PhonelinkOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.ExperimentalWearFoundationApi
import androidx.wear.compose.foundation.HierarchicalFocusCoordinator
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rememberActiveFocusRequester
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.SwipeToDismissBox
import androidx.wear.compose.material.Text
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun clock(ts: Long) = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts))
internal fun mmss(sec: Int) = String.format(Locale.US, "%d:%02d", sec.coerceAtLeast(0) / 60, sec.coerceAtLeast(0) % 60)

/**
 * Home: one answer at a glance (Energy score, word and shape) and one button to take a reading.
 * Everything else is one swipe down (actions list). Turning the bezel or crown on Home also opens the list.
 */
@OptIn(ExperimentalWearFoundationApi::class) // focus hand-over between the two pages, as in Wear's own pager
@Composable
internal fun IdleWatchHomeScreen(
    isMobileConnected: Boolean,
    hourlySyncOn: Boolean,
    intervalMode: String,
    hardwareState: String,
    latest: LatestScore.Score?,
    lastSkip: Pair<Long, String>?,
    onToggleMobileConnection: () -> Unit,
    onToggleHourlySync: () -> Unit,
    onExercise: (Boolean) -> Unit,
    onStartManual180s: () -> Unit,
    onOpenRecentSheet: () -> Unit,
    startOnActions: Boolean = false,
    onBeatReading: () -> Unit = {}
) {
    val pager = rememberPagerState(initialPage = if (startOnActions) 1 else 0) { 2 }
    val canMeasure = hardwareState != "CHARGING" && hardwareState != "OFF_BODY"
    VerticalPager(state = pager, modifier = Modifier.fillMaxSize().background(WatchTheme.background)) { page ->
        // Only the page in view takes the bezel/crown.
        HierarchicalFocusCoordinator(requiresFocus = { pager.currentPage == page }) {
            if (page == 0) {
                HomePage(isMobileConnected, hardwareState, latest, onStartManual180s, Modifier.rotaryOpensActions(pager))
            } else {
                ActionsPage(
                    isMobileConnected, hourlySyncOn, intervalMode, lastSkip, canMeasure,
                    onExercise = { onExercise(true) },
                    onToggleMobileConnection, onToggleHourlySync, onOpenRecentSheet,
                    onBeatReading = onBeatReading
                )
            }
        }
    }
}

/** Turning the bezel/crown forward on Home moves to the actions page. */
@OptIn(ExperimentalWearFoundationApi::class)
@Composable
private fun Modifier.rotaryOpensActions(pager: PagerState): Modifier {
    val scope = rememberCoroutineScope()
    return onRotaryScrollEvent {
        if (it.verticalScrollPixels > 0f && !pager.isScrollInProgress) scope.launch { pager.animateScrollToPage(1) }
        true
    }.focusRequester(rememberActiveFocusRequester()).focusable()
}

@Composable
private fun HomePage(
    isMobileConnected: Boolean,
    hardwareState: String,
    latest: LatestScore.Score?,
    onTakeReading: () -> Unit,
    modifier: Modifier = Modifier
) {
    val charging = hardwareState == "CHARGING"
    val offBody = hardwareState == "OFF_BODY"
    val st = latest?.let { WatchState.of(it.energy) }
    Box(modifier.fillMaxSize()) {
        WatchScaffold(
            ring = { BezelRing(latest?.energy?.div(100f), st?.let { WatchTheme.stateColor(it) } ?: WatchTheme.primary) },
            edgeButton = { EdgeButton("Take reading", onTakeReading, enabled = !charging && !offBody) }
        ) {
            CenterContent {
                // Problems first, in words: shown with or without a saved reading.
                if (!isMobileConnected) {
                    IconLine(Icons.Rounded.PhonelinkOff, WatchTheme.onSurfaceVariant, "Phone paused",
                        color = WatchTheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 5.dp))
                }
                if (latest == null || st == null) {
                    IconCircle(Icons.Outlined.FavoriteBorder, WatchTheme.primary)
                    Text("No reading yet", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                    if (!charging && !offBody) Body("Sit still for 3 minutes")
                } else {
                    StateLabel(st)
                    Text("${latest.energy}", style = WatchTheme.numeralLarge, color = WatchTheme.onSurface)
                }
                if (charging || offBody) {
                    IconLine(
                        if (charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.Watch, WatchTheme.stateBusy,
                        if (charging) "Charging, can't measure" else "Not on wrist, can't measure",
                        modifier = Modifier.padding(top = 5.dp)
                    )
                } else if (latest != null) {
                    Body("RMSSD ${latest.rmssd} ms · ${clock(latest.timestamp)}", modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** A scaling list with the bezel/crown wired up and a position indicator at the right edge. */
@Composable
private fun WatchList(content: ScalingLazyListScope.() -> Unit) {
    val listState = rememberScalingLazyListState()
    Box(Modifier.fillMaxSize().background(WatchTheme.background)) {
        ScalingLazyColumn(
            Modifier.fillMaxSize(), state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 24.dp),
            content = content
        )
        PositionIndicator(scalingLazyListState = listState)
    }
}

@Composable
private fun ActionsPage(
    isMobileConnected: Boolean,
    hourlySyncOn: Boolean,
    intervalMode: String,
    lastSkip: Pair<Long, String>?,
    canExercise: Boolean,
    onExercise: () -> Unit,
    onToggleMobileConnection: () -> Unit,
    onToggleHourlySync: () -> Unit,
    onOpenLatest: () -> Unit,
    onBeatReading: () -> Unit = {}
) = WatchList {
    item { ClockText() }
    item {
        RowButton("300-beat reading", if (canExercise) "Stops at 300 clean beats" else "Can't start now",
            icon = Icons.Outlined.FavoriteBorder, enabled = canExercise, onClick = onBeatReading)
    }
    item {
        RowButton("Exercise", if (canExercise) "Start a workout" else "Can't start now",
            icon = Icons.AutoMirrored.Rounded.DirectionsRun, enabled = canExercise, onClick = onExercise)
    }
    item {
        RowButton(
            if (isMobileConnected) "Phone connected" else "Phone paused",
            if (isMobileConnected) "Tap to pause syncing" else "Tap to resume syncing",
            icon = if (isMobileConnected) Icons.Rounded.Smartphone else Icons.Rounded.PhonelinkOff,
            onClick = onToggleMobileConnection
        )
    }
    item {
        RowButton(
            "Auto readings", if (hourlySyncOn) WatchState.intervalTitle(intervalMode) else "Off",
            role = Role.Switch, trailing = { SwitchMark(hourlySyncOn) }, onClick = onToggleHourlySync
        )
    }
    if (lastSkip != null) item {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WatchTheme.surfaceContainerLow)
                .padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(Icons.Rounded.Schedule, null, tint = WatchTheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Column {
                Text("Skipped at ${clock(lastSkip.first)}", style = WatchTheme.labelMedium, color = WatchTheme.onSurface)
                Text(WatchState.skipSentence(lastSkip.second), style = WatchTheme.bodyMedium, color = WatchTheme.onSurfaceVariant)
            }
        }
    }
    item { RowButton("Latest reading", icon = Icons.Outlined.Info, onClick = onOpenLatest) }
}

/** Measuring: ring fills as time passes, time left is the big number, live heart rate below. */
@Composable
internal fun ActiveMeasurementScreen(
    bpm: Int,
    remainingSec: Int,
    onStop: () -> Unit,
    totalSec: Int = 180,
    signalWeak: Boolean = false,
    kind: String = "Manual reading",
    beatTarget: Int = 0,
    beats: Int = 0,
    /** A button to the practice; it takes the place of the title and the heart-rate line so Stop stays clear. */
    other: (@Composable () -> Unit)? = null
) {
    // A beat reading fills the ring by beats and shows the beat count as the big number.
    val progress = if (beatTarget > 0) (beats.coerceIn(0, beatTarget) / beatTarget.toFloat())
        else (totalSec - remainingSec).coerceIn(0, totalSec) / totalSec.toFloat()
    // The countdown keeps running with a weak signal, so the ring keeps its colour.
    WatchScaffold(
        ring = { BezelRing(progress, WatchTheme.primary) },
        edgeButton = { EdgeButton("Stop", onStop, style = EdgeStyle.TONAL) }
    ) {
        CenterContent {
            // A weak signal is said even during a practice: the reading is being spoiled.
            if (signalWeak) {
                IconLine(Icons.Rounded.SignalCellularAlt, WatchTheme.stateBusy, "Weak signal", color = WatchTheme.stateBusy)
            } else if (other == null) {
                Text(if (kind == "Manual reading") "Sit still" else kind, style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
            }
            if (beatTarget > 0) {
                Text("$beats", style = WatchTheme.numeralLarge, color = WatchTheme.onSurface)
                Body("of $beatTarget beats", color = WatchTheme.onSurfaceVariant)
            } else {
                Text(mmss(remainingSec), style = if (other != null) WatchTheme.numeralMedium else WatchTheme.numeralLarge, color = WatchTheme.onSurface)
            }
            if (other != null) Box(Modifier.padding(bottom = 10.dp)) { other() } // clear of Stop
            else if (signalWeak) Body("Tighten the strap a little", color = WatchTheme.onSurface, modifier = Modifier.padding(top = 4.dp))
            else HeartRateLine(bpm, Modifier.padding(top = 4.dp))
        }
    }
}

/** Swipe right goes back, as everywhere on Wear OS. */
@Composable
private fun SwipeBack(onBack: () -> Unit, content: @Composable () -> Unit) =
    SwipeToDismissBox(onDismissed = onBack) { isBackground ->
        if (isBackground) Box(Modifier.fillMaxSize().background(WatchTheme.background)) else content()
    }

/** Reading done: same layout as Home so the answer looks the same everywhere. Low quality shows no score. */
@Composable
internal fun ResultScreen(session: MeasurementSession, onDone: () -> Unit, onRetry: () -> Unit) = SwipeBack(onDone) {
    if (session.isLowQuality) {
        WatchScaffold(edgeButton = { EdgeButton("Try again", onRetry) }) {
            CenterContent {
                IconCircle(Icons.Rounded.SignalCellularAlt, WatchTheme.stateBusy)
                Text("Low-quality reading", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                Body("You moved or the strap was loose.")
            }
        }
    } else {
        val st = WatchState.of(session.energyWelltory)
        WatchScaffold(
            ring = { BezelRing(session.energyWelltory / 100f, WatchTheme.stateColor(st)) },
            edgeButton = { EdgeButton("Done", onDone) }
        ) {
            CenterContent {
                StateLabel(st)
                Text("${session.energyWelltory}", style = WatchTheme.numeralLarge, color = WatchTheme.onSurface)
                Body(WatchTheme.stateSentence(st), color = WatchTheme.onSurface, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Can't measure: says what is wrong and the one thing to do; stays until OK. */
@Composable
internal fun RefusedScreen(charging: Boolean, onOk: () -> Unit = {}) {
    WatchScaffold(edgeButton = { EdgeButton("OK", onOk) }) {
        CenterContent {
            IconCircle(if (charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.Watch, WatchTheme.stateBusy)
            Text("Can't measure", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
            Body(if (charging) "The watch is charging. Take it off the charger first." else "Put the watch on, snug above the wrist bone.")
        }
    }
}

/**
 * Exercise: elapsed time is the one big number; cool-down counts 60 s down round the bezel.
 * Cool-down has no button: the service has no way to skip it yet.
 */
@Composable
internal fun ExerciseScreen(coolDown: Boolean, bpm: Int, startMs: Long, onStop: () -> Unit) {
    val clockNow = LocalNow.current
    var now by remember { mutableLongStateOf(clockNow()) }
    val coolStart by remember(coolDown) { mutableLongStateOf(clockNow()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000L); now = clockNow() } }
    val elapsed = ((now - startMs) / 1000).coerceAtLeast(0)
    val total = PulseSensorService.EXERCISE_COOLDOWN_SECONDS
    val coolLeft = (total - (now - coolStart) / 1000).coerceIn(0, total.toLong()).toInt()

    if (coolDown) {
        WatchScaffold(ring = { BezelRing((total - coolLeft) / total.toFloat(), WatchTheme.primary) }) {
            CenterContent(top = 28.dp) {
                Text("Cool-down", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                Text(mmss(coolLeft), style = WatchTheme.numeralLarge, color = WatchTheme.onSurface)
                HeartRateLine(bpm, Modifier.padding(top = 4.dp))
                Body("Measuring recovery")
            }
        }
    } else {
        WatchScaffold(edgeButton = { EdgeButton("Stop", onStop, style = EdgeStyle.TONAL) }) {
            CenterContent {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.DirectionsRun, null, tint = WatchTheme.primary, modifier = Modifier.size(15.dp))
                    Text("Exercise", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                }
                Text(mmss(elapsed.toInt()), style = WatchTheme.numeralLarge, color = WatchTheme.onSurface)
                HeartRateLine(bpm, Modifier.padding(top = 4.dp))
                Body("${elapsed / PulseSensorService.EXERCISE_SEGMENT_SECONDS} segments saved")
            }
        }
    }
}

/** Latest reading: score first, one sentence, technical value second and smaller. Swipe right goes back. */
@OptIn(ExperimentalWearFoundationApi::class)
@Composable
internal fun LatestReadingScreen(
    latest: LatestScore.Score?,
    onTakeReading: () -> Unit,
    onBack: () -> Unit = {},
    canMeasure: Boolean = true
) = SwipeBack(onBack) {
    if (latest == null) {
        WatchScaffold(edgeButton = { EdgeButton("Take reading", onTakeReading, enabled = canMeasure) }) {
            Body("Latest reading", modifier = Modifier.align(Alignment.TopCenter).padding(top = 30.dp))
            CenterContent(top = 50.dp) {
                IconCircle(Icons.Outlined.FavoriteBorder, WatchTheme.primary)
                Text("No reading yet", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                Body("Take one now. It takes 3 minutes.")
            }
        }
    } else {
        val st = WatchState.of(latest.energy)
        val scroll = rememberScrollState()
        // Reads top-down like a page (a scaling list would centre and shrink it); bezel/crown scrolls it.
        WatchScaffold {
            Column(
                Modifier.fillMaxSize()
                    .rotaryScrollable(RotaryScrollableDefaults.behavior(scroll), rememberActiveFocusRequester())
                    .verticalScroll(scroll)
                    .padding(start = 23.dp, end = 23.dp, top = 30.dp, bottom = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Body("Latest reading")
                Box(Modifier.padding(top = 5.dp)) { StateLabel(st) }
                Text("${latest.energy}", style = WatchTheme.numeralMedium, color = WatchTheme.onSurface)
                Body(WatchTheme.stateSentence(st), color = WatchTheme.onSurface)
                Body("RMSSD ${latest.rmssd} ms · ${clock(latest.timestamp)}", modifier = Modifier.padding(top = 3.dp))
                Body("More detail in the phone app", color = WatchTheme.primary, modifier = Modifier.padding(top = 6.dp).widthIn(max = 125.dp))
            }
            PositionIndicator(scrollState = scroll)
        }
    }
}
