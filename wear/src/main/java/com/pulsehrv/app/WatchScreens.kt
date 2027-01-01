package com.pulsehrv.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.PhonelinkOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.SwipeToDismissBox
import androidx.wear.compose.material.Text
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun clock(ts: Long) = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts))
internal fun mmss(sec: Int) = String.format(Locale.US, "%d:%02d", sec.coerceAtLeast(0) / 60, sec.coerceAtLeast(0) % 60)

/**
 * Home: two buttons, "New reading" and "Last readings". Above them only what stops things working:
 * the phone not being connected, the watch charging or off the wrist. A missing phone never blocks a
 * reading: the watch sends it when the phone is back.
 */
@Composable
internal fun IdleWatchHomeScreen(
    phoneConnected: Boolean,
    hardwareState: String,
    onAllowAlarms: (() -> Unit)? = null,
    onNewReading: () -> Unit,
    onLastReadings: () -> Unit
) = WatchList {
    item { ClockText() }
    if (!phoneConnected) item { Notice(Icons.Rounded.PhonelinkOff, "Phone not connected", "Keep the phone near and tap Reconnect on it") }
    if (hardwareState == "CHARGING") item { Notice(Icons.Rounded.BatteryChargingFull, "Charging", "Take it off the charger to measure") }
    if (hardwareState == "OFF_BODY") item { Notice(Icons.Rounded.Watch, "Not on wrist", "Put it on to measure") }
    // Always tappable: what the watch last saw can be old, and a reading checks again before it starts.
    item { RowButton("New reading", icon = Icons.Outlined.FavoriteBorder, onClick = onNewReading) }
    item { RowButton("Last readings", icon = Icons.Rounded.Schedule, onClick = onLastReadings) }
    // Below the two everyday buttons: a one-time job.
    if (onAllowAlarms != null) item { RowButton("Fix late readings", "Allow alarms", icon = Icons.Rounded.Alarm, onClick = onAllowAlarms) }
}

@Composable
private fun Notice(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) =
    Column(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconLine(icon, WatchTheme.stateBusy, title)
        Body(text)
    }

/** Which reading to take. */
@Composable
internal fun NewReadingScreen(onThreeMinutes: () -> Unit, onBeats: () -> Unit, onBack: () -> Unit) =
    SwipeBack(onBack) {
        WatchList {
            item { Body("New reading") }
            item { RowButton("3 minutes", "Sit still", icon = Icons.Outlined.FavoriteBorder, onClick = onThreeMinutes) }
            item { RowButton("300 beats", "Stops at 300 clean beats", icon = Icons.Outlined.FavoriteBorder, onClick = onBeats) }
        }
    }
/** A scaling list with the bezel/crown wired up and a position indicator at the right edge. */
@Composable
private fun WatchList(start: Int = 1, place: androidx.wear.compose.foundation.lazy.ScalingLazyListState? = null, content: ScalingLazyListScope.() -> Unit) {
    val listState = place ?: rememberScalingLazyListState(initialCenterItemIndex = start)
    Box(Modifier.fillMaxSize().background(WatchTheme.background)) {
        ScalingLazyColumn(
            Modifier.fillMaxSize(), state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 24.dp),
            content = content
        )
        PositionIndicator(scalingLazyListState = listState)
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

/** Past readings, newest first: when, and HRV in ms. A tap opens one; swipe right goes back. */
@Composable
internal fun LastReadingsScreen(readings: List<LatestScore.Reading>, lastSkip: Pair<Long, String>?, onBack: () -> Unit) {
    var open by remember { mutableStateOf<LatestScore.Reading?>(null) }
    val place = rememberScalingLazyListState(initialCenterItemIndex = 2)
    open?.let { r ->
        androidx.activity.compose.BackHandler { open = null }
        ReadingDetails(r) { open = null }
        return
    }
    SwipeBack(onBack) {
        WatchList(place = place) {
            item { Body("Last readings") }
            // A skip matters only while no reading has been taken since.
            val skipped = lastSkip?.takeIf { LatestScore.skipOnTop(readings, it.first) }
            if (skipped != null) item { Body("Auto reading skipped ${whenSaid(skipped.first)}. ${WatchState.skipSentence(skipped.second)}.", color = WatchTheme.onSurface) }
            if (readings.isNotEmpty()) item { Body("HRV in ms. Tap for more") }
            if (readings.isEmpty()) item { Body("No reading yet") }
            val shown = readings.take(LatestScore.SHOWN)
            items(shown.size) { i ->
                val r = shown[i]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WatchTheme.surfaceContainerLow)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { open = r }.heightIn(min = 52.dp).padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(r.timestamp)),
                        style = WatchTheme.bodyMedium, color = WatchTheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("${r.rmssd} ms", style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
                }
            }
        }
    }
}

/** "at 8:00 AM" today, else with the day, so yesterday's is not taken for today's. */
internal fun whenSaid(ts: Long, now: Long = System.currentTimeMillis()): String {
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    return if (day.format(Date(ts)) == day.format(Date(now))) "at ${clock(ts)}"
    else "on ${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ts))} at ${clock(ts)}"
}

/** One past reading in full. */
@Composable
internal fun ReadingDetails(r: LatestScore.Reading, onBack: () -> Unit) = SwipeBack(onBack) {
    WatchList(start = 0) {
        item {
            // One large number first; the rest is below.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Body(SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(r.timestamp)), color = WatchTheme.onSurface)
                if (r.trigger.isNotEmpty()) Body(WatchState.triggerLabel(r.trigger))
                Text("${r.rmssd}", style = WatchTheme.numeralMedium, color = WatchTheme.onSurface)
                Body("HRV, ms (RMSSD)")
            }
        }
        if (r.energy > 0) item { Fact("Energy", "${r.energy} of 100, ${WatchState.of(r.energy).title}") }
        if (r.heart > 0) item { Fact("Heart rate", "${r.heart} bpm") }
        if (r.sdnn > 0) item { Fact("Variability (SDNN)", "${r.sdnn} ms") }
        if (r.heart == 0) item { Body("Heart rate was not kept for this older reading.") }
    }
}

@Composable
private fun Fact(name: String, value: String) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WatchTheme.surfaceContainerLow).padding(horizontal = 13.dp, vertical = 8.dp)
) {
    Text(name, style = WatchTheme.bodyMedium, color = WatchTheme.onSurfaceVariant)
    Text(value, style = WatchTheme.titleMedium, color = WatchTheme.onSurface)
}
