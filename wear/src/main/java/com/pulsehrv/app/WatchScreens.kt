package com.pulsehrv.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun clock(ts: Long) = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts))
private fun mmss(sec: Int) = String.format(Locale.US, "%d:%02d", sec.coerceAtLeast(0) / 60, sec.coerceAtLeast(0) % 60)

/**
 * Home: one answer at a glance (Energy score, word and shape) and one button to take a reading.
 * Everything else is one swipe down (actions list).
 */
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
    startOnActions: Boolean = false
) {
    val pager = rememberPagerState(initialPage = if (startOnActions) 1 else 0) { 2 }
    VerticalPager(state = pager, modifier = Modifier.fillMaxSize().background(WatchTheme.background)) { page ->
        if (page == 0) {
            HomePage(isMobileConnected, hardwareState, latest, onStartManual180s)
        } else {
            ActionsPage(
                isMobileConnected, hourlySyncOn, intervalMode, lastSkip,
                canExercise = hardwareState != "CHARGING" && hardwareState != "OFF_BODY",
                onExercise = { onExercise(true) },
                onToggleMobileConnection, onToggleHourlySync, onOpenRecentSheet
            )
        }
    }
}

@Composable
private fun HomePage(isMobileConnected: Boolean, hardwareState: String, latest: LatestScore.Score?, onTakeReading: () -> Unit) {
    val charging = hardwareState == "CHARGING"
    val offBody = hardwareState == "OFF_BODY"
    val st = latest?.let { WatchState.of(it.energy) }
    WatchScaffold(
        ring = { BezelRing(latest?.energy?.div(100f), st?.let { WatchTheme.stateColor(it) } ?: WatchTheme.primary) },
        edgeButton = { EdgeButton("Take reading", onTakeReading, enabled = !charging && !offBody) }
    ) {
        CenterContent {
            if (latest == null || st == null) {
                IconCircle(Icons.Outlined.FavoriteBorder, WatchTheme.primary)
                Text("No reading yet", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                Body("Sit still for 3 minutes")
            } else {
                if (!isMobileConnected) {
                    IconLine(Icons.Rounded.PhonelinkOff, WatchTheme.onSurfaceVariant, "Phone offline",
                        color = WatchTheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 5.dp))
                }
                StateLabel(st)
                Text("${latest.energy}", style = WatchTheme.numeralLarge, color = WatchTheme.onSurface)
                if (charging || offBody) {
                    IconLine(
                        if (charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.Watch, WatchTheme.stateBusy,
                        if (charging) "Charging, can't measure" else "Not on wrist, can't measure",
                        modifier = Modifier.padding(top = 5.dp)
                    )
                } else {
                    Body("RMSSD ${latest.rmssd} ms · ${clock(latest.timestamp)}", modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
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
    onOpenLatest: () -> Unit
) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(WatchTheme.background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 22.dp, end = 22.dp, top = 30.dp, bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ClockText(Modifier.padding(bottom = 2.dp))
            RowButton("Exercise", if (canExercise) "Start a workout" else "Can't start now",
                icon = Icons.AutoMirrored.Rounded.DirectionsRun, onClick = { if (canExercise) onExercise() })
            RowButton(
                if (isMobileConnected) "Phone connected" else "Phone paused",
                if (isMobileConnected) "Tap to pause syncing" else "Tap to resume syncing",
                icon = if (isMobileConnected) Icons.Rounded.Smartphone else Icons.Rounded.PhonelinkOff,
                onClick = onToggleMobileConnection
            )
            RowButton(
                "Auto readings", if (hourlySyncOn) WatchState.intervalLabel(intervalMode).replaceFirstChar { it.uppercase() } else "Off",
                role = Role.Switch, trailing = { SwitchMark(hourlySyncOn) }, onClick = onToggleHourlySync
            )
            if (lastSkip != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WatchTheme.surfaceContainerLow)
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, null, tint = WatchTheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Column {
                        Text("Skipped at ${clock(lastSkip.first)}", style = WatchTheme.labelMedium, color = WatchTheme.onSurface)
                        Text(skipSentence(lastSkip.second), style = WatchTheme.bodyMedium, color = WatchTheme.onSurfaceVariant)
                    }
                }
            }
            RowButton("Latest reading", icon = Icons.Outlined.Info, onClick = onOpenLatest)
        }
        ScrollIndicator(if (scroll.maxValue > 0) scroll.value / scroll.maxValue.toFloat() else 0f)
    }
}

private fun skipSentence(reason: String) = when (reason) {
    "CHARGING" -> "Watch was charging"
    "OFF_BODY" -> "Not on wrist"
    "LOW_BATTERY" -> "Battery low"
    else -> "Reason: ${WatchState.skipReason(reason)}"
}

/** Measuring: ring fills as time passes, time left is the big number, live heart rate below. */
@Composable
internal fun ActiveMeasurementScreen(
    bpm: Int,
    remainingSec: Int,
    onStop: () -> Unit,
    totalSec: Int = 180,
    signalWeak: Boolean = false,
    kind: String = "Manual reading"
) {
    val progress = (totalSec - remainingSec).coerceIn(0, totalSec) / totalSec.toFloat()
    WatchScaffold(
        ring = { BezelRing(progress, if (signalWeak) WatchTheme.outline else WatchTheme.primary) },
        edgeButton = { EdgeButton("Stop", onStop, style = EdgeStyle.TONAL) }
    ) {
        CenterContent {
            if (signalWeak) {
                IconLine(Icons.Rounded.SignalCellularAlt, WatchTheme.stateBusy, "Weak signal", color = WatchTheme.stateBusy)
            } else {
                Text(if (kind == "Manual reading") "Sit still" else kind, style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
            }
            Text(mmss(remainingSec), style = WatchTheme.numeralLarge, color = WatchTheme.onSurface)
            if (signalWeak) Body("Tighten the strap a little", color = WatchTheme.onSurface, modifier = Modifier.padding(top = 4.dp))
            else HeartRateLine(bpm, Modifier.padding(top = 4.dp))
        }
    }
}

/** Reading done: same layout as Home so the answer looks the same everywhere. Low quality shows no score. */
@Composable
internal fun ResultScreen(session: MeasurementSession, onDone: () -> Unit, onRetry: () -> Unit) {
    if (session.isLowQuality) {
        WatchScaffold(edgeButton = { EdgeButton("Try again", onRetry) }) {
            CenterContent {
                IconCircle(Icons.Rounded.SignalCellularAlt, WatchTheme.stateBusy)
                Text("Low-quality reading", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                Body("You moved or the strap was loose.")
            }
        }
        return
    }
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

/** Exercise: elapsed time is the one big number; cool-down counts 60 s down round the bezel. */
@Composable
internal fun ExerciseScreen(coolDown: Boolean, bpm: Int, startMs: Long, onStop: () -> Unit, onSkip: () -> Unit = onStop) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val coolStart by remember(coolDown) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000L); now = System.currentTimeMillis() } }
    val elapsed = ((now - startMs) / 1000).coerceAtLeast(0)
    val total = PulseSensorService.EXERCISE_COOLDOWN_SECONDS
    val coolLeft = (total - (now - coolStart) / 1000).coerceIn(0, total.toLong()).toInt()

    if (coolDown) {
        WatchScaffold(
            ring = { BezelRing((total - coolLeft) / total.toFloat(), WatchTheme.primary) },
            edgeButton = { EdgeButton("Skip", onSkip, style = EdgeStyle.SURFACE) }
        ) {
            CenterContent {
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

/** Latest reading: score first, one sentence, technical value second and smaller. */
@Composable
internal fun LatestReadingScreen(latest: LatestScore.Score?, onTakeReading: () -> Unit, canMeasure: Boolean = true) {
    if (latest == null) {
        WatchScaffold(edgeButton = { EdgeButton("Take reading", onTakeReading, enabled = canMeasure) }) {
            Body("Latest reading", modifier = Modifier.align(Alignment.TopCenter).padding(top = 30.dp))
            CenterContent(top = 50.dp) {
                IconCircle(Icons.Outlined.FavoriteBorder, WatchTheme.primary)
                Text("No reading yet", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                Body("Take one now. It takes 3 minutes.")
            }
        }
        return
    }
    val st = WatchState.of(latest.energy)
    val scroll = rememberScrollState()
    WatchScaffold {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 23.dp, end = 23.dp, top = 30.dp, bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Body("Latest reading")
            Box(Modifier.padding(top = 5.dp)) { StateLabel(st) }
            Text("${latest.energy}", style = WatchTheme.numeralMedium, color = WatchTheme.onSurface)
            Body(WatchTheme.stateSentence(st), color = WatchTheme.onSurface)
            Body("RMSSD ${latest.rmssd} ms · ${clock(latest.timestamp)}", modifier = Modifier.padding(top = 3.dp))
            Body("More detail in the phone app", color = WatchTheme.primary, modifier = Modifier.padding(top = 6.dp).widthIn(max = 125.dp))
        }
        ScrollIndicator(if (scroll.maxValue > 0) scroll.value / scroll.maxValue.toFloat() else 0f)
    }
}
