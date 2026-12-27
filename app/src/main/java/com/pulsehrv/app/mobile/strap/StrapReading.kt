package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.RawIbi
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.SessionIbiEntity
import kotlin.math.roundToInt

/** A strap's beat intervals as a stored reading; the figures are then worked out by the same maths as the watch's. */
object StrapReading {
    /** [ibis] skip a number wherever beats were lost, so beats across a gap are never compared. */
    fun session(id: String, startMs: Long, seconds: Int, ibis: List<RawIbi>, morning: Boolean): Pair<MeasurementSession, SessionIbiEntity> {
        val sorted = ibis.map { it.ibiMs }.sorted()
        val total = (ibis.lastOrNull()?.seq ?: -1) + 1
        val hr = if (sorted.isEmpty()) 0 else (60_000.0 / sorted[sorted.size / 2]).roundToInt()
        val raw = ibis.joinToString(",") { "${it.seq}:${it.ibiMs}" }
        val s = MeasurementSession(
            id = id, timestamp = startMs + seconds * 1000L, // at its end, like the watch
            triggerType = if (morning) "MORNING" else StrapPairs.TRIGGER, durationSeconds = seconds,
            sampleCount = ibis.size, heartRateAvg = hr,
            heartRateMin = if (sorted.isEmpty()) 0 else (60_000.0 / sorted.last()).roundToInt(),
            heartRateMax = if (sorted.isEmpty()) 0 else (60_000.0 / sorted.first()).roundToInt(),
            rawIbiCount = ibis.size, sensorSource = StrapPairs.SOURCE, activityContext = "REST",
            ibiRaw = raw, ibiTotalBeats = total, ibiSensorHr = hr, beatSource = "STRAP",
        )
        return s to SessionIbiEntity(id, raw, total, hr)
    }
}
