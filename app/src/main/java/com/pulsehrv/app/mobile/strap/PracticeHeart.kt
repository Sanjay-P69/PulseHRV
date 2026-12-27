package com.pulsehrv.app.mobile.strap

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.pulsehrv.app.IbiArtifactFilter
import com.pulsehrv.app.mobile.LiveHeart
import kotlin.math.roundToInt

/** The permissions the strap needs on this phone. */
val strapPermissions: Array<String> = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

/** The strap used last, or null when none was ever chosen or the permission has gone. */
fun savedStrap(context: Context): String? =
    context.getSharedPreferences("pulse_prefs", 0).getString("strap_address", null)
        ?.takeIf { strapPermissions.all { p -> ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED } }

/** RMSSD of the last minute, cleaned as readings are; null until there are enough beats. */
fun liveRmssd(beats: BeatCollector, now: Long, bpm: Int): Int? {
    val part = beats.recent(now, 60_000L)
    if (part.size < 30) return null
    val pairs = IbiArtifactFilter.filter(part, part.last().seq + 1, bpm).consecutivePairs
    return if (pairs.size < 20) null else IbiArtifactFilter.rmssd(pairs).roundToInt().takeIf { it in 1..300 }
}

data class StrapNow(val beat: LiveHeart.Beat? = null, val hrv: LiveHeart.Beat? = null)

/** Heart rate and HRV from the strap while [active]; empty when there is no strap or it is not being worn. */
@Composable
fun rememberStrapNow(active: Boolean): StrapNow {
    val context = LocalContext.current
    var now by remember { mutableStateOf(StrapNow()) }
    DisposableEffect(active) {
        val address = if (active) savedStrap(context) else null
        val beats = BeatCollector()
        val began = System.currentTimeMillis()
        val link = address?.let {
            StrapLink(context.applicationContext) { p ->
                val at = System.currentTimeMillis()
                val (beat, hrv) = synchronized(beats) {
                    beats.add(p, at)
                    val b = p.bpm.takeIf { v -> p.contact && v > 0 }?.let { v -> LiveHeart.Beat(v, at) }
                    b to (b?.let { liveRmssd(beats, at, p.bpm) }?.let { v -> LiveHeart.Beat(v, at) })
                }
                now = StrapNow(beat ?: now.beat, hrv ?: now.hrv)
            }.also { l -> l.connect(address) }
        }
        onDispose {
            link?.close()
            val (kept, at) = synchronized(beats) { beats.all() to beats.seconds(began) }
            val app = context.applicationContext
            Thread { StrapBeats.save(app, began, "Breathing", kept, at) }.start()
        }
    }
    return now
}
